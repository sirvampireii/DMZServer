package com.dbzlegacy.uiprobe;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Client half (test only): joins -Duiprobe.server; for each "uishot i screen page" cue, waits for the LM
 * screen, then for each GUI size records every widget's bounds and takes a screenshot, then says "uinext".
 */
final class UiClient {
    /** window w, h, guiScale (0 = auto), label. GUI sizes: 960x540, 640x360, 480x270, 427x240. */
    static final int[][] CONFIGS = {{1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}};
    static final String[] NAMES = {"1080p-gs2", "1080p-gs3", "1080p-gs4"};
    /** Fallback when the OS clamps a 1920x1080 window: same GUI size at half the pixels. */
    static final int[][] FALLBACK = {{960, 540, 1}, {640, 360, 1}, {480, 270, 1}};
    /** 4.7.55: after the top capture, scroll the page to its end and capture again. */
    private boolean scrolled;

    private final String server = System.getProperty("uiprobe.server");
    private int settle, joins, timeout;
    private boolean joined, done;
    private String cue;
    private Screen cueScreen;
    private int cfg = -1, wait;
    private String pendingShot;
    private int[][] use;
    private int calib = -1;

    UiClient() {
        MinecraftForge.EVENT_BUS.addListener(this::tick);
        MinecraftForge.EVENT_BUS.addListener(this::chat);
    }

    private void join(Minecraft mc) {
        net.minecraft.client.gui.screens.ConnectScreen.m_278792_(new TitleScreen(), mc,
                net.minecraft.client.multiplayer.resolver.ServerAddress.m_171864_(server),
                new ServerData("ui", server, false), false);
    }

