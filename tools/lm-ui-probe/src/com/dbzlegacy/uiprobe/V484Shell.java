package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoBuilder;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoShell;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/**
 * LM 4.8.4 Parts D and L (test only). Server checks ({@link #run}): the barrier shell round a dojo plot after a build,
 * after a tier-change rebuild and after a room rebuild (3 layers, full height, the top, no gaps, landing points free),
 * the heal of a hall built before the shell, Visit / balcony / return, the fall catch, a disband clearing it; a fresh
 * war builds the colosseum (stone ring floor, pit, seats on all sides past the ring-out, gates, columns, both dojos'
 * banners, waiting-fighter seats). Final phase on the real client ({@link #FINAL}): colosseum screenshots from three
 * viewpoints, the waiting seats, a bout, one war ended by KO and one by ring-out.
 *
 * <p>Lines: {@code V484 SHELL <what>: PASS|FAIL | detail} and {@code V484 COLO <what>: ...}.
 */
public final class V484Shell {
    private V484Shell() {}

    static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    static ServerPlayer fake(ServerLevel lvl, String n) {
        net.minecraft.server.level.ServerPlayer guideSeen = net.minecraftforge.common.util.FakePlayerFactory.get(lvl, new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes(("uiprobe484:" + n).getBytes(StandardCharsets.UTF_8)), n));
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(guideSeen);
        return guideSeen;
    }

    static void maxAll(DojoStore.Dojo d) {
        d.upgrades.put(DojoCatalog.ARENA, DojoCatalog.MAX_ARENAS);
        for (String t : new String[] {DojoCatalog.TRAINING, DojoCatalog.MEDITATION, DojoCatalog.SPECTATOR,
                DojoCatalog.TROPHY, DojoCatalog.QUARTERS, DojoCatalog.GARDEN}) {
            d.upgrades.put(t, DojoCatalog.MAX_ROOM_TIER);
        }
        d.upgrades.put(DojoCatalog.CAPACITY, 5);
    }

    /** "barriers/other/air" of the shell, and PASS when it has no gap. */
    static String shellLine(ServerLevel lvl, DojoStore.Dojo d) {
        int[] s = DojoShell.inspect(lvl, d.plot);
        return pf(s[0] > 0 && s[2] == 0) + " | barriers " + s[0] + ", hall/garden blocks at the edge " + s[1] + ", gaps "
                + s[2];
    }

    /** 3 layers deep on each side and on the top, every height, and nothing past the 3rd layer. */
    static boolean layers(ServerLevel lvl, DojoStore.Dojo d) {
        DojoLayout l = DojoLayout.get();
        BlockPos c = DojoWorld.plotCorner(d.plot);
        int mx = l.sx / 2 + 7;
        int mz = l.sz / 2 + 7;
        boolean ok = true;
        for (int y = 0; y < l.sy; y++) {
            for (int k = 0; k < DojoShell.LAYERS; k++) {
                for (int[] p : new int[][] {{k, y, mz}, {l.sx - 1 - k, y, mz}, {mx, y, k}, {mx, y, l.sz - 1 - k}}) {
                    ok &= !lvl.m_8055_(c.m_7918_(p[0], p[1], p[2])).m_60795_();
                }
            }
        }
        for (int k = 0; k < DojoShell.LAYERS; k++) {
            ok &= lvl.m_8055_(c.m_7918_(mx, l.sy - 1 - k, mz)).m_60713_(Blocks.f_50375_);
        }
        int y = l.sy - DojoShell.LAYERS - 1;
        ok &= !lvl.m_8055_(c.m_7918_(DojoShell.LAYERS, y, mz)).m_60713_(Blocks.f_50375_)
                && !lvl.m_8055_(c.m_7918_(mx, y, mz)).m_60713_(Blocks.f_50375_);
        return ok;
    }

    /** The Visit spawn and the balcony: feet and head clear, no barrier, ground below. */
    static boolean landingsClear(ServerLevel lvl, DojoStore.Dojo d) {
        DojoLayout l = DojoLayout.get();
        BlockPos c = DojoWorld.plotCorner(d.plot);
        boolean ok = true;
        for (double[] pt : new double[][] {l.spawn, l.spectate}) {
            BlockPos f = c.m_7918_((int) Math.floor(pt[0]), (int) pt[1], (int) Math.floor(pt[2]));
            ok &= lvl.m_8055_(f).m_60795_() && lvl.m_8055_(f.m_7494_()).m_60795_()
                    && !lvl.m_8055_(f.m_7495_()).m_60713_(Blocks.f_50375_);
        }
        return ok;
    }

    /** The plot position of {@code p} is inside the plot and inside the shell's ring (not in it). */
    static boolean insidePlot(ServerPlayer p, DojoStore.Dojo d) {
        BlockPos c = DojoWorld.plotCorner(d.plot);
        BlockPos at = p.m_20183_();
        return DojoWorld.inDojoWorld(p) && DojoWorld.plotIndexAt(at) == d.plot && !DojoShell.inShell(DojoLayout.get(),
                at.m_123341_() - c.m_123341_(), at.m_123342_() - c.m_123342_(), at.m_123343_() - c.m_123343_());
    }

    public static void run(ServerPlayer player, Consumer<String> note) {
        var server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        if (lvl == null || DojoLayout.get() == null) {
            note.accept("V484 SHELL the dojo world and its layout are loaded: FAIL | missing");
            return;
        }
        var store = DojoStore.get();
        List<DojoStore.Dojo> made = new ArrayList<>();
        ServerPlayer m1 = fake(lvl, "ProbeShellMaster");
        ServerPlayer m2 = fake(lvl, "ProbeShellHeal");
        note.accept("V484 SHELL self-test: " + pf(DojoShell.selfTest().startsWith("OK")) + " | " + DojoShell.selfTest());
        try {
            DojoStore.Dojo d = found(store, m1, "Probe Shell Hall", "KI", made);
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            note.accept("V484 SHELL after the first build, the shell has no gap: " + shellLine(lvl, d));
            note.accept("V484 SHELL 3 layers on every side, full height, and the top: " + pf(layers(lvl, d)));
            note.accept("V484 SHELL landing points (Visit spawn, balcony) clear, build check OK: " + pf(landingsClear(lvl, d)
                    && "OK".equals(DojoWorld.LAST_CHECK.get(d.masterUuid))) + " | " + DojoWorld.LAST_CHECK.get(d.masterUuid));

            int tierBefore = DojoState.of(d).tier;
            maxAll(d);
            DojoWorld.ensureBuilt(server, d);
            boolean queued = DojoPlacer.busy(d.masterUuid);
            DojoPlacer.finishNow();
            int tierAfter = DojoState.of(d).tier;
            note.accept("V484 SHELL after a tier-change rebuild (tier " + tierBefore + " -> " + tierAfter + "): "
                    + (queued && tierAfter != tierBefore && DojoWorld.ready(d) && layers(lvl, d) ? shellLine(lvl, d)
                    : "FAIL | queued=" + queued + " ready=" + DojoWorld.ready(d)));
            note.accept("V484 SHELL landing points clear after the rebuild: " + pf(landingsClear(lvl, d)
                    && "OK".equals(DojoWorld.LAST_CHECK.get(d.masterUuid))) + " | " + DojoWorld.LAST_CHECK.get(d.masterUuid));

            d.upgrades.put(DojoCatalog.GARDEN, DojoCatalog.MAX_ROOM_TIER - 1);   // the garden strips meet the shell
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            note.accept("V484 SHELL after a garden-only rebuild: " + shellLine(lvl, d));

            // ---- Visit and the balcony land inside; return goes back; the fall catch still works
            double hx = player.m_20185_();
            String homeDim = player.m_9236_().m_46472_().m_135782_().toString();
            String v = DojoWorld.visit(player, d);
            boolean in = insidePlot(player, d);
            String back = DojoWorld.leave(player);
            note.accept("V484 SHELL Visit lands inside the shell, Leave goes back: " + pf(in
                    && homeDim.equals(player.m_9236_().m_46472_().m_135782_().toString())
                    && Math.abs(player.m_20185_() - hx) < 0.6) + " | " + v + " / " + back);
            String sp = DojoWorld.spectate(player, d);
            boolean gal = insidePlot(player, d) && DojoWorld.spectating(player.m_20148_());
            DojoWorld.leave(player);
            note.accept("V484 SHELL balcony spectating lands inside, Leave goes back: " + pf(gal
                    && !DojoWorld.inDojoWorld(player)) + " | " + sp);
            DojoWorld.rememberSpot(player, "probe");
            double[] mid = DojoWorld.world(d.plot, DojoLayout.get().sx / 2.0, 0, DojoLayout.get().sz / 2.0);
            DojoWorld.teleport(player, lvl, mid[0], DojoWorld.CATCH_Y - 5, mid[2], 0.0f);
            DojoWorld.pulse(server);
            boolean caught = player.m_20186_() > DojoWorld.CATCH_Y && insidePlot(player, d);
            DojoWorld.returnPlayer(player);
            note.accept("V484 SHELL the fall catch still puts a falling visitor back on the plot: " + pf(caught));

            // ---- a hall built before the shell: the next ensureBuilt fills it in once
            DojoStore.Dojo h = found(store, m2, "Probe Shell Heal", "MELEE", made);
            DojoWorld.ensureBuilt(server, h);
            DojoPlacer.finishNow();
            BlockPos hc = DojoWorld.plotCorner(h.plot);
            for (int y = 0; y < DojoLayout.get().sy; y++) {
                for (int k = 0; k < DojoShell.LAYERS; k++) {
                    for (int z = 20; z < 30; z++) {
                        BlockPos at = hc.m_7918_(k, y, z);
                        if (lvl.m_8055_(at).m_60713_(Blocks.f_50375_)) {
                            lvl.m_7731_(at, Blocks.f_50016_.m_49966_(), 2);
                        }
                    }
                }
            }
            int gaps = DojoShell.inspect(lvl, h.plot)[2];
            DojoWorld.ensureBuilt(server, h);
            boolean heal = DojoPlacer.busy("shell:" + h.masterUuid) && !DojoPlacer.busy(h.masterUuid);
            DojoPlacer.finishNow();
            note.accept("V484 SHELL an up-to-date hall missing its shell gets it once (Visit never waits): " + (heal
                    && gaps > 0 ? shellLine(lvl, h) : "FAIL | heal queued=" + heal + " gaps made=" + gaps));

            // ---- disband clears it with the plot
            int plot = h.plot;
            var res = DojoService.disband(server, h);
            DojoPlacer.finishNow();
            made.remove(h);
            int left = DojoShell.barriersIn(lvl, plot);
            note.accept("V484 SHELL disband clears the shell with the plot: " + pf(res.ok() && left == 0) + " | "
                    + left + " barriers left");

            colosseum(player, lvl, note, store, made);
        } catch (Throwable t) {
            note.accept("V484 SHELL ERROR: FAIL | " + t);
        } finally {
            DojoPlacer.finishNow();
            for (DojoStore.Dojo d : made) {
                DojoWar.staffCancelAll(server, d.masterUuid);
                store.dojos.remove(d.masterUuid);
            }
            store.markDirty();
        }
    }

    static void colosseum(ServerPlayer player, ServerLevel lvl, Consumer<String> note, DojoStore store,
            List<DojoStore.Dojo> made) {
        ServerPlayer a = fake(lvl, "ProbeColoA");
        ServerPlayer b = fake(lvl, "ProbeColoB");
        DojoStore.Dojo da = found(store, a, "Probe Colo A", "KI", made);
        DojoStore.Dojo db = found(store, b, "Probe Colo B", "MELEE", made);
        da.bannerBase = "blue";
        da.bannerPatterns = new ArrayList<>(List.of("bs:15", "cr:0"));
        String dec = DojoWar.declare(a, db.masterUuid, "BRACKET");
        var w = DojoWar.warsOf(da.masterUuid).get(0);
        String acc = DojoWar.accept(b, w.id);
        BlockPos o = DojoWorld.ringOrigin(store.nextRing - 1);
        boolean queued = !DojoBuilder.ringReady(o);
        DojoPlacer.finishNow();
        String insp = DojoBuilder.inspect(lvl, o);
        note.accept("V484 COLO a fresh war builds the colosseum (budgeted job, done before sign-up ends): " + pf(queued
                && DojoBuilder.ringReady(o) && insp.startsWith("OK")) + " | " + dec + " / " + acc + " | " + insp);
        boolean bannersA = true;
        for (BlockPos at : DojoBuilder.bannerSpots(o, 0)) {
            var s = DojoWorld.bannerAt(lvl, at);
            bannersA &= s != null && s.matches(DojoPlacer.design(da));
        }
        boolean bannersB = true;
        for (BlockPos at : DojoBuilder.bannerSpots(o, 1)) {
            var s = DojoWorld.bannerAt(lvl, at);
            bannersB &= s != null && "red".equals(s.base()) && s.patterns().isEmpty();
        }
        note.accept("V484 COLO war banners: the challenger's picked banner, the other dojo's style colour: "
                + pf(bannersA && bannersB) + " | " + DojoBuilder.bannerSpots(o, 0).size() + " + "
                + DojoBuilder.bannerSpots(o, 1).size());
        boolean seats = true;
        for (int dx : new int[] {-15, -4, 4, 15}) {
            int[] s = DojoBuilder.standSpot(dx);
            BlockPos f = o.m_7918_(s[0], s[1], s[2]);
            seats &= lvl.m_8055_(f).m_60795_() && lvl.m_8055_(f.m_7494_()).m_60795_() && !lvl.m_8055_(f.m_7495_()).m_60795_()
                    && Math.hypot(s[0], s[2]) > DojoCatalog.RING_OUT_BLOCKS;
        }
        note.accept("V484 COLO waiting fighters sit on the south seats, past the ring-out, behind the glass: " + pf(seats));
        note.accept("V484 COLO geometry: floor to " + DojoBuilder.PLATFORM_HALF + " (as before), pit floor "
                + DojoBuilder.PIT_DEPTH + " below (ring-out depth 10), first seat/column past " + DojoBuilder.PODIUM_IN
                + " > ring-out " + DojoCatalog.RING_OUT_BLOCKS + ": " + pf(DojoBuilder.PODIUM_IN > DojoCatalog.RING_OUT_BLOCKS
                && DojoBuilder.PIT_DEPTH > 10 && Math.hypot(DojoBuilder.PLATFORM_HALF, DojoBuilder.PLATFORM_HALF)
                < DojoBuilder.PODIUM_IN));
        DojoWar.staffCancelAll(player.m_20194_(), da.masterUuid);
    }

    static DojoStore.Dojo found(DojoStore store, ServerPlayer m, String name, String style, List<DojoStore.Dojo> made) {
        var d = new DojoStore.Dojo();
        d.masterUuid = m.m_20148_().toString();
        d.masterName = m.m_7755_().getString();
        d.name = name;
        d.open = true;
        d.style = style;
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        store.dojos.put(d.masterUuid, d);
        made.add(d);
        return d;
    }

    // ------------------------------------------------------------------ final phase on the real client

    /** -Duiprobe.only=v484shell with a client: colosseum shots, then a war ended by KO and one by ring-out. */
    static final String[][] FINAL = {
        {"wait", "40"}, {"shell", "warstart"}, {"wait", "40"},
        {"shell", "view1"}, {"wait", "240"}, {"say", "uirecord colo1-from-the-top-seats"}, {"wait", "20"},
        {"shell", "view2"}, {"wait", "240"}, {"say", "uirecord colo2-aerial"}, {"wait", "20"},
        {"shell", "view3"}, {"wait", "160"}, {"say", "uirecord colo3-gate-and-pit"}, {"wait", "20"},
        {"shell", "view4"}, {"wait", "160"}, {"say", "uirecord colo4-banners-podium"}, {"wait", "20"},
        {"shell", "home"}, {"shell", "waitstands"}, {"wait", "80"}, {"say", "uirecord colo5-waiting-seats"},
        {"shell", "waitbout"}, {"wait", "40"}, {"say", "uirecord colo6-bout"}, {"shell", "ko"}, {"wait", "60"},
        {"shell", "check:KO"}, {"wait", "40"},
        {"shell", "warstart"}, {"shell", "home"}, {"shell", "waitbout"}, {"wait", "20"}, {"shell", "ringout"},
        {"wait", "60"}, {"shell", "check:RING_OUT"}, {"shell", "cleanup"}, {"wait", "20"}, {"say", "uiquit"},
    };

    private static ServerPlayer mate;
    private static String warId = "";
    private static double hx, hy, hz;
    private static String homeDim;
    private static net.minecraft.world.level.GameType mode;

    @SuppressWarnings("unchecked")
    static Object run(String id) throws Exception {
        var f = DojoWar.class.getDeclaredField("RUNS");
        f.setAccessible(true);
        return ((java.util.Map<String, Object>) f.get(null)).get(id);
    }

    static Object field(Object o, String name) throws Exception {
        var f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    static void look(ServerPlayer p, ServerLevel lvl, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(dx, dz)));
        p.m_8999_(lvl, x, y, z, yaw, pitch);
    }

    /**
     * One final-phase step. Returns true when the step must run again (waiting for a war phase). {@code register}
     * puts a stand-in in the online player list (so the war finds it), {@code unregister} takes it out.
     */
    static boolean finalStep(ServerPlayer player, String s, Consumer<String> note, Consumer<ServerPlayer> register,
            Consumer<ServerPlayer> unregister) {
        var server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        var store = DojoStore.get();
        try {
            Object r = warId.isEmpty() ? null : run(warId);
            switch (s) {
                case "warstart" -> {
                    if (mate == null) {
                        hx = player.m_20185_();
                        hy = player.m_20186_();
                        hz = player.m_20189_();
                        homeDim = player.m_9236_().m_46472_().m_135782_().toString();
                        mode = player.f_8941_.m_9290_();
                        mate = fake(lvl, "ColoMate");
                        mate.m_6034_(0.5, DojoWorld.FLOOR_Y + 1, DojoWorld.RING_ROW_Z + 0.5);
                        register.accept(mate);
                        if (DojoService.dojoOf(player) == null) {
                            DojoService.found(player, "Probe Colosseum Dojo", "KI", "blue", List.of("bs:15", "cr:0"));
                        }
                        if (DojoService.dojoOf(mate) == null) {
                            DojoService.found(mate, "Colo Rivals", "MELEE", "", List.of());
                        }
                        server.m_6846_().m_11217_(12);
                    }
                    String d = DojoWar.declare(player, DojoService.dojoOf(mate).masterUuid, "BRACKET");
                    var w = DojoWar.warsOf(DojoService.dojoOf(player).masterUuid).get(0);
                    warId = w.id;
                    String a = DojoWar.accept(mate, w.id);
                    String j = DojoWar.join(player, w.id);
                    note.accept("V484 COLO war declared, accepted, signed up (real player vs stand-in): " + pf(
                            "RUNNING".equals(w.status) && DojoWar.signupOpen(w.id)) + " | " + d + " / " + a + " / " + j);
                }
                case "view1", "view2", "view3", "view4" -> {
                    double cx = (double) field(r, "cx");
                    double cz = (double) field(r, "cz");
                    int y = DojoWorld.FLOOR_Y;
                    player.m_143403_(net.minecraft.world.level.GameType.SPECTATOR);
                    switch (s) {
                        case "view1" -> look(player, lvl, cx, y + 15, cz - 79, cx, y, cz + 10);
                        case "view2" -> look(player, lvl, cx + 70, y + 60, cz + 70, cx, y, cz);
                        case "view3" -> look(player, lvl, cx + 34, y + 6, cz - 30, cx, y, cz - 64);
                        default -> look(player, lvl, cx + 20, y + 4, cz + 20, cx - 40, y + 2, cz - 45);
                    }
                    note.accept("V484 COLO viewpoint " + s + " at " + player.m_20183_().m_123344_());
                }
                case "home" -> {
                    player.m_143403_(mode);
                    for (ServerLevel l : server.m_129785_()) {
                        if (l.m_46472_().m_135782_().toString().equals(homeDim)) {
                            player.m_8999_(l, hx, hy, hz, 0.0f, 0.0f);
                        }
                    }
                    player.m_150110_().f_35934_ = false;
                }
                case "waitstands" -> {
                    if (r == null || "SIGNUP".equals(field(r, "phase"))) {
                        return true;
                    }
                    double cx = (double) field(r, "cx");
                    double cz = (double) field(r, "cz");
                    boolean seated = DojoWorld.inDojoWorld(player) && player.m_20186_() >= DojoBuilder.STAND_Y - 0.5
                            && Math.hypot(player.m_20185_() - cx, player.m_20189_() - cz) > DojoCatalog.RING_OUT_BLOCKS;
                    note.accept("V484 COLO sign-up over: the real player waits on the south seats past the ring-out: "
                            + pf(seated) + " | at " + player.m_20183_().m_123344_());
                }
                case "waitbout" -> {
                    String ph = r == null ? "" : (String) field(r, "phase");
                    if (r != null && ("PREVIEW".equals(ph) || "BOUT".equals(ph))) {
                        double cx = (double) field(r, "cx");
                        double cz = (double) field(r, "cz");
                        mate.m_6034_(cx + 8, DojoWorld.FLOOR_Y + 1, cz);     // a fake player ignores a teleport
                    }
                    if (!"BOUT".equals(ph)) {
                        return true;
                    }
                    double cx = (double) field(r, "cx");
                    double cz = (double) field(r, "cz");
                    note.accept("V484 COLO bout on in the colosseum: both fighters on the stone ring floor: " + pf(
                            DojoWorld.inDojoWorld(player) && Math.abs(player.m_20185_() - (cx - 8)) < 1.5
                                    && Math.abs(player.m_20189_() - cz) < 1.5) + " | " + player.m_20183_().m_123344_());
                }
                case "ko" -> {
                    player.m_21153_(player.m_21233_());
                    player.f_19802_ = 0;
                    boolean hurt = player.m_6469_(player.m_269291_().m_269075_(mate), 1.0e6f);
                    note.accept("V484 COLO lethal blow from the stand-in landed=" + hurt + " hp=" + player.m_21223_());
                }
                case "ringout" -> {
                    mate.m_6034_(mate.m_20185_() + 90, DojoWorld.FLOOR_Y + 1, mate.m_20189_());
                }
                case "check:KO", "check:RING_OUT" -> {
                    String how = s.substring(6);
                    var w = DojoWar.byId(warId);
                    boolean ok = w != null && "DONE".equals(w.status) && w.fights.size() == 1
                            && how.equals(w.fights.get(0).how) && player.m_6084_() && !DojoWar.fighting(player.m_20148_());
                    note.accept("V484 COLO a bout in the colosseum ends by " + how + " as before, the war is recorded, "
                            + "everyone home: " + pf(ok) + " | " + (w == null ? "no war" : w.status + " " + w.fromScore
                            + "-" + w.toScore + " " + (w.fights.isEmpty() ? "" : w.fights.get(0).how)));
                    player.m_21153_(player.m_21233_());
                }
                case "cleanup" -> {
                    player.m_143403_(mode);
                    player.m_150110_().f_35934_ = true;
                    server.m_6846_().m_11217_(4);
                    if (mate != null) {
                        unregister.accept(mate);
                    }
                }
                default -> { }
            }
        } catch (Throwable t) {
            note.accept("V484 COLO final " + s + " ERROR: FAIL | " + t);
        }
        return false;
    }
}
