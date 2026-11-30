package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoBuilder;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoRoomEffects;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.progression.Momentum;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.dragonminez.common.init.MainEffects;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.5 part "fights" probe (test only): A3 the bounded war-ring wait, A4 room boosts for every member on the plot
 * underfoot, B up to ten Friendly Fist heals in a board bout, C Friendly Fist in informal fights, E1 the BOOST pill
 * room lines, E4 the FIGHT pill saves line. {@link #run} does the instant checks and queues the ones that need ticks;
 * {@link #tick} (UiProbe calls it every server tick) runs them. With a real client the {@link #FINAL} script takes the
 * HUD screenshots (the BOOST pill in a boosted room, the FIGHT pill in a guarded board bout).
 *
 * <p>Lines: {@code V485 <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V485Fights {
    private V485Fights() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer mate;
    private static ServerPlayer pupil;
    private static ServerPlayer visitor;
    private static DojoStore.Dojo mine;
    private static DojoStore.Dojo theirs;
    private static Map<String, Integer> savedUpgrades;
    private static GameType savedMode;
    private static boolean savedHud;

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
                line("STEP error " + t, false);
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v485 fights step", t);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private static void line(String what, boolean ok) {
        note.accept("V485 " + what + ": " + (ok ? "PASS" : "FAIL"));
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V485 " + what + ": " + (ok ? "PASS" : "FAIL") + " | " + detail);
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

    private static ServerPlayer fake(ServerLevel level, String name, boolean on) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe485:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        if (on) {
            online(level.m_7654_(), p, true);
        }
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(p);
        return p;
    }

    private static Integer amp(ServerPlayer p, MobEffect e) {
        MobEffectInstance i = p.m_21124_(e);
        return i == null ? null : i.m_19564_();
    }

    private static String fx(ServerPlayer p) {
        return "mastery=" + amp(p, MainEffects.MASTERY_GAIN.get()) + " tp=" + amp(p, MainEffects.TP_GAIN.get());
    }

    private static void clearFx(ServerPlayer p) {
        p.m_21195_(MainEffects.MASTERY_GAIN.get());
        p.m_21195_(MainEffects.TP_GAIN.get());
    }

    private static int[] medBox() {
        return DojoLayout.get().boxes.get(DojoCatalog.MEDITATION).get(0);
    }

    /** Plot-relative spot in {@code d}: the probe player teleports, a stand-in is put there directly. */
    private static void at(ServerPlayer p, DojoStore.Dojo d, double x, double y, double z) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        double[] w = DojoWorld.world(d.plot, x, y, z);
        if (p == player) {
            DojoWorld.teleport(p, level, w[0], w[1], w[2], 0f);
        } else {
            p.m_6034_(w[0], w[1], w[2]);
        }
    }

    private static void inRoom(ServerPlayer p, DojoStore.Dojo d) {
        int[] b = medBox();
        at(p, d, (b[0] + b[3]) / 2.0 + 0.5, DojoLayout.get().floorY, (b[2] + b[5]) / 2.0 + 0.5);
    }

    private static void outOfRoom(ServerPlayer p, DojoStore.Dojo d) {
        int[] b = medBox();
        at(p, d, (b[0] + b[3]) / 2.0 + 0.5, DojoLayout.get().floorY, b[5] + 1.5);
    }

    private static void fly(boolean on) {
        player.m_150110_().f_35936_ = on;
        player.m_150110_().f_35935_ = on;
        player.m_150110_().f_35934_ = on;
        player.m_6885_();
    }

    private static void ff(ServerPlayer p, boolean on) {
        var data = DmzProgression.stats(p);
        if (data != null) {
            data.getStatus().setFriendlyFistEnabled(on);
        }
    }

    /** The lines last sent to the player for HUD {@code element} (colour codes stripped), or null when not showing. */
    @SuppressWarnings("unchecked")
    static String hud(ServerPlayer p, String element) {
        try {
            java.lang.reflect.Field f = LmHud.class.getDeclaredField("LAST");
            f.setAccessible(true);
            Map<UUID, Map<String, String>> last = (Map<UUID, Map<String, String>>) f.get(null);
            Map<String, String> m = last.get(p.m_20148_());
            String sig = m == null ? null : m.get(element);
            if (sig == null) {
                return null;
            }
            String[] parts = sig.split("\u0001", -1);
            return (parts.length > 2 ? parts[2] : sig).replace('\u0002', '/').replaceAll("§.", "");
        } catch (Throwable t) {
            return "error " + t;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Long> heldNotices() throws Exception {
        java.lang.reflect.Field f = SparringSystem.class.getDeclaredField("HELD_NOTICE");
        f.setAccessible(true);
        return (Map<String, Long>) f.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, String> rivalActive() throws Exception {
        java.lang.reflect.Field f = com.dbzlegacy.adaptivedifficulty.rival.RivalChallengeManager.class
                .getDeclaredField("activeByPlayer");
        f.setAccessible(true);
        return (Map<UUID, String>) f.get(com.dbzlegacy.adaptivedifficulty.rival.RivalChallengeManager.get());
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, String> warFighters() throws Exception {
        java.lang.reflect.Field f = DojoWar.class.getDeclaredField("FIGHTER");
        f.setAccessible(true);
        return (Map<UUID, String>) f.get(null);
    }

    /** Player posts, the mate accepts: a bout in the player's own dojo. */
    private static BoardSpar.Bout bout() {
        DojoWorld.ensureBuilt(player.m_20194_(), mine);
        DojoPlacer.finishNow();
        BoardSpar.setDraft(player.m_20148_(), false, 0);
        String post = BoardSpar.apply(player, "board_post", "");
        String acc = BoardSpar.apply(mate, "board_accept", player.m_20148_().toString());
        BoardSpar.Bout b = BoardSpar.boutOf(player.m_20148_());
        if (b != null) {
            mate.m_6034_(b.cx + 6, DojoWorld.FLOOR_Y + 1, b.cz);
        }
        note.accept("V485 bout: post=" + post + " accept=" + acc);
        return b;
    }

    /** A lethal hit on the player from the mate (the real damage path: LivingDamageEvent, LivingDeathEvent). */
    private static boolean hit() {
        player.m_150110_().f_35934_ = false;
        player.m_21153_(player.m_21233_());
        player.f_19802_ = 0;
        // Lethal but not absurd (a 1e6 hit's knockback threw the real client out of the ring), then no knockback.
        boolean took = player.m_6469_(mate.m_269291_().m_269333_(mate), player.m_21233_() + 10.0f);
        player.m_20334_(0.0, 0.0, 0.0);
        player.f_19864_ = true;
        lastHp = player.m_21223_();
        return took;
    }

    private static int used(BoardSpar.Bout b) {
        return b.freeHeal.getOrDefault(player.m_20148_(), 0);
    }

    private static boolean ended(BoardSpar.Bout b) {
        return BoardSpar.boutOf(player.m_20148_()) != b;
    }

    // ------------------------------------------------------------------ the checks

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        List<String> st = new ArrayList<>(BoardSpar.selfTest());
        st.addAll(DojoWar.selfTest());
        line("SELFTEST BoardSpar (ten saves, informal guard, room pill) and DojoWar (ring wait) self-tests", st.isEmpty(),
                st.isEmpty() ? "clean" : st.toString());
        try {
            ringWait();
        } catch (Throwable t) {
            line("RING WAIT error " + t, false);
        }
        // The rest waits for the first tick this probe gets (in the full crawl, after V484Rules has finished and put
        // the dojo back), so the two never change the same dojo at once.
        later(1, () -> {
            try {
                setup();
            } catch (Throwable t) {
                line("SETUP " + t, false);
                return;
            }
            if (mine == null) {
                return;
            }
            try {
                rooms();
            } catch (Throwable t) {
                line("ROOMS error " + t, false);
            }
        });
    }

    // ---- A3: the bounded ring wait

    private static void ringWait() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        if (lvl == null) {
            line("RING WAIT the dojo world is loaded", false);
            return;
        }
        DojoStore store = DojoStore.get();
        List<DojoStore.Dojo> made = new ArrayList<>();
        ServerPlayer a = fake(lvl, "V485RingA", false);
        ServerPlayer b = fake(lvl, "V485RingB", false);
        try {
            DojoStore.Dojo da = V484Shell.found(store, a, "Probe Ring A", "KI", made);
            DojoStore.Dojo db = V484Shell.found(store, b, "Probe Ring B", "MELEE", made);
            String dec = DojoWar.declare(a, db.masterUuid, "BRACKET");
            var w = DojoWar.warsOf(da.masterUuid).get(0);
            String acc = DojoWar.accept(b, w.id);
            Object run = V484Shell.run(w.id);
            int ring = (Integer) V484Shell.field(run, "ring");
            BlockPos o = DojoWorld.ringOrigin(ring);
            boolean queued = !DojoBuilder.ringReady(o);
            java.lang.reflect.Field su = run.getClass().getDeclaredField("signupUntil");
            su.setAccessible(true);
            java.lang.reflect.Method step = DojoWar.class.getDeclaredMethod("step", MinecraftServer.class,
                    run.getClass(), long.class);
            step.setAccessible(true);
            long t = System.currentTimeMillis();
            su.setLong(run, t - 10_000L);
            step.invoke(null, server, run, t);
            boolean waits = "RUNNING".equals(w.status) && V484Shell.run(w.id) == run;
            line("RING WAIT 10 s after sign-up closed with the ring still building: the war waits", queued && waits,
                    dec + " / " + acc + " | status=" + w.status + " ring " + DojoBuilder.ringState(o));
            su.setLong(run, t - DojoWar.RING_WAIT_MS - 1_000L);
            String state = DojoBuilder.ringState(o);
            step.invoke(null, server, run, t);
            boolean cancelled = "CANCELLED".equals(w.status) && V484Shell.run(w.id) == null && w.endedAt == t
                    && !DojoWar.signupOpen(w.id);
            line("RING WAIT 31 s after sign-up closed, ring still not ready: the war is called off (never stuck in"
                    + " sign-up)", cancelled, "status=" + w.status + " ring job " + state);
            String msg = DojoWar.ringStalledText("Probe Ring B");
            line("RING WAIT both masters read the reason in plain words", msg.contains("called off") && msg.contains(
                    "30 seconds") && msg.contains("Dojo > Wars") && !msg.contains("_") && !msg.contains("!"), msg);
            line("RING WAIT the WARN log line names both dojos and the ring job state (read back from the server log"
                    + " after the run)", state.contains("war-ring:") && (state.contains("queued") || state.contains(
                    "running")), "look for 'dojo war " + w.id + " cancelled: ring' with " + da.masterUuid + " and "
                    + db.masterUuid);
            String again = DojoWar.declare(a, db.masterUuid, "BRACKET");
            line("RING WAIT the masters can declare again after the call-off", !again.contains("already open"), again);
            DojoPlacer.finishNow();
        } finally {
            for (DojoStore.Dojo d : made) {
                DojoWar.staffCancelAll(server, d.masterUuid);
                store.dojos.remove(d.masterUuid);
            }
            store.markDirty();
        }
    }

    // ---- setup: the player's dojo (meditation 1, training hall maxed), the mate's dojo, a disciple, a visitor

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            line("SETUP the dojo world is loaded", false);
            return;
        }
        savedMode = player.f_8941_.m_9290_();
        player.m_143403_(GameType.SURVIVAL);
        savedHud = LmHud.enabled(player);
        LmHud.set(player, true);
        mate = fake(level, "V485Mate", true);
        pupil = fake(level, "V485Pupil", true);
        visitor = fake(level, "V485Visitor", true);
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
        }
        if (DojoService.dojoOf(mate) == null) {
            DojoService.found(mate, "V485 Mate Dojo", "KI", "", List.of());
        }
        mine = DojoService.dojoOf(player);
        theirs = DojoService.dojoOf(mate);
        if (mine == null || theirs == null || mine == theirs) {
            line("SETUP two dojos", false, "mine=" + mine + " theirs=" + theirs);
            mine = null;
            return;
        }
        savedUpgrades = new HashMap<>(mine.upgrades);
        mine.upgrades.put(DojoCatalog.TRAINING, DojoCatalog.MAX_ROOM_TIER);
        mine.upgrades.put(DojoCatalog.MEDITATION, 1);
        theirs.upgrades.put(DojoCatalog.MEDITATION, 1);
        theirs.upgrades.put(DojoCatalog.TRAINING, DojoCatalog.MAX_ROOM_TIER);
        mine.builtSignature = "";
        theirs.builtSignature = "";
        DojoWorld.ensureBuilt(server, mine);
        DojoWorld.ensureBuilt(server, theirs);
        DojoPlacer.finishNow();
        SparStore s = SparStore.get();
        s.bond(pupil.m_20148_()).mentorUuid = player.m_20148_().toString();
        s.bond(pupil.m_20148_()).mentorName = player.m_7755_().getString();
        s.bond(player.m_20148_()).addApprentice(pupil.m_20148_().toString(), "V485Pupil");
        fly(true);
        note.accept("V485 SETUP mine=" + mine.name + " plot " + mine.plot + " theirs=" + theirs.name + " plot "
                + theirs.plot + " hud=" + LmHud.active(player));
    }

    // ---- 4.8.5 fix (E1): the room line only where the room effect really landed (a bought boost can block it)

    /** A bought boost as the global boosts put it on: a long effect at {@code amp} that the room did not add. */
    private static MobEffectInstance bought(ServerPlayer p, MobEffect e, int amp) {
        MobEffectInstance i = new MobEffectInstance(e, 20 * 600, amp, false, true, true);
        p.m_21195_(e);
        p.m_7292_(i);
        return i;
    }

    private static boolean has(java.util.List<String> lines, String l) {
        return lines.contains(l);
    }

    /** 4.8.6 (Part C): the meditation line for the setup's room (tier 1: x1.25) and the hall's (tier 3: 3x). */
    private static String medLine() {
        return DojoRoomEffects.meditationLine(DojoRoomEffects.meditationAmp(1));
    }

    private static String trainLine() {
        return DojoRoomEffects.trainingLine(DojoRoomEffects.trainingAmp(DojoCatalog.MAX_ROOM_TIER));
    }

    /** 4.8.6: any meditation room line / any training hall line, whatever its multiplier. */
    private static boolean anyMed(java.util.List<String> lines) {
        return lines.stream().anyMatch(s -> s.startsWith("Meditation "));
    }

    private static boolean anyTrain(java.util.List<String> lines) {
        return lines.stream().anyMatch(s -> s.startsWith("Training hall "));
    }

    /**
     * The disciple stands in the master's meditation room on the maxed plot (both room rules hold). 4.8.6 (Part C):
     * the setup's meditation room is tier 1 (x1.25, amp 0) and the hall tier 3 (3x, amp 7); the tier-1 / tier-2 cases
     * set the tiers for a moment and put them back.
     */
    private static void boostVsBought(MobEffect mg, MobEffect tg) {
        // No bought boost: both lines, and they stay on the next pulse (the room's own instance keeps them).
        clearFx(pupil);
        DojoRoomEffects.apply(pupil);
        DojoRoomEffects.apply(pupil);
        java.util.List<String> none = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX no bought boost: \"Meditation \u00d71.25 mastery\" (tier 1) and \"Training hall 3x TP\" (tier 3)"
                + " show, and stay on the next pulse",
                has(none, medLine()) && has(none, trainLine()) && "Meditation \u00d71.25 mastery".equals(medLine())
                        && "Training hall 3x TP".equals(trainLine())
                        && Integer.valueOf(0).equals(amp(pupil, mg)) && Integer.valueOf(7).equals(amp(pupil, tg)),
                none + " " + fx(pupil));
        // Mastery: a bought 2x (amp 3, stronger) and a bought 1.5x (amp 1, stronger than tier 1) both block the line.
        clearFx(pupil);
        MobEffectInstance m2 = bought(pupil, mg, 3);
        DojoRoomEffects.apply(pupil);
        java.util.List<String> l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX bought 2x mastery in the meditation room: no meditation line, the bought effect stays",
                !anyMed(l) && pupil.m_21124_(mg) == m2, l + " " + fx(pupil));
        // The pill is the global (bought) lines then the room lines (Momentum.boostLines). With bought 2x mastery and
        // bought 3x TP on (both at least the rooms'), in the meditation room of a maxed plot, it is exactly the bought
        // lines: no room line.
        clearFx(pupil);
        bought(pupil, mg, 3);
        bought(pupil, tg, 7);
        DojoRoomEffects.apply(pupil);
        java.util.List<String> boughtLines = java.util.List.of("TP boost 3x 9:59", "Mastery boost 2x 9:59");
        java.util.List<String> pill = com.dbzlegacy.adaptivedifficulty.progression.Momentum.boostLines(boughtLines,
                DojoRoomEffects.hudLines(pupil));
        line("BOOSTFIX the pill with bought 2x mastery and 3x TP in the meditation room shows only the bought lines",
                pill.equals(boughtLines), pill + " " + fx(pupil));
        clearFx(pupil);
        MobEffectInstance m15 = bought(pupil, mg, 1);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX bought 1.5x mastery (stronger than the tier-1 room's 1.25x): no meditation line, the bought"
                + " effect stays", !anyMed(l) && pupil.m_21124_(mg) == m15, l + " " + fx(pupil));
        clearFx(pupil);
        MobEffectInstance m125 = bought(pupil, mg, 0);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX bought 1.25x mastery (equal to the tier-1 room's): no meditation line, the bought effect stays",
                !anyMed(l) && pupil.m_21124_(mg) == m125, l + " " + fx(pupil));
        // TP on the maxed plot (3x, amp 7): a bought 3x (equal) and a stronger one (amp 9) block the training hall line;
        // a weaker bought 2x (amp 3) or 1.5x (amp 1) is replaced by the room's 3x and the line shows.
        clearFx(pupil);
        MobEffectInstance t2 = bought(pupil, tg, 7);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX bought 3x TP (equal to the tier-3 hall's): no training hall line, the bought effect stays",
                !anyTrain(l) && pupil.m_21124_(tg) == t2, l + " " + fx(pupil));
        clearFx(pupil);
        MobEffectInstance t3 = bought(pupil, tg, 9);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX a stronger TP boost (amp 9): no training hall line, the boost stays",
                !anyTrain(l) && pupil.m_21124_(tg) == t3, l + " " + fx(pupil));
        clearFx(pupil);
        bought(pupil, tg, 3);
        DojoRoomEffects.apply(pupil);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX a weaker bought 2x TP: the tier-3 hall's 3x lands and \"Training hall 3x TP\" shows (and stays)",
                has(l, "Training hall 3x TP") && Integer.valueOf(7).equals(amp(pupil, tg)), l + " " + fx(pupil));
        clearFx(pupil);
        bought(pupil, tg, 1);
        DojoRoomEffects.apply(pupil);
        l = DojoRoomEffects.hudLines(pupil);
        line("BOOSTFIX a weaker bought 1.5x TP: the hall's 3x lands and its line shows",
                has(l, trainLine()) && Integer.valueOf(7).equals(amp(pupil, tg)), l + " " + fx(pupil));
        // 4.8.6: tier 1 and tier 2 (the tiers set for a moment, the room box is the same at every tier).
        Integer savedTrain = mine.upgrades.get(DojoCatalog.TRAINING);
        Integer savedMed = mine.upgrades.get(DojoCatalog.MEDITATION);
        try {
            mine.upgrades.put(DojoCatalog.TRAINING, 1);
            clearFx(pupil);
            MobEffectInstance t15 = bought(pupil, tg, 1);
            DojoRoomEffects.apply(pupil);
            l = DojoRoomEffects.hudLines(pupil);
            line("BOOSTFIX training tier 1 (1.5x) against an equal bought 1.5x TP: no training hall line, the bought"
                    + " effect stays", !anyTrain(l) && pupil.m_21124_(tg) == t15, l + " " + fx(pupil));
            clearFx(pupil);
            DojoRoomEffects.apply(pupil);
            l = DojoRoomEffects.hudLines(pupil);
            line("BOOSTFIX training tier 1 with no bought boost: TP_GAIN amp 1 and \"Training hall 1.5x TP\"",
                    has(l, "Training hall 1.5x TP") && Integer.valueOf(1).equals(amp(pupil, tg)), l + " " + fx(pupil));
            mine.upgrades.put(DojoCatalog.TRAINING, 2);
            mine.upgrades.put(DojoCatalog.MEDITATION, 2);
            clearFx(pupil);
            DojoRoomEffects.apply(pupil);
            l = DojoRoomEffects.hudLines(pupil);
            line("BOOSTFIX tier 2: MASTERY_GAIN amp 1 \"Meditation \u00d71.5 mastery\" and TP_GAIN amp 3 \"Training"
                    + " hall 2x TP\"", has(l, "Meditation \u00d71.5 mastery") && has(l, "Training hall 2x TP")
                    && Integer.valueOf(1).equals(amp(pupil, mg)) && Integer.valueOf(3).equals(amp(pupil, tg)),
                    l + " " + fx(pupil));
            clearFx(pupil);
            MobEffectInstance m15b = bought(pupil, mg, 1);
            DojoRoomEffects.apply(pupil);
            l = DojoRoomEffects.hudLines(pupil);
            line("BOOSTFIX meditation tier 2 (1.5x) against an equal bought 1.5x mastery: no meditation line",
                    !anyMed(l) && pupil.m_21124_(mg) == m15b, l + " " + fx(pupil));
        } finally {
            mine.upgrades.put(DojoCatalog.TRAINING, savedTrain == null ? DojoCatalog.MAX_ROOM_TIER : savedTrain);
            mine.upgrades.put(DojoCatalog.MEDITATION, savedMed == null ? 1 : savedMed);
        }
        // The pill never disagrees with the effect: whenever a room line shows, the effect at the room's level is on.
        clearFx(pupil);
        DojoRoomEffects.apply(pupil);
    }

    // ---- A4 + E1: room boosts for members on the plot underfoot; the BOOST pill lines

    private static void rooms() {
        MobEffect mg = MainEffects.MASTERY_GAIN.get();
        MobEffect tg = MainEffects.TP_GAIN.get();
        MinecraftServer server = player.m_20194_();
        // A disciple on the master's plot, in the meditation room: both effects.
        clearFx(pupil);
        inRoom(pupil, mine);
        DojoRoomEffects.apply(pupil);
        var a = DojoRoomEffects.active(pupil);
        line("ROOMS a disciple in the master's tier-1 meditation room gets mastery x1.25 (MASTERY_GAIN amp 0)",
                Integer.valueOf(DojoRoomEffects.meditationAmp(1)).equals(amp(pupil, mg)) && a.meditation(), fx(pupil));
        line("ROOMS a disciple on the master's plot with the hall maxed gets 3x TP (TP_GAIN amp 7)",
                Integer.valueOf(DojoRoomEffects.trainingAmp(DojoCatalog.MAX_ROOM_TIER)).equals(amp(pupil, tg))
                        && a.training(), fx(pupil));
        boostVsBought(mg, tg);
        // A member who runs a dojo of their own too (the case the 4.8.4 lookup missed): the plot decides.
        SparStore s = SparStore.get();
        s.bond(mate.m_20148_()).mentorUuid = player.m_20148_().toString();
        s.bond(mate.m_20148_()).mentorName = player.m_7755_().getString();
        clearFx(mate);
        inRoom(mate, mine);
        DojoRoomEffects.apply(mate);
        line("ROOMS a disciple who is also master of another dojo gets both on this master's plot (resolved by plot)",
                Integer.valueOf(0).equals(amp(mate, mg)) && Integer.valueOf(7).equals(amp(mate, tg))
                        && DojoService.dojoOf(mate) == theirs, fx(mate));
        s.bond(mate.m_20148_()).mentorUuid = "";
        s.bond(mate.m_20148_()).mentorName = "";
        clearFx(mate);
        // Non-members get nothing: a visitor with no dojo, and a master on someone else's plot.
        clearFx(visitor);
        inRoom(visitor, mine);
        DojoRoomEffects.apply(visitor);
        line("ROOMS a visitor in the meditation room gets nothing", amp(visitor, mg) == null && amp(visitor, tg) == null
                && !DojoRoomEffects.active(visitor).any(), fx(visitor));
        // A master of another dojo in this dojo's room (the mate, its bond cleared above) gets nothing either.
        inRoom(mate, mine);
        DojoRoomEffects.apply(mate);
        line("ROOMS a master of another dojo standing in this dojo's maxed plot and room gets nothing",
                amp(mate, mg) == null && amp(mate, tg) == null && !DojoRoomEffects.active(mate).any(), fx(mate));
        // The probe player is a real client: a long teleport inside one world desyncs it (the server keeps putting it
        // back), so it only changes dimension (overworld <-> dojo world) and takes short steps on its own plot.
        clearFx(player);
        ServerLevel home = server.m_129783_();
        if (player.m_9236_() != home) {
            DojoWorld.teleport(player, home, home.m_220360_().m_123341_() + 0.5, home.m_220360_().m_123342_() + 1,
                    home.m_220360_().m_123343_() + 0.5, 0f);
        }
        later(60, () -> {
            DojoRoomEffects.apply(player);
            Momentum.boostHudPulse(server, 10);
            String off = hud(player, LmHud.BOOST);
            line("BOOST off any dojo plot: no room lines (the pill hides when nothing else is boosted)", off == null
                    || (!off.contains("Meditation ") && !off.contains("Training hall ")),
                    String.valueOf(off) + " " + fx(player));
            inRoom(player, mine);
        });
        // Never in an active bout: a disciple who is a war fighter gets no 2x, and the pulse takes its own back.
        try {
            warFighters().put(pupil.m_20148_(), "probe485");
            DojoRoomEffects.apply(pupil);
            var f = DojoRoomEffects.active(pupil);
            line("ROOMS a disciple who is fighting gets no 3x TP (the room takes back its own effect)", !f.training()
                    && f.meditation() && amp(pupil, tg) == null, fx(pupil));
        } catch (Throwable t) {
            line("ROOMS fighting disciple " + t, false);
        } finally {
            try {
                warFighters().remove(pupil.m_20148_());
            } catch (Throwable ignored) {
            }
        }
        clearFx(pupil);
        // E1: the BOOST pill on the probe player (master) in the room, on the plot outside it, and off the plot.
        line("BOOST the probe player takes the native HUD", LmHud.active(player), "");
        later(40, () -> {
            DojoRoomEffects.apply(player);
            Momentum.boostHudPulse(server, 10);
            String in = hud(player, LmHud.BOOST);
            line("BOOST in the tier-1 meditation room on a maxed plot: \"Meditation ×1.25 mastery\" and \"Training"
                    + " hall 3x TP\"", in != null && in.contains(medLine()) && in.contains(trainLine()),
                    String.valueOf(in));
            outOfRoom(player, mine);
        });
        later(40, () -> {
            Momentum.boostHudPulse(server, 10);
            String plot = hud(player, LmHud.BOOST);
            line("BOOST one step out of the room (still on the plot): the meditation line goes, the hall line stays",
                    plot != null && !plot.contains("Meditation ") && plot.contains(trainLine()),
                    String.valueOf(plot));
            clearFx(player);
            inRoom(player, mine);
            // Build the hall again now that the player stands on the plot (its chunks are loaded): on a fresh rig
            // world the first in-tick build can leave the ring floor unplaced (seen: air under the ring spot).
            mine.builtSignature = "";
            DojoWorld.ensureBuilt(server, mine);
            DojoPlacer.finishNow();
        });
        // Stay on the own plot (in the room, on its floor) for a while before the bout's own teleport into the ring:
        // the hall was just rebuilt and the real client needs its chunks before it stands on the ring floor.
        later(200, V485Fights::saves);
    }

    // ---- B + E4: ten saves, then the KO; FF off for both: the first knockdown is the KO

    private static void saves() {
        // The disciple and the visitor are done; only the mate stays online for the bouts.
        try {
            online(player.m_20194_(), pupil, false);
            online(player.m_20194_(), visitor, false);
        } catch (Throwable ignored) {
        }
        ff(player, true);
        ff(mate, false);
        BoardSpar.Bout b = bout();
        if (b != null) {
            boolean air = player.m_284548_().m_8055_(new BlockPos((int) Math.floor(b.cx), DojoWorld.FLOOR_Y,
                    (int) Math.floor(b.cz))).m_60795_();
            note.accept("V485 SETUP the ring floor is built under the bout (rig world): " + (air ? "no, air" : "yes"));
        }
        if (b == null) {
            line("SAVES bout started", false);
            informal();
            return;
        }
        String mineLine = BoardSpar.savesLine(player);
        String mateLine = BoardSpar.savesLine(mate);
        line("SAVES a fresh guarded bout: each fighter reads \"Friendly Fist saves left: 10\"",
                "Friendly Fist saves left: 10".equals(mineLine) && "Friendly Fist saves left: 10".equals(mateLine)
                        && b.freeHeal.isEmpty(), mineLine + " / " + mateLine);
        // In a bout on the own maxed plot the BOOST pill carries no training hall line.
        Momentum.boostHudPulse(player.m_20194_(), 10);
        String boost = hud(player, LmHud.BOOST);
        line("BOOST no \"Training hall 3x TP\" in an active bout on the own plot", boost == null || !boost.contains(
                "Training hall "), String.valueOf(boost));
        later(30, () -> {
            String fight = hud(player, LmHud.FIGHT);
            line("FIGHT pill in a guarded board bout shows \"Friendly Fist saves left: 10\"", fight != null
                    && fight.contains("Friendly Fist saves left: 10"), String.valueOf(fight));
        });
        for (int i = 1; i <= BoardSpar.FF_SAVES; i++) {
            final int n = i;
            later(6, () -> {
                if (ended(b)) {
                    note.accept("V485 SAVES knockdown " + n + " skipped: the bout already ended (" + where(b) + ")");
                    return;
                }
                boolean took = hit();
                note.accept("V485 SAVES knockdown " + n + " took=" + took);
            });
            later(4, () -> {
                boolean ok = !ended(b) && player.m_6084_() && player.m_21223_() >= player.m_21233_() - 0.01f
                        && used(b) == n;
                if (n == 1 || n == BoardSpar.FF_SAVES || !ok) {
                    line("SAVES knockdown " + n + " heals to full, the bout goes on (" + (BoardSpar.FF_SAVES - n)
                            + " left)", ok, "used=" + used(b) + " hp=" + player.m_21223_() + " ended=" + ended(b)
                            + " " + where(b));
                }
            });
            if (i == 1) {
                later(30, () -> {
                    String fight = hud(player, LmHud.FIGHT);
                    line("FIGHT pill after one save: \"Friendly Fist saves left: 9\" (the mate still has 10)",
                            fight != null && fight.contains("Friendly Fist saves left: 9") && "Friendly Fist saves left: 10"
                                    .equals(BoardSpar.savesLine(mate)), String.valueOf(fight));
                });
            }
        }
        later(30, () -> {
            String fight = hud(player, LmHud.FIGHT);
            line("FIGHT pill after the 10th save: one \"No Friendly Fist saves left\" line, no count", fight != null
                    && fight.contains("No Friendly Fist saves left") && !fight.contains("saves left: "),
                    String.valueOf(fight));
            if (ended(b)) {
                note.accept("V485 SAVES knockdown 11 skipped: the bout already ended");
                return;
            }
            boolean took = hit();
            note.accept("V485 SAVES knockdown 11 took=" + took);
        });
        later(6, () -> {
            var res = BoardSpar.result(player.m_20148_());
            line("SAVES the 11th knockdown is the KO", ended(b) && player.m_6084_() && res != null
                    && res.lines().toString().contains("knockout"), res == null ? "no result" : res.lines().toString());
            ff(player, false);
            ff(mate, false);
            BoardSpar.Bout b2 = bout();
            if (b2 == null) {
                line("SAVES FF-off bout started", false);
                informal();
                return;
            }
            offBout = b2;
            line("SAVES Friendly Fist off for both: no saves line for either fighter", BoardSpar.savesLine(player) == null
                    && BoardSpar.savesLine(mate) == null, "");
            later(30, () -> {
                String fight = hud(player, LmHud.FIGHT);
                line("FIGHT pill with Friendly Fist off for both: no saves line", fight != null && !fight.contains(
                        "Friendly Fist saves"), String.valueOf(fight));
                if (!ended(offBout)) {
                    hit();
                } else {
                    note.accept("V485 SAVES FF-off knockdown skipped: the bout already ended (" + where(offBout) + ")");
                }
            });
            later(6, () -> {
                var r2 = BoardSpar.result(player.m_20148_());
                line("SAVES Friendly Fist off for both: the first knockdown is the KO", ended(b2) && player.m_6084_()
                        && r2 != null && r2.lines().toString().contains("knockout") && b2.freeHeal.isEmpty(),
                        r2 == null ? "no result" : r2.lines().toString());
                informal();
            });
        });
    }

    // ---- C: Friendly Fist in informal fights (no spar session, no rival challenge), every dimension

    private static void informal() {
        later(10, () -> {
            line("INFORMAL no spar session between the two after the bouts", !SparringSystem.sparPair(player, mate)
                    && !BoardSpar.inBout(player.m_20148_()), "");
            SparringSystem.forgetHeldNotice(player.m_20148_(), mate.m_20148_());
            ff(player, true);
            ff(mate, false);
            // No teleport: the bouts sent the player back to its spot on the own plot (dojo world).
        });
        later(40, () -> {
            boolean took = hit();
            note.accept("V485 INFORMAL dojo world hit took=" + took);
        });
        later(3, () -> {
            Long t1 = notice();
            line("INFORMAL dojo world, the victim's Friendly Fist on: a lethal hit leaves them at 1 HP and both are told",
                    player.m_6084_() && lastHp > 0f && lastHp <= 1.01f && t1 != null,
                    "hp right after the hit=" + lastHp + " notice=" + t1);
            ff(player, false);
            ff(mate, true);
            boolean took = hit();
            note.accept("V485 INFORMAL attacker-switch hit took=" + took);
        });
        later(3, () -> {
            Long t = notice();
            line("INFORMAL the attacker's Friendly Fist on: held at 1 HP too", player.m_6084_() && lastHp > 0f
                    && lastHp <= 1.01f, "hp right after the hit=" + lastHp);
            line("INFORMAL the held-blow notice is throttled: a second hold within 30 s tells nobody again",
                    t != null && t.equals(heldFirst), "first=" + heldFirst + " now=" + t);
            // Overworld.
            MinecraftServer server = player.m_20194_();
            ServerLevel home = server.m_129783_();
            DojoWorld.teleport(player, home, home.m_220360_().m_123341_() + 0.5, home.m_220360_().m_123342_() + 2,
                    home.m_220360_().m_123343_() + 0.5, 0f);
            SparringSystem.forgetHeldNotice(player.m_20148_(), mate.m_20148_());
        });
        later(40, () -> {
            boolean took = hit();
            note.accept("V485 INFORMAL overworld hit took=" + took);
        });
        later(3, () -> {
            line("INFORMAL overworld: held at 1 HP, both told", player.m_6084_() && lastHp > 0f
                    && lastHp <= 1.01f && notice() != null, "hp right after the hit=" + lastHp + " dim="
                    + player.m_9236_().m_46472_().m_135782_());
            ServerLevel nether = player.m_20194_().m_129880_(net.minecraft.world.level.Level.f_46429_);
            if (nether != null) {
                DojoWorld.teleport(player, nether, 0.5, 130, 0.5, 0f);
            }
            SparringSystem.forgetHeldNotice(player.m_20148_(), mate.m_20148_());
            note.accept("V485 INFORMAL nether=" + (nether != null));
        });
        later(40, () -> {
            boolean took = hit();
            note.accept("V485 INFORMAL other-dimension hit took=" + took);
        });
        later(3, () -> {
            line("INFORMAL another dimension (the Nether): held at 1 HP, both told", player.m_6084_()
                    && lastHp > 0f && lastHp <= 1.01f && notice() != null,
                    "hp right after the hit=" + lastHp + " now=" + player.m_21223_() + " dim="
                    + player.m_9236_().m_46472_().m_135782_());
            player.m_21153_(player.m_21233_());
            // Friendly Fist off for both: the hit stays lethal (the damage cap passes the full amount).
            ff(player, false);
            ff(mate, false);
            float off = SparringSystem.capLethalSparDamage(player, mate, 1.0e6f);
            line("INFORMAL Friendly Fist off for both: a lethal hit stays lethal", off == 1.0e6f
                    && !SparringSystem.friendlyFistGuards(player, mate), "amount=" + off);
            // A rival challenge stays lethal even with both switches on.
            ff(player, true);
            ff(mate, true);
            try {
                rivalActive().put(player.m_20148_(), "probe485");
                float rv = SparringSystem.capLethalSparDamage(player, mate, 1.0e6f);
                line("INFORMAL a rival challenge stays lethal with Friendly Fist on for both", rv == 1.0e6f
                        && !SparringSystem.friendlyFistGuards(player, mate), "amount=" + rv);
            } catch (Throwable t) {
                line("INFORMAL rival challenge " + t, false);
            } finally {
                try {
                    rivalActive().remove(player.m_20148_());
                } catch (Throwable ignored) {
                }
            }
            ff(player, false);
            ff(mate, false);
            player.m_21153_(player.m_21233_());
            cleanup();
        });
    }

    private static Long heldFirst;
    /** HP right after the latest hit (before natural regen can add to it). */
    private static float lastHp;
    private static BoardSpar.Bout offBout;

    /** Where the player is against the bout (for a failing line). */
    private static String where(BoardSpar.Bout b) {
        return "at " + (int) player.m_20185_() + "," + (int) player.m_20186_() + "," + (int) player.m_20189_()
                + " plot " + DojoWorld.plotIndexAt(player.m_20183_()) + " ring " + (int) b.cx + "," + (int) b.cz
                + " own plot " + mine.plot;
    }

    private static Long notice() {
        try {
            Long t = heldNotices().get(SparringSystem.pairKey(player.m_20148_(), mate.m_20148_()));
            if (heldFirst == null) {
                heldFirst = t;
            }
            return t;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void cleanup() {
        later(5, () -> {
            try {
                MinecraftServer server = player.m_20194_();
                restore(server);
                note.accept("V485 fights done");
            } catch (Throwable t) {
                line("CLEANUP " + t, false);
            }
        });
    }

    private static void restore(MinecraftServer server) throws Exception {
        if (savedUpgrades != null && mine != null) {
            mine.upgrades.clear();
            mine.upgrades.putAll(savedUpgrades);
            mine.builtSignature = "";
        }
        SparStore.get().bond(player.m_20148_()).removeApprenticeUuid(pupil.m_20148_().toString());
        SparStore.get().bond(pupil.m_20148_()).mentorUuid = "";
        clearFx(player);
        DojoRoomEffects.forget(player.m_20148_());
        online(server, mate, false);
        online(server, pupil, false);
        online(server, visitor, false);
        ServerLevel home = server.m_129783_();
        if (player.m_9236_() != home) {
            DojoWorld.teleport(player, home, home.m_220360_().m_123341_() + 0.5, home.m_220360_().m_123342_() + 1,
                    home.m_220360_().m_123343_() + 0.5, 0f);
        }
        fly(false);
        player.m_150110_().f_35934_ = true;
        player.m_21153_(player.m_21233_());
        if (savedMode != null) {
            player.m_143403_(savedMode);
        }
        LmHud.set(player, savedHud);
    }

    // ------------------------------------------------------------------ screenshots on the real client

    /**
     * The FINAL script for -Duiprobe.only=v485fights with a client: the BOOST pill in the boosted meditation room, then
     * the FIGHT pill in a guarded board bout after one save. Each {@code uirecordhud} saves ui-rec-hud-&lt;tag&gt;.png
     * and the client reports what its HUD drew ({@link #hudVerdict}).
     */
    static final String[][] FINAL = {
        {"fights", "boost"}, {"wait", "80"}, {"say", "uirecordhud v485-boost-room"}, {"wait", "60"},
        {"fights", "plot"}, {"wait", "60"}, {"fights", "bout"}, {"wait", "60"}, {"fights", "knock"}, {"wait", "50"},
        {"say", "uirecordhud v485-fight-bout"}, {"wait", "60"},
        {"fights", "cleanup"}, {"wait", "40"}, {"say", "uiquit"},
    };

    private static BoardSpar.Bout shotBout;

    /** One final-phase step on the real client. */
    static void finalStep(ServerPlayer p, String s, Consumer<String> out) {
        player = p;
        note = out;
        try {
            MinecraftServer server = p.m_20194_();
            switch (s) {
                case "boost" -> {
                    setup();
                    if (mine == null) {
                        return;
                    }
                    player.m_150110_().f_35934_ = true;
                    player.m_6885_();
                    // Only the probe player online for the shot (the stand-ins are not real players).
                    online(server, mate, false);
                    online(server, pupil, false);
                    online(server, visitor, false);
                    inRoom(player, mine);
                    note.accept("V485 FINAL in the meditation room: room boosts " + DojoRoomEffects.hudLines(player)
                            + " " + fx(player));
                }
                case "plot" -> {
                    online(server, mate, true);
                    outOfRoom(player, mine);
                    note.accept("V485 FINAL BOOST before the bout: " + hud(player, LmHud.BOOST));
                }
                case "bout" -> {
                    ff(player, true);
                    ff(mate, false);
                    shotBout = bout();
                    if (shotBout != null) {
                        // Face the mate across the ring for the shot.
                        player.m_146922_(-90f);
                        player.m_146926_(10f);
                    }
                }
                case "knock" -> {
                    boolean took = hit();
                    player.m_150110_().f_35934_ = true;
                    note.accept("V485 FINAL one knockdown in the bout took=" + took + " saves line "
                            + BoardSpar.savesLine(player));
                }
                case "cleanup" -> {
                    if (shotBout != null && BoardSpar.boutOf(player.m_20148_()) == shotBout) {
                        BoardSpar.staffCancelBout(player.m_20148_());
                    }
                    ff(player, false);
                    restore(server);
                    note.accept("V485 FINAL cleanup done");
                }
                default -> { }
            }
        } catch (Throwable t) {
            note.accept("V485 FINAL step " + s + " error " + t + ": FAIL");
        }
    }

    /** The client's HUD report for a v485 tag: the element the shot is for must be drawn. */
    static String hudVerdict(String tag, String drawn, String layout) {
        String want = tag.contains("boost") ? LmHud.BOOST : LmHud.FIGHT;
        boolean ok = ("," + drawn + ",").contains("," + want + ",");
        String text = player == null ? "" : String.valueOf(hud(player, want));
        boolean words = tag.contains("boost") ? text.contains(medLine())
                && text.contains(trainLine()) : text.contains("Friendly Fist saves left: 9");
        return "V485 HUD CLIENT " + tag + " drew the " + want + " pill with " + (tag.contains("boost")
                ? "the room lines" : "the saves line") + ": " + (ok && words ? "PASS" : "FAIL") + " | drew " + drawn
                + " | " + want + " = " + text + " | " + layout;
    }
}