    private void chat(ClientChatReceivedEvent e) {
        String s = e.getMessage().getString();
        if (s.startsWith("uiquit")) {
            done = true;
            Minecraft.m_91087_().m_91395_();
        } else if (s.startsWith("uikeypress ")) {
            // 4.8.7 A: bind the named LM key, press it the way the keyboard does, report what opened.
            e.setCanceled(true);
            keyCue = s.substring(11).trim();
            keyStep = 0;
        } else if (s.startsWith("uichamber ")) {
            // 4.8.13 B: tap every + and - on Ultra's chamber wave menu, report the limits, take a shot.
            e.setCanceled(true);
            chamberCue = s.substring(10).trim();
            chamberWait = 0;
        } else if (s.startsWith("uiclick ")) {
            e.setCanceled(true);
            pendingClick = s.substring(8).trim();
        } else if (s.startsWith("uihidegui ")) {
            // 4.8.4: in-world shots (the dojo hall and garden) without the hotbar and crosshair.
            e.setCanceled(true);
            Minecraft.m_91087_().f_91066_.f_92062_ = s.endsWith("on");
            if (s.endsWith("on")) {
                apply(Minecraft.m_91087_(), new int[] {1920, 1080, 3});   // full-HD shots
                Minecraft.m_91087_().f_91066_.f_92126_ = false;           // no pause menu if the window loses focus
            }
        } else if (s.startsWith("uifov ")) {
            // 2026-12-13 (dojo look): the field of view of the next in-world shots, matching the DojoKit render it is
            // compared with. Options.fov is found by its caption (the probe has no mappings for its name).
            e.setCanceled(true);
            // "uifov off": back to 70 with FOV effects on; any number also turns FOV effects off, as spectator flight
            // otherwise widens the view past the render's
            String arg = s.substring(6).trim();
            boolean off = arg.equals("off");
            int fov = off ? 70 : Integer.parseInt(arg);
            String got = "not found";
            try {
                Object opts = Minecraft.m_91087_().f_91066_;
                for (java.lang.reflect.Method m : opts.getClass().getMethods()) {
                    if (m.getParameterCount() == 0 && m.getReturnType().getSimpleName().equals("OptionInstance")) {
                        Object inst = m.invoke(opts);
                        String cap = String.valueOf(inst).toUpperCase(java.util.Locale.ROOT);
                        if (cap.contains("FOV") && cap.contains("EFFECT")) {
                            try {
                                inst.getClass().getMethod("m_231514_", Object.class).invoke(inst, off ? 1.0 : 0.0);
                                UiProbe.write("uiprobe-client.txt", "FOV effects " + (off ? "1.0" : "0.0") + "\n", true);
                            } catch (Throwable t) {
                                UiProbe.write("uiprobe-client.txt", "FOV effects error " + t.getCause() + "\n", true);
                            }
                        }
                    }
                }
                for (java.lang.reflect.Method m : opts.getClass().getMethods()) {
                    if (m.getParameterCount() != 0 || !m.getReturnType().getSimpleName().equals("OptionInstance")) {
                        continue;
                    }
                    Object inst = m.invoke(opts);
                    String cap = String.valueOf(inst).toUpperCase(java.util.Locale.ROOT);
                    // "FOV" itself, not "FOV Effects" (a 0..1 scale that throws on an int)
                    if (inst == null || !cap.contains("FOV") || cap.contains("EFFECT")) {
                        continue;
                    }
                    try {
                        inst.getClass().getMethod("m_231514_", Object.class).invoke(inst, fov);
                        got = m.getName() + " -> " + fov;
                        break;
                    } catch (Throwable t) {
                        got = "skipped " + m.getName() + " (" + cap + "): " + t.getCause();
                    }
                }
            } catch (Throwable t) {
                got = "error " + t;
            }
            UiProbe.write("uiprobe-client.txt", "FOV " + got + "\n", true);
        } else if (s.startsWith("uiworldrecord ")) {
            // 4.8.4: an in-world shot: close a pause or other menu that came up, let a few frames draw, then record.
            e.setCanceled(true);
            Minecraft.m_91087_().m_91152_(null);
            worldShot = "ui-rec-" + s.substring(14).trim() + ".png";
            worldWait = 10;
        } else if (s.startsWith("uirecord ")) {
            e.setCanceled(true);
            Minecraft mc = Minecraft.m_91087_();
            Screen sc = mc.f_91080_;
            StringBuilder sb = new StringBuilder("REC " + s.substring(9).trim() + " class="
                    + (sc == null ? "null" : sc.getClass().getName()) + " title="
                    + (sc == null ? "" : sc.m_96636_().getString()) + "\n");
            for (String l : nativeLayout(sc)) {
                sb.append("  N ").append(l).append("\n");
            }
            UiProbe.write("uiprobe-client.txt", sb.toString(), true);
            pendingShot = "ui-rec-" + s.substring(9).trim() + ".png";
        } else if (s.startsWith("uirecordhud ")) {
            // 4.7.72: close any menu, let the HUD draw a few frames, record it and report back.
            e.setCanceled(true);
            Minecraft.m_91087_().m_91152_(null);
            hudRec = s.substring(12).trim();
            hudRecWait = 10;
        } else if (s.startsWith("uihudshot ")) {
            // 4.7.72 mock: the HUD (or the same moment as bars and chat) at each GUI size, no menu open.
            e.setCanceled(true);
            Minecraft.m_91087_().m_91152_(null);
            hudShot = s.substring(10).trim();
            hudCfg = -1;
            hudWait = 10;
        } else if (s.startsWith("uifps")) {
            // 4.7.62: the next cue is a skins-pass page: let each GUI size settle a full second so the frame
            // counter (one value per second) reflects the menu at rest, then record it.
            e.setCanceled(true);
            fpsCue = true;
        } else if (s.startsWith("uishot ")) {
            cue = s.substring(7).trim();
            cueScreen = null;
            cfg = -1;
            wait = 0;
            timeout = 0;
            e.setCanceled(true);
        }
    }

    private static void apply(Minecraft mc, int[] c) {
        long h = mc.m_91268_().m_85439_();
        GLFW.glfwSetWindowSize(h, c[0], c[1]);
        mc.f_91066_.m_231928_().m_231514_(c[2]);
        mc.m_5741_();
    }

    /** Third-party popups the probe closes on sight (simple class names). */
    static final java.util.Set<String> POPUPS = java.util.Set.of("LineagePlateScreen");

    private String pendingClick;
    /** 4.8.7 A: the key named by a "uikeypress" cue, the step it is on, and the ticks left to wait. */
    private String keyCue;
    private int keyStep, keyWait;
    private String keyInfo = "";
    /** 4.8.4: a pending in-world shot (no menu open) and the frames to wait before it. */
    private String worldShot;
    private int worldWait;
    /** Settle ticks before each capture: 8, or 26 on a skins-pass page (a fresh frame-rate second). */
    private boolean fpsCue;

