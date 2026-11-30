package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.progression.ProgressionData;
import com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.6 part D probe (test only): the challenge page's Kind and Wants buttons and its line, the ranked gate at 3,
 * the challenge notice naming PU training, each fighter's own PU opt-in, and the activity gate: a PU-training bout
 * needs no damage to stay alive (it still ends on distance), a plain friendly bout with no damage still ends on the
 * grace. {@link #run} does the instant checks and queues the bouts; {@link #tick} (UiProbe calls it every server tick)
 * runs them. Only the challenge pick page is checked among menus (the post page is untouched by this part).
 *
 * <p>Lines: {@code V486 CHALLENGE <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V486Challenge {
    private V486Challenge() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer f1;
    private static ServerPlayer f2;
    private static final List<ServerPlayer> crowd = new ArrayList<>();
    private static final List<String> madeDojos = new ArrayList<>();
    private static GameType savedMode;
    private static boolean savedHud;
    private static int savedGate;
    private static BoardSpar.Bout bout;
    private static long boutAt;

    // ------------------------------------------------------------------ scheduler

    private static void later(int ticks, Runnable r) {
        int last = STEPS.isEmpty() ? now : STEPS.peekLast().at();
        STEPS.add(new Step(last + ticks, r));
    }

    /** UiProbe calls this every server tick; true while steps remain. {@code done} runs once at the end. */
    public static boolean tick(Runnable done) {
        if (STEPS.isEmpty()) {
            if (onDone != null) {
                Runnable r = onDone;
                onDone = null;
                r.run();
            }
            return false;
        }
        onDone = done;
        now++;
        while (!STEPS.isEmpty() && STEPS.peekFirst().at() <= now) {
            Step s = STEPS.pollFirst();
            try {
                s.work().run();
            } catch (Throwable t) {
                line("STEP error " + t, false, "");
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v486 challenge step", t);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private static void line(String what, boolean ok, String detail) {
        note.accept("V486 CHALLENGE " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    @SuppressWarnings("unchecked")
    private static void online(MinecraftServer server, ServerPlayer p, boolean on) throws Exception {
        java.lang.reflect.Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11196_");
        f.setAccessible(true);
        List<ServerPlayer> list = (List<ServerPlayer>) f.get(server.m_6846_());
        java.lang.reflect.Field g = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11197_");
        g.setAccessible(true);
        Map<UUID, ServerPlayer> by = (Map<UUID, ServerPlayer>) g.get(server.m_6846_());
        if (on) {
            if (!list.contains(p)) {
                list.add(p);
            }
            by.put(p.m_20148_(), p);
        } else {
            list.remove(p);
            by.remove(p.m_20148_());
        }
    }

    private static ServerPlayer fake(ServerLevel level, String name) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe486c:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        return p;
    }

    /** A dojo record only (no plot build): enough for "is in a dojo" (the crowd on the challenge page). */
    private static void paperDojo(ServerPlayer master, String name) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = master.m_20148_().toString();
        d.masterName = master.m_7755_().getString();
        d.name = name;
        d.style = "MELEE";
        d.open = true;
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        DojoStore.get().dojos.put(d.masterUuid, d);
        madeDojos.add(d.masterUuid);
    }

    private static void setGate(ServerPlayer p, int n) {
        DojoStore.get().player(p.m_20148_().toString(), p.m_7755_().getString()).unrankedSpars = n;
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static GuiOpenPacket open(ServerPlayer p, String page) {
        return last(UltraScreenSpec.captureSends(() -> UltraDojoScreens.openSystem(p, page)));
    }

    private static GuiOpenPacket act(ServerPlayer p, String action, String arg) {
        return last(UltraScreenSpec.captureSends(() -> UltraDojoScreens.handle(p, action, arg)));
    }

    private static String text(GuiOpenPacket p) {
        if (p == null) {
            return "";
        }
        StringBuilder lines = new StringBuilder();
        try {
            for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
                lines.append(' ').append(el.isJsonPrimitive() ? el.getAsString() : "");
            }
        } catch (RuntimeException e) {
            lines.append(p.linesJson());
        }
        return lines.toString().replaceAll("§.", "").replace("\\u0027", "'").replaceAll("\\s+", " ");
    }

    private static String bare(String id) {
        if (id.startsWith("@")) {
            int c = id.indexOf(':');
            return c < 0 ? id : id.substring(c + 1);
        }
        return id;
    }

    /** The first button whose id contains {@code idPart}, or whose label contains it after "label=": {id, label, style}. */
    private static String[] button(GuiOpenPacket p, String idPart) {
        if (p == null) {
            return null;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            String id = bare(b.has("id") ? b.get("id").getAsString() : "");
            String label = b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "";
            if ((!idPart.startsWith("label=") && id.contains(idPart))
                    || (idPart.startsWith("label=") && label.contains(idPart.substring(6)))) {
                return new String[] {id, label, b.has("style") ? b.get("style").getAsString() : "",
                        b.has("w") ? b.get("w").getAsString() : ""};
            }
        }
        return null;
    }

    private static int countButtons(GuiOpenPacket p, String idPart) {
        int n = 0;
        if (p == null) {
            return 0;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            if (bare(b.has("id") ? b.get("id").getAsString() : "").contains(idPart)) {
                n++;
            }
        }
        return n;
    }

    private static int minButtonWidth(GuiOpenPacket p) {
        int min = Integer.MAX_VALUE;
        if (p == null) {
            return -1;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            if (b.has("w")) {
                min = Math.min(min, b.get("w").getAsInt());
            }
        }
        return min == Integer.MAX_VALUE ? -1 : min;
    }

    private static String lbl(String[] b) {
        return b == null ? "none" : b[1] + " (" + b[0] + ")";
    }

    private static boolean ended(BoardSpar.Bout b) {
        return b == null || BoardSpar.boutOf(b.a) != b;
    }

    private static String resultText(UUID id) {
        BoardSpar.Result r = BoardSpar.result(id);
        return r == null ? "no result" : String.join(" / ", r.lines()).replaceAll("§.", "");
    }

    private static long puPoints(ServerPlayer p) {
        long sum = 0;
        for (int i = 1; i <= 30; i++) {
            sum += ProgressionData.storedGetLong(p, "potentialunlock_points_to_level_" + i, 0L);
        }
        return sum;
    }

    /** A 1-damage melee hit from {@code from} on {@code to} through the real damage path. */
    private static void tap(ServerPlayer from, ServerPlayer to) {
        to.m_150110_().f_35934_ = false;
        to.f_19802_ = 0;
        to.m_6469_(from.m_269291_().m_269333_(from), 1.0f);
        to.m_20334_(0.0, 0.0, 0.0);
        to.f_19864_ = true;
    }

    /** Set the draft's Looking for to {@code w} by cycling the real button action. */
    private static void want(ServerPlayer p, BoardSpar.Want w) {
        for (int i = 0; i < 3 && BoardSpar.draft(p.m_20148_()).want() != w; i++) {
            BoardSpar.apply(p, BoardSpar.ACT_WANT, "");
        }
    }

    private static void place(ServerPlayer p, double x, double z) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        if (p == player) {
            DojoWorld.teleport(p, level, x, DojoWorld.FLOOR_Y + 1, z, 0f);
        } else {
            p.m_6034_(x, DojoWorld.FLOOR_Y + 1, z);
        }
    }

    // ------------------------------------------------------------------ the checks

    public static void run(ServerPlayer p, Consumer<String> out, BiConsumer<String, List<GuiOpenPacket>> keep) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        crowd.clear();
        madeDojos.clear();
        List<String> st = new ArrayList<>(BoardSpar.selfTest());
        line("SELFTEST BoardSpar self-test (gate 3, challenge text names the want, PU sessions skip the damage check)",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        line("GATE ranked unlocks after 3 friendly spars (DojoCatalog.RANKED_GATE)", DojoCatalog.RANKED_GATE == 3,
                "RANKED_GATE=" + DojoCatalog.RANKED_GATE);
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            return;
        }
        try {
            page(keep);
        } catch (Throwable t) {
            line("PAGE error " + t, false, "");
        }
        try {
            budget(keep);
        } catch (Throwable t) {
            line("FIT error " + t, false, "");
        }
        try {
            gate();
        } catch (Throwable t) {
            line("GATE error " + t, false, "");
        }
        try {
            challengeNotice();
        } catch (Throwable t) {
            line("NOTICE error " + t, false, "");
            cleanup();
        }
    }

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            throw new IllegalStateException("the dojo world is not loaded");
        }
        savedMode = player.f_8941_.m_9290_();
        player.m_143403_(GameType.SURVIVAL);
        savedHud = LmHud.enabled(player);
        LmHud.set(player, true);
        savedGate = BoardSpar.unranked(player.m_20148_());
        f1 = fake(level, "V486Chal1");
        f2 = fake(level, "V486Chal2");
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        if (DojoService.dojoOf(f1) == null) {
            DojoService.found(f1, "V486 Challenge Dojo", "KI", "", List.of());
            madeDojos.add(f1.m_20148_().toString());
        }
        if (DojoService.dojoOf(f2) == null) {
            paperDojo(f2, "V486 Paper Dojo");
        }
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(player));
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(f1));
        DojoPlacer.finishNow();
        BoardSpar.setDraft(player.m_20148_(), false, 0);
        want(player, BoardSpar.Want.TP);
        note.accept("V486 CHALLENGE SETUP mine=" + DojoService.dojoOf(player).name + " f1=" + DojoService.dojoOf(f1).name
                + " hud=" + LmHud.active(player));
    }

    /** The challenge page: Kind and Wants, the line, re-render on tap, the post page's taps unchanged. */
    private static void page(BiConsumer<String, List<GuiOpenPacket>> keep) {
        setGate(player, DojoCatalog.RANKED_GATE);
        BoardSpar.setDraft(player.m_20148_(), false, 0);
        want(player, BoardSpar.Want.TP);
        GuiOpenPacket pg = open(player, "pick_challenge");
        String t = text(pg);
        String[] kind = button(pg, "board_mode");
        String[] wants = button(pg, "board_want");
        keep.accept("v486challenge unlocked", List.of(pg));
        line("PAGE the challenge page shows Kind and Wants (the draft actions, tagged with the page)",
                pg != null && "pick_challenge".equals(pg.pageId()) && kind != null && wants != null
                        && kind[0].endsWith("board_mode:pick_challenge") && kind[1].equals("Kind - Friendly")
                        && wants[0].endsWith("board_want:pick_challenge") && wants[1].equals("Wants - TP"),
                lbl(kind) + " " + lbl(wants));
        line("PAGE the line names kind and wager; 'set it on Post a spar first' is gone; the PU note is there",
                t.contains("Challenge one player to a friendly spar, no wager.") && !t.contains("Post a spar first")
                        && t.contains("Potential Unlock trains only in friendly spars, never in ranked ones.")
                        && !t.contains("Ranked unlocks after"), t.trim());
        int minW = minButtonWidth(pg);
        line("PAGE every button is at least 80 px wide", minW >= 80, "min w=" + minW);
        // Kind: friendly -> ranked, re-rendering the challenge page (not the post page).
        String msg = BoardSpar.apply(player, BoardSpar.ACT_MODE, "pick_challenge");
        BoardSpar.setDraft(player.m_20148_(), false, 0);
        GuiOpenPacket k1 = act(player, BoardSpar.ACT_MODE, "pick_challenge");
        line("PAGE tapping Kind flips the draft and re-renders the challenge page with the new line",
                k1 != null && "pick_challenge".equals(k1.pageId()) && BoardSpar.draft(player.m_20148_()).ranked()
                        && "Kind - Ranked".equals(lbl(button(k1, "board_mode")).split(" \\(")[0])
                        && text(k1).contains("Challenge one player to a ranked spar, no wager.")
                        && msg.startsWith("Next challenge: "),
                (k1 == null ? "no page" : k1.pageId()) + " " + lbl(button(k1, "board_mode")) + " | " + text(k1).trim()
                        + " | notice " + msg);
        // Wants on a ranked draft: TP -> PU training (the line does not promise PU on a ranked spar).
        GuiOpenPacket w1 = act(player, BoardSpar.ACT_WANT, "pick_challenge");
        boolean w1ok = w1 != null && "pick_challenge".equals(w1.pageId())
                && BoardSpar.draft(player.m_20148_()).want() == BoardSpar.Want.POTENTIAL
                && "Wants - PU training".equals(lbl(button(w1, "board_want")).split(" \\(")[0])
                && text(w1).contains("to a ranked spar, no wager.");
        // Kind back to friendly: the line now names PU training.
        GuiOpenPacket k2 = act(player, BoardSpar.ACT_MODE, "pick_challenge");
        keep.accept("v486challenge pu", List.of(k2));
        boolean k2ok = k2 != null && text(k2).contains("Challenge one player to a friendly spar for PU training, no wager.");
        GuiOpenPacket w2 = act(player, BoardSpar.ACT_WANT, "pick_challenge");
        boolean w2ok = w2 != null && BoardSpar.draft(player.m_20148_()).want() == BoardSpar.Want.ANY
                && "Wants - Anything".equals(lbl(button(w2, "board_want")).split(" \\(")[0])
                && text(w2).contains("friendly spar, open to anything, no wager.");
        GuiOpenPacket w3 = act(player, BoardSpar.ACT_WANT, "pick_challenge");
        boolean w3ok = w3 != null && BoardSpar.draft(player.m_20148_()).want() == BoardSpar.Want.TP
                && "Wants - TP".equals(lbl(button(w3, "board_want")).split(" \\(")[0])
                && text(w3).contains("to a friendly spar, no wager.") && "pick_challenge".equals(w3.pageId());
        line("PAGE tapping Wants cycles TP -> PU training -> Anything -> TP, the line follows, the page stays",
                w1ok && k2ok && w2ok && w3ok, "w1=" + w1ok + " " + text(w1).trim() + " | k2=" + k2ok + " "
                        + text(k2).trim() + " | w2=" + w2ok + " " + text(w2).trim() + " | w3=" + w3ok);
        // The post page's own taps (no arg) still reopen Post a spar.
        GuiOpenPacket post = act(player, BoardSpar.ACT_MODE, "");
        GuiOpenPacket post2 = act(player, BoardSpar.ACT_MODE, "");
        line("PAGE Kind tapped on Post a spar still reopens Post a spar (unchanged)",
                post != null && "board_post".equals(post.pageId()) && post2 != null && "board_post".equals(post2.pageId())
                        && !BoardSpar.draft(player.m_20148_()).ranked(),
                (post == null ? "none" : post.pageId()) + " / " + (post2 == null ? "none" : post2.pageId()));
        // A second page of names keeps its page index through a tap.
        GuiOpenPacket pg1 = act(player, BoardSpar.ACT_WANT, "pick_challenge:1");
        want(player, BoardSpar.Want.TP);
        line("PAGE a tap from a later page of names re-renders the challenge page (clamped to the pages there are)",
                pg1 != null && pg1.pageId().startsWith("pick_challenge"), pg1 == null ? "none" : pg1.pageId());
    }

    /** The 300 px budget with a full page of names, locked (five text rows) and unlocked. */
    private static void budget(BiConsumer<String, List<GuiOpenPacket>> keep) throws Exception {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        for (int i = 1; i <= 9; i++) {
            ServerPlayer c = fake(level, "V486Crowd" + i);
            crowd.add(c);
            if (DojoService.dojoOf(c) == null) {
                paperDojo(c, "V486 Crowd " + i);
            }
        }
        try {
            // Locked + friendly PU line (two rows) + PU note (two rows) + the gate line: five text rows.
            setGate(player, DojoCatalog.RANKED_GATE - 1);
            BoardSpar.setDraft(player.m_20148_(), false, 0);
            want(player, BoardSpar.Want.POTENTIAL);
            GuiOpenPacket lockedPu = open(player, "pick_challenge");
            keep.accept("v486challenge locked-crowd", List.of(lockedPu));
            int h1 = UltraScreenSelfTest.nativePanelHeight(lockedPu);
            int n1 = countButtons(lockedPu, "board_challenge:");
            want(player, BoardSpar.Want.TP);
            setGate(player, DojoCatalog.RANKED_GATE);
            GuiOpenPacket plain = open(player, "pick_challenge");
            int h2 = UltraScreenSelfTest.nativePanelHeight(plain);
            int n2 = countButtons(plain, "board_challenge:");
            BoardSpar.setDraft(player.m_20148_(), false, 2);
            GuiOpenPacket coins = open(player, "pick_challenge");
            int h3 = UltraScreenSelfTest.nativePanelHeight(coins);
            BoardSpar.setDraft(player.m_20148_(), false, 0);
            List<String> over = UltraScreenSelfTest.overBudgetPages(List.of(lockedPu, plain, coins));
            line("FIT the challenge page fits 300 px with a full page of names (locked with five text rows; unlocked;"
                    + " a coin wager)", h1 > 0 && h1 <= 300 && h2 > 0 && h2 <= 300 && h3 > 0 && h3 <= 300
                            && over.isEmpty() && button(lockedPu, "pick_challenge:1") != null,
                    "locked " + h1 + "px " + n1 + " names; unlocked " + h2 + "px " + n2 + " names; coins " + h3 + "px "
                            + text(coins).trim() + (over.isEmpty() ? "" : " over " + over));
        } finally {
            for (ServerPlayer c : crowd) {
                online(player.m_20194_(), c, false);
                DojoStore.get().dojos.remove(c.m_20148_().toString());
            }
            crowd.clear();
        }
    }

    /** Gate 3: locked at 2 (dim Kind, "1 to go", ranked challenge refused); unlocked at 3 (Kind toggles, ranked post). */
    private static void gate() {
        UUID me = player.m_20148_();
        setGate(player, DojoCatalog.RANKED_GATE - 1);
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.TP);
        GuiOpenPacket locked = open(player, "pick_challenge");
        String[] kind = button(locked, "label=Kind - Friendly");
        line("GATE 2 counted friendly spars: Kind is dim 'Kind - Friendly' and the page says 1 to go",
                kind != null && !kind[0].contains("board_mode") && button(locked, "board_mode") == null
                        && text(locked).contains("Ranked unlocks after " + DojoCatalog.RANKED_GATE
                        + " friendly spars: 1 to go."), lbl(kind) + " style=" + (kind == null ? "" : kind[2]) + " | "
                        + text(locked).trim());
        GuiOpenPacket tap = act(player, BoardSpar.ACT_MODE, "pick_challenge");
        String tapMsg = BoardSpar.apply(player, BoardSpar.ACT_MODE, "pick_challenge");
        line("GATE locked: a Kind tap is refused with the unlock message and the challenge page stays",
                !BoardSpar.draft(me).ranked() && tap != null && "pick_challenge".equals(tap.pageId())
                        && tapMsg.startsWith("Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars."),
                tapMsg);
        BoardSpar.setDraft(me, true, 0);
        String refused = BoardSpar.apply(player, BoardSpar.ACT_CHALLENGE, f1.m_20148_().toString());
        boolean noPost = BoardSpar.postOf(me) == null;
        BoardSpar.setDraft(me, false, 0);
        line("GATE locked: a ranked challenge is refused with the unlock message (same as the post page), nothing posted",
                noPost && refused.equals("Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars. You have "
                        + (DojoCatalog.RANKED_GATE - 1) + "."), refused);
        setGate(player, DojoCatalog.RANKED_GATE);
        GuiOpenPacket open3 = act(player, BoardSpar.ACT_MODE, "pick_challenge");
        boolean toggled = BoardSpar.draft(me).ranked() && "Kind - Ranked".equals(
                lbl(button(open3, "board_mode")).split(" \\(")[0]);
        String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
        BoardSpar.Post mine = BoardSpar.postOf(me);
        boolean rankedPost = mine != null && mine.ranked();
        BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
        BoardSpar.setDraft(me, false, 0);
        line("GATE 3 counted friendly spars: Kind toggles to Ranked and the board takes a ranked post", toggled
                && rankedPost && !text(open3).contains("Ranked unlocks after"), posted);
    }

    /** f1 (PU) challenges the player (TP): the notice names PU training; the board shows PU; accept sets A/B per want. */
    private static void challengeNotice() {
        UUID me = player.m_20148_();
        BoardSpar.setDraft(f1.m_20148_(), false, 0);
        want(f1, BoardSpar.Want.POTENTIAL);
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.TP);
        String r = BoardSpar.apply(f1, BoardSpar.ACT_CHALLENGE, me.toString());
        // The HUD helper joins wrapped toast rows with "/": read them as one sentence.
        String toast = V485Fights.hud(player, LmHud.WAR);
        toast = toast == null ? null : toast.replace('/', ' ');
        line("NOTICE a PU challenge: 'Challenged X to a friendly spar for PU training' and the target's notice names it",
                r.startsWith("Challenged " + player.m_7755_().getString() + " to a friendly spar for PU training, no wager.")
                        && toast != null && toast.contains("challenges you to a friendly spar for PU training"),
                r + " | toast: " + toast);
        GuiOpenPacket board = open(player, "sparboard");
        BoardSpar.Post post = BoardSpar.postOf(f1.m_20148_());
        line("NOTICE the board post shows PU", post != null && post.want() == BoardSpar.Want.POTENTIAL
                && text(board).contains("PU"), text(board).trim());
        String acc = BoardSpar.apply(player, BoardSpar.ACT_ACCEPT, f1.m_20148_().toString());
        bout = BoardSpar.boutOf(me);
        boutAt = System.currentTimeMillis();
        if (bout == null) {
            line("NOTICE the player accepts the challenge", false, acc);
            cleanup();
            return;
        }
        place(f1, bout.cx - 6, bout.cz);
        line("NOTICE accept: the poster (PU) trains, and since 4.8.7 the acceptor of a PU post trains too",
                bout.a.equals(f1.m_20148_()) && bout.potentialA && bout.potentialB
                        && SparringSystem.trainsPotentialInSession(f1) && SparringSystem.trainsPotentialInSession(player),
                acc + " | A=" + bout.potentialA + " B=" + bout.potentialB);
        // 12 s with no damage at all: past the 6 s grace.
        later(20 * 12, V486Challenge::puAlive);
    }

    private static void puAlive() {
        SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
        SparPlayerRuntime rb = SparringSystem.runtime(bout.b);
        long s = (System.currentTimeMillis() - boutAt) / 1000L;
        line("PU a PU bout with no damage is still alive " + s + " s after accept: no grace started, no 'Recover within'",
                !ended(bout) && ra.active && rb.active && ra.graceUntil == 0L && rb.graceUntil == 0L
                        && ra.graceReason.isEmpty() && rb.graceReason.isEmpty(),
                "ended=" + ended(bout) + " grace a=" + ra.graceUntil + "/" + ra.graceReason + " b=" + rb.graceUntil + "/"
                        + rb.graceReason);
        // The acceptor wants TP: a hit on them trains nothing (the movement gate is satisfied, so only the opt-in decides).
        ProgressionData.storedPut(player, "potential_movement_valid_until", System.currentTimeMillis() + 5000L);
        long before = puPoints(player);
        tap(f1, player);
        long after = puPoints(player);
        line("PU the acceptor of a PU post gains PU points from a hit (4.8.7: the acceptor follows the post)",
                after > before,
                before + " -> " + after);
        // Five minutes on the clock: move the start back and let the board's pulse settle it.
        bout.startAt = System.currentTimeMillis() - DojoCatalog.BOUT_TIMEOUT_MS;
        later(20 * 3, () -> {
            line("PU the PU bout runs to the 5-minute clock and settles as time ran out", ended(bout)
                    && resultText(player.m_20148_()).contains("time ran out"), resultText(player.m_20148_()));
            later(20 * 2, V486Challenge::puHitsAndDistance);
        });
    }

    /** The player posts PU, f2 (TP) accepts: hits train the player under PU's own gates; drifting apart still ends it. */
    private static void puHitsAndDistance() {
        UUID me = player.m_20148_();
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.POTENTIAL);
        BoardSpar.setDraft(f2.m_20148_(), false, 0);
        want(f2, BoardSpar.Want.TP);
        String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
        String acc = BoardSpar.apply(f2, BoardSpar.ACT_ACCEPT, me.toString());
        bout = BoardSpar.boutOf(me);
        boutAt = System.currentTimeMillis();
        if (bout == null) {
            line("PU2 f2 accepts the player's PU post", false, posted + " | " + acc);
            cleanup();
            return;
        }
        place(f2, bout.cx + 6, bout.cz);
        line("PU2 the poster (PU) trains and so does the acceptor (4.8.7: a PU post trains the acceptor)",
                bout.potentialA && bout.potentialB,
                "A=" + bout.potentialA + " B=" + bout.potentialB);
        later(20, () -> {
            ProgressionData.storedPut(player, "potential_movement_valid_until", System.currentTimeMillis() + 5000L);
            long before = puPoints(player);
            tap(f2, player);
            long gained = puPoints(player) - before;
            line("PU2 a hit in the PU bout trains the poster's Potential Unlock (moved recently: points accrue)",
                    gained > 0, "+" + gained);
        });
        later(15, () -> {
            ProgressionData.storedRemove(player, "potential_movement_valid_until");
            ProgressionData.storedPut(player, "potential_last_move_x", player.m_20185_());
            ProgressionData.storedPut(player, "potential_last_move_z", player.m_20189_());
            long before = puPoints(player);
            tap(f2, player);
            long gained = puPoints(player) - before;
            line("PU2 a hit without moving trains nothing (PotentialProgression's movement gate unchanged)", gained == 0,
                    "+" + gained);
        });
        // Opposite corners inside the ring (no keep-in): farther apart than the 30-block spar distance.
        later(10, () -> {
            place(player, bout.cx - 11, bout.cz - 11);
            place(f2, bout.cx + 11, bout.cz + 11);
            boutAt = System.currentTimeMillis();
        });
        later(20 * 2, () -> {
            SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
            line("PU2 fighters drift apart in a PU bout: the distance grace starts", !ended(bout)
                    && "fighters moved too far apart".equals(ra.graceReason), "reason=" + ra.graceReason + " dist="
                    + String.format("%.1f", player.m_20270_(f2)));
        });
        later(20 * 5, () -> {
            long s = (System.currentTimeMillis() - boutAt) / 1000L;
            line("PU2 the PU bout still ends on the distance grace (" + s + " s after drifting apart)", ended(bout),
                    resultText(player.m_20148_()));
            later(20 * 2, V486Challenge::plainBout);
        });
    }

    /** A plain friendly bout (both TP) with no damage still ends on the grace: since 4.8.7 the 15 s first-hit grace. */
    private static void plainBout() {
        UUID me = player.m_20148_();
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.TP);
        BoardSpar.setDraft(f2.m_20148_(), false, 0);
        want(f2, BoardSpar.Want.TP);
        String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
        String acc = BoardSpar.apply(f2, BoardSpar.ACT_ACCEPT, me.toString());
        bout = BoardSpar.boutOf(me);
        boutAt = System.currentTimeMillis();
        if (bout == null) {
            line("PLAIN f2 accepts the player's friendly TP post", false, posted + " | " + acc);
            cleanup();
            return;
        }
        place(f2, bout.cx + 6, bout.cz);
        final long[] endedAt = {-1L};
        for (int i = 1; i <= 20; i++) {
            later(20, () -> {
                if (endedAt[0] < 0 && ended(bout)) {
                    endedAt[0] = System.currentTimeMillis() - boutAt;
                }
                long s = (System.currentTimeMillis() - boutAt) / 1000L;
                if (s == 4 || s == 5) {
                    SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
                    note.accept("V486 CHALLENGE PLAIN at " + s + " s: ended=" + ended(bout) + " grace=" + ra.graceReason);
                }
            });
        }
        later(1, () -> {
            line("PLAIN a non-PU friendly bout with no damage still ends on the 15 s first-hit grace (4.8.7)",
                    endedAt[0] >= 13_500L && endedAt[0] <= 17_500L && resultText(player.m_20148_()).contains("time ran out"),
                    "ended " + endedAt[0] + " ms after accept | " + resultText(player.m_20148_()));
            cleanup();
        });
    }

    private static void cleanup() {
        try {
            MinecraftServer server = player.m_20194_();
            UUID me = player.m_20148_();
            if (BoardSpar.boutOf(me) != null) {
                BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
            }
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(me, false, 0);
            want(player, BoardSpar.Want.TP);
            setGate(player, savedGate);
            for (ServerPlayer f : new ServerPlayer[] {f1, f2}) {
                if (f != null) {
                    BoardSpar.onLogout(f.m_20148_());
                    online(server, f, false);
                }
            }
            for (String id : madeDojos) {
                DojoStore.get().dojos.remove(id);
            }
            madeDojos.clear();
            DojoStore.get().markDirty();
            player.m_143403_(savedMode == null ? GameType.SURVIVAL : savedMode);
            LmHud.set(player, savedHud);
            note.accept("V486 CHALLENGE CLEANUP done");
        } catch (Throwable t) {
            note.accept("V486 CHALLENGE CLEANUP error " + t);
        }
    }
}
