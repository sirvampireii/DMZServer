package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.DojoFounding;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LM 4.8.6 Part B probe (test only): dojo upgrades warn when they will destroy the master's builds. A stand-in master
 * with a real plot places blocks the way a master builds (straight into the world, in air cells of a room), then the
 * upgrade page, the style page and the banner picker / editor are read for the warning; buys go through the real
 * button actions. Lines read {@code V486 BUILDWARN <what>: PASS|FAIL | detail}.
 */
public final class V486BuildWarn {
    private V486BuildWarn() {}

    static final String WARN = "will be destroyed";

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void line(Consumer<String> note, String what, boolean ok, String detail) {
        note.accept("V486 BUILDWARN " + what + ": " + pf(ok) + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        if (l != null) {
            SEEN.addAll(l);
        }
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static GuiOpenPacket open(ServerPlayer p, String page) {
        return last(UltraScreenSpec.captureSends(() -> UltraDojoScreens.openSystem(p, page)));
    }

    private static GuiOpenPacket act(ServerPlayer p, String action, String arg) {
        return last(UltraScreenSpec.captureSends(() -> {
            if (!DojoFounding.handle(p, action, arg, new JsonObject())) {
                UltraDojoScreens.handle(p, action, arg);
            }
        }));
    }

    static String text(GuiOpenPacket p) {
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
        return (lines + " " + p.buttonsJson()).replaceAll("§.", "").replace("\\u0027", "'");
    }

    /** The warning line of a page ("Notice ..." through its end), or "" without one. */
    static String warning(GuiOpenPacket p) {
        String t = text(p);
        int w = t.indexOf(WARN);
        if (w < 0) {
            return "";
        }
        int s = t.lastIndexOf("Notice", w);
        int e = t.indexOf(')', w);
        if (e >= 0 && e + 1 < t.length() && t.charAt(e + 1) == '.') {
            e++;                                        // the sentence's full stop
        }
        return t.substring(Math.max(0, s), e < 0 ? Math.min(t.length(), w + 40) : e + 1).trim();
    }

    @SuppressWarnings("unchecked")
    private static void likeClient(ServerPlayer real, ServerPlayer fake, boolean add) {
        try {
            java.lang.reflect.Field f = LmNativeNetwork.class.getDeclaredField("FEATURES");
            f.setAccessible(true);
            java.util.Map<java.util.UUID, java.util.Set<String>> m = (java.util.Map<java.util.UUID, java.util.Set<String>>) f.get(null);
            if (!add) {
                m.remove(fake.m_20148_());
                return;
            }
            java.util.Set<String> s = m.get(real.m_20148_());
            if (s != null) {
                m.put(fake.m_20148_(), s);
            }
        } catch (ReflectiveOperationException ignored) {
            // the budget check then measures the text layout
        }
    }

    static void build(MinecraftServer server, DojoStore.Dojo d) {
        DojoWorld.ensureBuilt(server, d);
        DojoPlacer.finishNow();
    }

    /** Up to {@code n} air cells inside {@code part}'s ground-floor box, one to three blocks over the floor. */
    static List<BlockPos> airIn(ServerLevel lvl, DojoStore.Dojo d, String part, int n) {
        DojoLayout l = DojoLayout.get();
        int[] b = l.boxes.get(part).get(0);
        BlockPos c = DojoWorld.plotCorner(d.plot);
        List<BlockPos> out = new ArrayList<>();
        int mx = (b[0] + b[3]) / 2, mz = (b[2] + b[5]) / 2;
        for (int r = 0; r < 8 && out.size() < n; r++) {
            for (int dx = -r; dx <= r && out.size() < n; dx++) {
                for (int dz = -r; dz <= r && out.size() < n; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockPos at = c.m_7918_(mx + dx, l.floorY + 1, mz + dz);
                    if (lvl.m_8055_(at).m_60795_() && !out.contains(at)) {
                        out.add(at);
                    }
                }
            }
        }
        return out;
    }

    /** The master builds: an emerald block at each spot (straight into the world, as a placed block lands). */
    static void place(ServerLevel lvl, List<BlockPos> at) {
        BlockState em = Blocks.f_50268_.m_49966_();
        for (BlockPos p : at) {
            lvl.m_7731_(p, em, 3);
        }
    }

    static int still(ServerLevel lvl, List<BlockPos> at) {
        int n = 0;
        for (BlockPos p : at) {
            if (lvl.m_8055_(p).m_60713_(Blocks.f_50268_)) {
                n++;
            }
        }
        return n;
    }

    static void clear(ServerLevel lvl, List<BlockPos> at) {
        for (BlockPos p : at) {
            lvl.m_7731_(p, Blocks.f_50016_.m_49966_(), 3);
            DojoBuildRisk.touched(p);
        }
    }

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        if (lvl == null || DojoLayout.get() == null) {
            note.accept("V486 BUILDWARN the dojo world and layout are loaded: FAIL");
            return;
        }
        SEEN.clear();
        ServerPlayer m = net.minecraftforge.common.util.FakePlayerFactory.get(lvl, new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes("uiprobe486buildwarn:master".getBytes(StandardCharsets.UTF_8)),
                "ProbeWarnMaster"));
        DojoStore.get().dojos.remove(m.m_20148_().toString());
        likeClient(player, m, true);
        DojoStore.Dojo d = V485Design.found(m, "Probe Warn Hall");
        List<BlockPos> placed = new ArrayList<>();
        try {
            String self = DojoBuildRisk.selfTest();
            line(note, "boot self-test (covers rule, warning copy, block rule)", self.startsWith("OK"), self);
            // a basic hall: rings 1, training 1, meditation 1, quarters 1 (4 of 29 tiers: basic, far from 34%)
            V485Design.set(d, 0, 0, 0, 1);
            d.upgrades.put(DojoCatalog.TRAINING, 1);
            d.upgrades.put(DojoCatalog.MEDITATION, 1);
            d.upgrades.put(DojoCatalog.QUARTERS, 1);
            d.points = 5000;
            d.identityChangedAt = 0L;
            build(server, d);
            DojoState now = DojoState.of(d);
            boolean roomOnly = now.next(DojoCatalog.TRAINING).tier == now.tier
                    && now.next(DojoCatalog.QUARTERS).tier == now.tier;
            line(note, "test dojo built, basic, a training or quarters upgrade stays basic", DojoWorld.ready(d) && roomOnly,
                    d.builtSignature);

            // ---- no builds anywhere: no warning on any page, every check finds nothing
            String[] keys = {DojoBuildRisk.upgradeKey(DojoCatalog.TRAINING), DojoBuildRisk.upgradeKey(DojoCatalog.QUARTERS),
                DojoBuildRisk.upgradeKey(DojoCatalog.ARENA), DojoBuildRisk.styleKey("MELEE"), DojoBuildRisk.BANNER_KEY};
            List<String> found = new ArrayList<>();
            for (String k : keys) {
                DojoBuildRisk.Risk r = DojoBuildRisk.fresh(server, d, k);
                if (r.any()) {
                    found.add(k + "=" + r.logText());
                }
            }
            line(note, "a freshly built hall with no builds: every check finds nothing (whole plot too)", found.isEmpty(),
                    found.toString());
            String[] pages = {"dojo_up:" + DojoCatalog.TRAINING, "dojo_up:" + DojoCatalog.QUARTERS,
                "dojo_up:" + DojoCatalog.ARENA, "dojo_style_ask:MELEE", "dojo_banner", "dojo_banner_edit"};
            List<String> warned = new ArrayList<>();
            for (String pg : pages) {
                GuiOpenPacket got = open(m, pg);
                if (got == null || !warning(got).isEmpty()) {
                    warned.add(pg + (got == null ? " (no page)" : " " + warning(got)));
                }
            }
            line(note, "no builds anywhere: no warning on the upgrade, style, banner picker or editor pages",
                    warned.isEmpty(), warned.toString());

            // ---- three blocks in the training hall
            placed.addAll(airIn(lvl, d, DojoCatalog.TRAINING, 3));
            place(lvl, placed);
            for (BlockPos p : placed) {
                DojoBuildRisk.touched(p);              // what the place event does for a master's block
            }
            long t0 = System.nanoTime();
            GuiOpenPacket up = open(m, "dojo_up:" + DojoCatalog.TRAINING);
            long firstMs = (System.nanoTime() - t0) / 1_000_000L;
            keep.accept("v486buildwarn upgrade-room-warning", up == null ? List.of() : List.of(up));
            String w = warning(up);
            line(note, "3 blocks placed in the training hall: its upgrade page names the room and the count",
                    placed.size() == 3 && w.contains("Notice") && w.contains("This upgrade rebuilds the training hall, and "
                            + "your builds there will be destroyed (about 3 blocks)."), w);
            t0 = System.nanoTime();
            GuiOpenPacket again = open(m, "dojo_up:" + DojoCatalog.TRAINING);
            long cachedMs = (System.nanoTime() - t0) / 1_000_000L;
            line(note, "the warning sits before the Buy button (the page still offers Buy)",
                    again != null && again.buttonsJson().contains("do:dojo_buy:" + DojoCatalog.TRAINING)
                            && warning(again).equals(w), "");
            GuiOpenPacket other = open(m, "dojo_up:" + DojoCatalog.QUARTERS);
            line(note, "an unaffected room (master quarters) shows no warning", other != null && warning(other).isEmpty(),
                    warning(other));

            // ---- timing: a room scan, the whole plot, a cached reopen
            long r0 = System.nanoTime();
            DojoBuildRisk.Risk room = DojoBuildRisk.fresh(server, d, DojoBuildRisk.upgradeKey(DojoCatalog.TRAINING));
            long roomMs = (System.nanoTime() - r0) / 1_000_000L;
            r0 = System.nanoTime();
            DojoBuildRisk.Risk whole = DojoBuildRisk.fresh(server, d, DojoBuildRisk.BANNER_KEY);
            long wholeMs = (System.nanoTime() - r0) / 1_000_000L;
            line(note, "the room check scans the room only, the whole-plot check every part (same 3 blocks)",
                    !room.wholeHall() && room.total() == 3 && whole.wholeHall() && whole.total() == 3,
                    room.logText() + " / " + whole.logText());
            line(note, "upgrade page opens fast: a cached reopen does not rescan", cachedMs <= Math.max(50L, firstMs),
                    "first open " + firstMs + " ms, cached reopen " + cachedMs + " ms, room scan " + roomMs
                            + " ms, whole-plot scan " + wholeMs + " ms");

            // ---- whole-hall cases: style and banner pages
            GuiOpenPacket style = open(m, "dojo_style_ask:MELEE");
            keep.accept("v486buildwarn style-warning", style == null ? List.of() : List.of(style));
            line(note, "style page: a style change with builds in the plot shows the whole-hall warning",
                    warning(style).contains("This style change refits the whole hall, and your builds in the dojo will be "
                            + "destroyed (about 3 blocks)."), warning(style));
            GuiOpenPacket pick = open(m, "dojo_banner");
            keep.accept("v486buildwarn banner-picker-warning", pick == null ? List.of() : List.of(pick));
            line(note, "banner picker: the whole-hall warning", warning(pick).contains("This new banner refits the whole "
                    + "hall, and your builds in the dojo will be destroyed"), warning(pick));
            GuiOpenPacket edit = open(m, "dojo_banner_edit");
            line(note, "banner editor (Save): the whole-hall warning (the design differs from the hall's)",
                    warning(edit).contains("refits the whole hall"), warning(edit));

            // ---- buy as warned: the blocks go, as the page said
            open(m, "dojo_up:" + DojoCatalog.TRAINING);
            int pts = d.points;
            GuiOpenPacket bought = act(m, "dojo_buy", DojoCatalog.TRAINING);
            boolean queued = DojoPlacer.busy(d.masterUuid);
            DojoPlacer.finishNow();
            line(note, "buy after the warning goes ahead (one tap) and rebuilds only the room",
                    DojoService.tier(d, DojoCatalog.TRAINING) == 2 && d.points < pts && queued && DojoWorld.ready(d)
                            && d.builtSignature.contains("|t=1|"), text(bought).contains("Bought") + " " + d.builtSignature);
            line(note, "the 3 warned blocks are gone after the build", still(lvl, placed) == 0,
                    still(lvl, placed) + " of " + placed.size() + " still stand");
            clear(lvl, placed);
            placed.clear();

            // ---- blocks in another room survive a room upgrade there is no warning for
            List<BlockPos> quarters = airIn(lvl, d, DojoCatalog.QUARTERS, 2);
            placed.addAll(quarters);
            place(lvl, quarters);
            quarters.forEach(DojoBuildRisk::touched);
            GuiOpenPacket med = open(m, "dojo_up:" + DojoCatalog.TRAINING);
            line(note, "blocks in the quarters: the training hall page (a room that doesn't touch it) shows no warning",
                    med != null && warning(med).isEmpty(), warning(med));
            act(m, "dojo_buy", DojoCatalog.TRAINING);
            DojoPlacer.finishNow();
            line(note, "... and buying it leaves the quarters' blocks standing", still(lvl, quarters) == quarters.size()
                    && DojoService.tier(d, DojoCatalog.TRAINING) == 3, still(lvl, quarters) + " of " + quarters.size());
            clear(lvl, placed);
            placed.clear();

            // ---- stale page: opened with no builds, the master builds, then Buy
            GuiOpenPacket clean = open(m, "dojo_up:" + DojoCatalog.QUARTERS);
            List<BlockPos> late = airIn(lvl, d, DojoCatalog.QUARTERS, 2);
            placed.addAll(late);
            place(lvl, late);                           // no event: the open page is stale
            int ptsBefore = d.points;
            GuiOpenPacket refused = act(m, "dojo_buy", DojoCatalog.QUARTERS);
            keep.accept("v486buildwarn stale-buy-refused", refused == null ? List.of() : List.of(refused));
            String rt = text(refused);
            line(note, "stale page buy is refused with the plain message, nothing spent, nothing built",
                    warning(clean).isEmpty() && rt.contains("changed since this page opened") && d.points == ptsBefore
                            && DojoService.tier(d, DojoCatalog.QUARTERS) == 1 && !DojoPlacer.busy(d.masterUuid)
                            && still(lvl, late) == 2, snipAround(rt, "changed"));
            line(note, "... and the upgrade page reopens with the fresh warning",
                    refused != null && refused.buttonsJson().contains("do:dojo_buy:" + DojoCatalog.QUARTERS)
                            && warning(refused).contains("rebuilds the master quarters, and your builds there will be "
                            + "destroyed (about 2 blocks)."), warning(refused));
            act(m, "dojo_buy", DojoCatalog.QUARTERS);
            DojoPlacer.finishNow();
            line(note, "... buying from the reopened page goes ahead and the 2 blocks are gone",
                    DojoService.tier(d, DojoCatalog.QUARTERS) == 2 && still(lvl, late) == 0, still(lvl, late) + " left");
            clear(lvl, placed);
            placed.clear();

            // ---- a hall-tier crossing: capacity steps up to just under 34%, then the step that crosses
            int cap = 0;
            while (cap < DojoCatalog.MAX_CAPACITY_LEVEL) {
                d.upgrades.put(DojoCatalog.CAPACITY, cap);
                DojoState s = DojoState.of(d);
                if (s.next(DojoCatalog.CAPACITY).tier > s.tier) {
                    break;
                }
                cap++;
            }
            build(server, d);
            DojoState s = DojoState.of(d);
            boolean crosses = s.next(DojoCatalog.CAPACITY).tier > s.tier;
            List<BlockPos> any = airIn(lvl, d, DojoCatalog.MEDITATION, 2);
            placed.addAll(any);
            place(lvl, any);
            any.forEach(DojoBuildRisk::touched);
            GuiOpenPacket capPage = open(m, "dojo_up:" + DojoCatalog.CAPACITY);
            keep.accept("v486buildwarn hall-refit-warning", capPage == null ? List.of() : List.of(capPage));
            String cw = warning(capPage);
            line(note, "an upgrade that crosses a hall tier (capacity " + cap + " -> " + (cap + 1) + ") with builds in the "
                    + "plot: the whole-hall warning, with the new look", crosses && cw.contains("This upgrade refits the "
                    + "whole hall in the ") && cw.contains("your builds in the dojo will be destroyed (about 2 blocks)."), cw);
            String ct = text(capPage);
            int first = ct.indexOf("refits the whole hall");
            line(note, "... and the refit line is not repeated (one line says both)",
                    first >= 0 && ct.indexOf("refits the whole hall", first + 1) < 0, "");

            // ---- admin rebuild: the log count
            DojoBuildRisk.Risk rb = DojoBuildRisk.forRebuild(server, d);
            line(note, "admin rebuild: the at-risk count for its log line", rb.total() == 2, rb.logText());

            // ---- the 300 px budget on every page this opened
            List<String> over = com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest.overBudgetPages(SEEN);
            line(note, "FIT every upgrade, style and banner page these checks opened fits the 300 px height budget",
                    over.isEmpty(), SEEN.size() + " pages" + (over.isEmpty() ? "" : " " + over));
        } catch (Throwable t) {
            note.accept("V486 BUILDWARN ERROR: FAIL | " + t);
            for (StackTraceElement e : t.getStackTrace()) {
                if (e.getClassName().contains("dbzlegacy")) {
                    note.accept("V486 BUILDWARN   at " + e);
                    break;
                }
            }
        } finally {
            clear(lvl, placed);
            DojoPlacer.finishNow();
            DojoStore.get().dojos.remove(d.masterUuid);
            DojoStore.get().markDirty();
            DojoBuildRisk.forget(m.m_20148_());
            likeClient(player, m, false);
        }
    }

    static String snipAround(String t, String key) {
        int i = t.indexOf(key);
        return i < 0 ? (t.length() > 160 ? t.substring(0, 160) : t) : t.substring(Math.max(0, i - 40), Math.min(t.length(), i + 80));
    }
}