    /** Ask the server for the next menu; a lost connection is logged and ends the run instead of crashing. */
    private void next(Minecraft mc) {
        if (mc.f_91074_ == null || mc.f_91074_.f_108617_ == null) {
            UiProbe.write("uiprobe-client.txt", "DISCONNECTED during " + cue + System.lineSeparator(), true);
            done = true;
            mc.m_91395_();
            return;
        }
        mc.f_91074_.f_108617_.m_246175_("uinext");
    }

    /** LM 4.7.58 native screen layout (screen space), or empty for any other screen. */
    @SuppressWarnings("unchecked")
    static List<String> nativeLayout(Screen s) {
        if (s == null) {
            return List.of();
        }
        try {
            return (List<String>) s.getClass().getMethod("debugLayout").invoke(s);
        } catch (Throwable t) {
            return List.of();
        }
    }

    static boolean lmScreen(Screen s) {
        String n = s == null ? "" : s.getClass().getName();
        return n.contains("legacymechanics") || n.contains("adaptivedifficulty.client");
    }

    /**
     * 4.8.7 A: the "uikeypress" cue. Read the key's Controls entry (name, category, default), bind it to F7 for the test,
     * press it through vanilla's key path ({@code KeyMapping.click}), wait for the menu, report it as "uikeyrec ...",
     * then unbind it again (nothing is saved to options.txt).
     */
    private void keyTick(Minecraft mc) {
        net.minecraft.client.KeyMapping km = null;
        for (net.minecraft.client.KeyMapping k : mc.f_91066_.f_92059_) {
            if (k.m_90860_().equals(keyCue)) {
                km = k;
            }
        }
        if (km == null) {
            keyReport(mc, "missing name=" + keyCue);
            return;
        }
        if (keyStep == 0) {
            keyInfo = "name=" + km.m_90860_() + " | cat=" + km.m_90858_() + " | defaultUnbound="
                    + (km.m_90861_().m_84873_() == -1) + " | unbound=" + km.m_90862_();
            mc.m_91152_(null);
            // A key no other mapping uses (F7 opened DMZ Ultra's Angel Path): the first free one of F13 to F25.
            com.mojang.blaze3d.platform.InputConstants.Key f7 = null;
            for (int code = GLFW.GLFW_KEY_F13; code <= GLFW.GLFW_KEY_F25 && f7 == null; code++) {
                com.mojang.blaze3d.platform.InputConstants.Key cand =
                        com.mojang.blaze3d.platform.InputConstants.m_84827_(code, 0);
                boolean used = false;
                for (net.minecraft.client.KeyMapping k : mc.f_91066_.f_92059_) {
                    used |= k.m_90865_().equals(cand.m_84874_());
                }
                if (!used) {
                    f7 = cand;
                }
            }
            if (f7 == null) {
                keyReport(mc, keyInfo + " | no free key to bind");
                return;
            }
            keyInfo += " | boundTo=" + f7.m_84874_();
            km.m_90848_(f7);
            net.minecraft.client.KeyMapping.m_90854_();
            net.minecraft.client.KeyMapping.m_90835_(f7);
            keyStep = 1;
            keyWait = 60;
            return;
        }
        Screen sc = mc.f_91080_;
        if (keyWait-- > 0 && !(sc != null && lmScreen(sc))) {
            return;
        }
        String layout = String.join(" ", nativeLayout(sc));
        String title = sc == null ? "none" : sc.m_96636_().getString();
        Screenshot.m_92295_(mc.f_91069_, "ui-rec-v487-key.png", mc.m_91385_(), msg -> { });
        km.m_90848_(com.mojang.blaze3d.platform.InputConstants.f_84822_);
        net.minecraft.client.KeyMapping.m_90854_();
        keyReport(mc, keyInfo + " | lm=" + lmScreen(sc) + " | screen=" + title + " | notes=" + layout.contains("Notes: ")
                + " | unboundAfter=" + km.m_90862_());
    }

    /** 4.8.13 B: the chamber menu to report ("popo" or "whis"), and the ticks it has been waited for. */
    private String chamberCue;
    private int chamberWait;
    private String chamberReport;

    /** Waits for Ultra's chamber screen, taps its steppers to both ends, shows the top end for a shot, reports. */
    private void chamberTick(Minecraft mc) {
        Screen sc = mc.f_91080_;
        if (sc == null || !sc.getClass().getName().equals("com.dmzultra.client.GodChamberScreen")) {
            if (++chamberWait > 20 * 25) {
                chamberDone(mc, "no chamber screen, screen=" + (sc == null ? "none" : sc.getClass().getSimpleName()));
            }
            return;
        }
        try {
            if (chamberReport == null) {
                Class<?> c = sc.getClass();
                c.getMethod("showTab", int.class).invoke(null, 1);
                java.lang.reflect.Field view = c.getDeclaredField("view");
                view.setAccessible(true);
                Object v = view.get(sc);
                int steps = ((long[]) v.getClass().getMethod("tpPerFoe").invoke(v)).length;
                tapAll(sc, "-");
                String min = chamberPicks(c);
                tapAll(sc, "+");
                chamberReport = "place=" + v.getClass().getMethod("place").invoke(v) + " steps=" + steps + " max="
                        + chamberPicks(c) + " min=" + min + " end";
                apply(mc, CONFIGS[0]);
                chamberWait = 30;   // let the menu draw at its top picks
                return;
            }
            if (chamberWait-- > 0) {
                return;
            }
            Screenshot.m_92295_(mc.f_91069_, "ui-rec-v4813-" + chamberCue + ".png", mc.m_91385_(), msg -> { });
            chamberDone(mc, chamberReport);
        } catch (Throwable t) {
            chamberDone(mc, "error " + t);
        }
    }

    /** Press each of the screen's + (or -) buttons 40 times; a press rebuilds the buttons, so find them again. */
    private static void tapAll(Screen sc, String label) {
        for (int row = 0; row < 4; row++) {
            for (int n = 0; n < 40; n++) {
                List<net.minecraft.client.gui.components.AbstractButton> found = new java.util.ArrayList<>();
                for (GuiEventListener l : sc.m_6702_()) {
                    if (l instanceof net.minecraft.client.gui.components.AbstractButton b
                            && label.equals(b.m_6035_().getString())) {
                        found.add(b);
                    }
                }
                if (row == 2 || row >= found.size()) {
                    break;   // row 2 is the enemy kind, which wraps around
                }
                found.get(row).m_5691_();
            }
        }
    }

    /** waves/foes/power as the menu now has them. */
    private static String chamberPicks(Class<?> c) throws Exception {
        int[] v = new int[3];
        String[] names = {"waves", "perWave", "powerIndex"};
        for (int i = 0; i < 3; i++) {
            java.lang.reflect.Field f = c.getDeclaredField(names[i]);
            f.setAccessible(true);
            v[i] = f.getInt(null);
        }
        int[] steps = (int[]) Class.forName("com.dmzultra.divine.GodChamberWaves").getField("POWER_STEPS").get(null);
        return v[0] + "/" + v[1] + "/" + steps[v[2]];
    }

    private void chamberDone(Minecraft mc, String text) {
        UiProbe.write("uiprobe-client.txt", "CHAMBER " + chamberCue + " " + text + "\n", true);
        String msg = "uichamberrec " + chamberCue + " " + text;
        chamberCue = null;
        chamberReport = null;
        mc.m_91152_(null);
        if (mc.f_91074_ != null && mc.f_91074_.f_108617_ != null) {
            mc.f_91074_.f_108617_.m_246175_(msg.length() > 250 ? msg.substring(0, 250) : msg);
        }
    }

    private void keyReport(Minecraft mc, String text) {
        UiProbe.write("uiprobe-client.txt", "KEYREC " + text + "\n", true);
        if (mc.f_91074_ != null && mc.f_91074_.f_108617_ != null) {
            String msg = "uikeyrec " + text;
            mc.f_91074_.f_108617_.m_246175_(msg.length() > 250 ? msg.substring(0, 250) : msg);
        }
        keyCue = null;
    }

    /** Click a native button by "label:X" or "id:substring"; logs what it did. */
    private void doClick(Minecraft mc, String spec) {
        Screen sc = mc.f_91080_;
        String found = null;
        if (spec.startsWith("field:")) {
            // 4.7.82: tap the Nth text field (the shared color wheel then colors it).
            int want = Integer.parseInt(spec.substring(6).trim());
            int n = 0;
            for (String l : nativeLayout(sc)) {
                if (l.startsWith("T ") && n++ == want) {
                    String[] f = l.split(" ");
                    sc.m_6375_(Double.parseDouble(f[1]) + Double.parseDouble(f[3]) / 2,
                            Double.parseDouble(f[2]) + Double.parseDouble(f[4]) / 2, 0);
                    found = l;
                    break;
                }
            }
            UiProbe.write("uiprobe-client.txt", "CLICK " + spec + " -> " + (found == null ? "NOT FOUND" : found) + "\n",
                    true);
            return;
        }
        if (spec.startsWith("wheel:")) {
            // 4.7.66: tap the top of the Nth color wheel's ring (pure red).
            int want = Integer.parseInt(spec.substring(6).trim());
            int n = 0;
            for (String l : nativeLayout(sc)) {
                if (l.startsWith("W ") && n++ == want) {
                    String[] f = l.split(" ");
                    double w = Double.parseDouble(f[3]);
                    sc.m_6375_(Double.parseDouble(f[1]) + w / 2, Double.parseDouble(f[2]) + w * 0.06, 0);
                    found = l;
                    break;
                }
            }
            UiProbe.write("uiprobe-client.txt", "CLICK " + spec + " -> " + (found == null ? "NOT FOUND" : found) + "\n",
                    true);
            return;
        }
        for (String l : nativeLayout(sc)) {
            if (!l.startsWith("B ")) {
                continue;
            }
            String[] f = l.split(" ", 8);
            String label = l.substring(l.indexOf('"') + 1, l.lastIndexOf('"'));
            boolean hit = spec.startsWith("label:") ? label.equals(spec.substring(6))
                    : spec.startsWith("id:") && f[6].contains(spec.substring(3));
            if (hit) {
                double x = Double.parseDouble(f[1]) + Double.parseDouble(f[3]) / 2;
                double y = Double.parseDouble(f[2]) + Double.parseDouble(f[4]) / 2;
                sc.m_6375_(x, y, 0);
                found = l;
                break;
            }
        }
        UiProbe.write("uiprobe-client.txt", "CLICK " + spec + " -> " + (found == null ? "NOT FOUND class="
                + (sc == null ? "null" : sc.getClass().getName()) : found) + "\n", true);
    }

    // ---- 4.7.72 native HUD records and shots ----
    private String hudRec;
    private int hudRecWait;
    private String hudShot;
    private int hudCfg = -1;
    private int hudWait;

    /** The LM client's HUD layout ("H element x y w h action \"lines\""), or empty. */
    @SuppressWarnings("unchecked")
    static List<String> hudLayout() {
        try {
            var m = Class.forName("com.dbzlegacy.adaptivedifficulty.client.HudOverlay").getDeclaredMethod("debugLayout");
            m.setAccessible(true);
            return (List<String>) m.invoke(null);
        } catch (Throwable t) {
            return List.of();
        }
    }

    /**
     * 4.7.73: the HUD's drawn rectangles are inside the screen, do not overlap each other, and the Momentum meter ends
     * above vanilla's action bar row (68 px from the bottom). "ok" or the first problem.
     */
    static String hudLayoutVerdict(List<String> layout, int gw, int gh) {
        List<int[]> rects = new java.util.ArrayList<>();
        List<String> names = new java.util.ArrayList<>();
        for (String l : layout) {
            String[] f = l.split(" ");
            if (f.length < 6) {
                continue;
            }
            int x = Integer.parseInt(f[2]), y = Integer.parseInt(f[3]), w = Integer.parseInt(f[4]), h = Integer.parseInt(f[5]);
            if (x < 0 || y < 0 || x + w > gw || y + h > gh) {
                return "off screen: " + f[1] + " at " + x + "," + y + " " + w + "x" + h + " in " + gw + "x" + gh;
            }
            if (("momentum".equals(f[1]) || "spar".equals(f[1]) || "potential".equals(f[1])) && y + h > gh - 68) {
                return f[1] + " over the action bar: bottom " + (y + h) + " > " + (gh - 68);
            }
            for (int i = 0; i < rects.size(); i++) {
                int[] r = rects.get(i);
                if (x < r[0] + r[2] && r[0] < x + w && y < r[1] + r[3] && r[1] < y + h) {
                    return "overlap: " + f[1] + " and " + names.get(i);
                }
            }
            rects.add(new int[] {x, y, w, h});
            names.add(f[1]);
        }
        return "ok (" + rects.size() + " elements, gui " + gw + "x" + gh + ")";
    }

    /** Record the HUD after a few frames with no screen open, then tell the server which elements were drawn. */
    private boolean hudTick(Minecraft mc) {
        if (hudRec != null) {
            if (hudRecWait-- > 0) {
                return true;
            }
            var win = mc.m_91268_();
            StringBuilder sb = new StringBuilder("HUDREC " + hudRec + " gui=" + win.m_85445_() + "x" + win.m_85446_()
                    + " scale=" + win.m_85449_() + "\n");
            java.util.LinkedHashSet<String> els = new java.util.LinkedHashSet<>();
            for (String l : hudLayout()) {
                sb.append("  ").append(l).append("\n");
                els.add(l.split(" ")[1]);
            }
            UiProbe.write("uiprobe-client.txt", sb.toString(), true);
            Screenshot.m_92295_(mc.f_91069_, "ui-rec-hud-" + hudRec + ".png", mc.m_91385_(), msg -> { });
            String verdict = hudLayoutVerdict(hudLayout(), win.m_85445_(), win.m_85446_());
            sb.append("  LAYOUT ").append(verdict).append("\n");
            UiProbe.write("uiprobe-client.txt", "  LAYOUT " + verdict + "\n", true);
            if (mc.f_91074_ != null && mc.f_91074_.f_108617_ != null) {
                mc.f_91074_.f_108617_.m_246175_("uihudrec " + hudRec + " "
                        + (els.isEmpty() ? "-" : String.join(",", els)) + " " + verdict);
            }
            hudRec = null;
            return true;
        }
        if (hudShot == null) {
            return false;
        }
        if (hudWait > 0) {
            hudWait--;
            return true;
        }
        int[][] cfgs = use == null ? CONFIGS : use;
        if (hudCfg >= 0) {
            var win = mc.m_91268_();
            StringBuilder sb = new StringBuilder("HUDSHOT " + hudShot + " cfg=" + NAMES[hudCfg] + " gui="
                    + win.m_85445_() + "x" + win.m_85446_() + " scale=" + win.m_85449_() + "\n");
            for (String l : hudLayout()) {
                sb.append("  ").append(l).append("\n");
            }
            UiProbe.write("uiprobe-client.txt", sb.toString(), true);
            Screenshot.m_92295_(mc.f_91069_, "ui-hud-" + hudShot + "-" + NAMES[hudCfg] + ".png", mc.m_91385_(), msg -> { });
        }
        hudCfg++;
        if (hudCfg >= cfgs.length) {
            hudShot = null;
            hudCfg = -1;
            next(mc);
            return true;
        }
        apply(mc, cfgs[hudCfg]);
        hudWait = 12;
        return true;
    }

    private void record(Minecraft mc, Screen s, String cfgName) {
        var win = mc.m_91268_();
        int gw = win.m_85445_(), gh = win.m_85446_();
        StringBuilder sb = new StringBuilder();
        sb.append("SCREEN ").append(cue).append(" cfg=").append(cfgName).append(" fb=").append(win.m_85441_()).append('x')
                .append(win.m_85442_()).append(" gui=").append(gw).append('x').append(gh).append(" scale=")
                .append(win.m_85449_()).append(" class=").append(s.getClass().getSimpleName())
                .append(" fps=").append(mc.m_260875_()).append('\n');
        for (String l : nativeLayout(s)) {
            sb.append("  N ").append(l).append("\n");
        }
        List<? extends GuiEventListener> kids = s.m_6702_();
        for (GuiEventListener k : kids) {
            if (k instanceof AbstractWidget w) {
                String label = w.m_6035_() == null ? "" : w.m_6035_().getString().replace('\n', ' ');
                int tw = mc.f_91062_.m_92895_(label);
                sb.append("  W ").append(w.getClass().getSimpleName()).append(' ').append(w.m_252754_()).append(' ')
                        .append(w.m_252907_()).append(' ').append(w.m_5711_()).append(' ').append(w.m_93694_())
                        .append(" vis=").append(w.f_93624_).append(" tw=").append(tw).append(" \"").append(label)
                        .append("\"\n");
            } else {
                sb.append("  L ").append(k.getClass().getSimpleName()).append('\n');
            }
        }
        UiProbe.write("uiprobe-client.txt", sb.toString(), true);
    }

    private void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || done) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        if (pendingClick != null) {
            String c = pendingClick;
            pendingClick = null;
            doClick(mc, c);
        }
        if (worldShot != null && --worldWait <= 0) {
            if (mc.f_91080_ != null) {
                mc.m_91152_(null);
                worldWait = 5;
            } else {
                Screenshot.m_92295_(mc.f_91069_, worldShot, mc.m_91385_(), msg -> { });
                UiProbe.write("uiprobe-client.txt", "WORLDREC " + worldShot + "\n", true);
                worldShot = null;
            }
        }
        if (pendingShot != null) {
            String f = pendingShot;
            pendingShot = null;
            Screenshot.m_92295_(mc.f_91069_, f, mc.m_91385_(), msg -> { });
        }
        if (chamberCue != null && mc.f_91074_ != null) {
            chamberTick(mc);
            return;
        }
        if (keyCue != null && mc.f_91074_ != null) {
            keyTick(mc);
            return;
        }
        if (!joined) {
            if (mc.f_91080_ == null || mc.f_91073_ != null || mc.m_91265_() != null || settle++ < 40) {
                return;
            }
            join(mc);
            joined = true;
            return;
        }
        if ((mc.f_91074_ == null || mc.f_91073_ == null)
                && mc.f_91080_ instanceof net.minecraft.client.gui.screens.DisconnectedScreen && joins < 3) {
            joins++;
            join(mc);
            return;
        }
        // Another mod's one-time popup on a fresh client (the bloodline picker) must never cover a menu shot: close it
        // whenever it shows. It is not an LM screen, and the test account has nothing to pick.
        if (mc.f_91080_ != null && POPUPS.contains(mc.f_91080_.getClass().getSimpleName())) {
            UiProbe.write("uiprobe-client.txt", "POPUP closed " + mc.f_91080_.getClass().getName() + "\n", true);
            mc.m_91152_(null);
            if (cueScreen != null) {
                // The menu it covered is gone. Wait for the cue's screen again; if it does not come back, the usual
                // no-screen timeout moves on. Never send an extra "uinext" here: the server's HUD mock steps also
                // wait for it and would skip ahead.
                cueScreen = null;
                wait = 0;
                cfg = -1;
                timeout = 0;
            }
            return;
        }
        if (hudTick(mc)) {
            timeout = 0;
            return;
        }
        if (cue == null) {
            if (++timeout > 20 * 900) {
                done = true;
                mc.m_91395_();
            }
            return;
        }
        if (use == null) {
            if (calib < 0) {
                apply(mc, CONFIGS[0]);
                calib = 20;
                return;
            }
            if (calib-- > 0) {
                return;
            }
            var w0 = mc.m_91268_();
            use = w0.m_85441_() == CONFIGS[0][0] && w0.m_85442_() == CONFIGS[0][1] ? CONFIGS : FALLBACK;
            UiProbe.write("uiprobe-client.txt", "CALIBRATE fb=" + w0.m_85441_() + "x" + w0.m_85442_() + " use="
                    + (use == CONFIGS ? "full" : "fallback") + "\n", true);
        }
        if (cueScreen == null) {
            Screen s = mc.f_91080_;
            if (s != null && lmScreen(s)) {
                cueScreen = s;
                wait = 4;
            } else if (++timeout > 200) {
                UiProbe.write("uiprobe-client.txt", "NOSCREEN " + cue + " got="
                        + (s == null ? "null" : s.getClass().getName()) + "\n", true);
                cue = null;
                next(mc);
            }
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (mc.f_91080_ == null) {
            UiProbe.write("uiprobe-client.txt", "CLOSED " + cue + "\n", true);
            cue = null;
            next(mc);
            return;
        }
        if (cfg >= 0) {
            String name = NAMES[cfg] + (scrolled ? "-end" : "");
            record(mc, mc.f_91080_, name);
            String idx = cue.split(" ")[0];
            String shot = "ui-" + String.format("%03d", Integer.parseInt(idx)) + "-" + name + ".png";
            Screenshot.m_92295_(mc.f_91069_, shot, mc.m_91385_(), msg -> { });
            if (!scrolled) {
                // Wheel far down at the panel center: KaiPath clamps to the page's last scroll position.
                var win = mc.m_91268_();
                mc.f_91080_.m_6050_(win.m_85445_() / 2.0, win.m_85446_() / 2.0, -10000.0);
                scrolled = true;
                wait = 3;
                return;
            }
            scrolled = false;
        }
        cfg++;
        if (cfg >= CONFIGS.length) {
            cue = null;
            fpsCue = false;
            next(mc);
            return;
        }
        apply(mc, use[cfg]);
        wait = fpsCue ? 26 : 8;
    }
}
