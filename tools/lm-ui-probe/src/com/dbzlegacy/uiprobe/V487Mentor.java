package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.progression.DmzSkillUtil;
import com.dbzlegacy.adaptivedifficulty.progression.ProgressionData;
import com.dbzlegacy.adaptivedifficulty.progression.skills.PotentialProgression;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.dragonminez.common.stats.StatsData;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.7 part C probe (test only): mentor TP for PU training spars. The stand-in f1 is the higher-level mentor and
 * posts; the probe player (lower level, never set Wants) accepts and takes the hits (a stand-in takes no hits through
 * the damage path). Clause 1: accepting a PU post trains the acceptor, so the mentor earns 50 TP per event and the
 * bout result says "trained this spar" for both; a TP post trains nobody. Clause 2: with the trainee's Potential at 30
 * the mentor still earns 50 TP per event, no PU accrues; the gates still apply (no movement, duplicate hit). Level-up:
 * a trainee who levels up pays the mentor (level difference x 500). The probe player's Potential is restored after.
 *
 * <p>Lines: {@code V487 MENTOR <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V487Mentor {
    private V487Mentor() {}

    private record Step(int at, Runnable work) {}

    private static final String SKILL = "potentialunlock";
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer f1;
    private static final List<String> madeDojos = new ArrayList<>();
    private static GameType savedMode;
    private static boolean savedHud;
    private static int savedPu = -1;
    private static final Map<String, Long> savedKeys = new HashMap<>();
    private static BoardSpar.Bout bout;
    /** What a 50 TP mentor grant really adds to f1 (DmzRewards applies the TP gain multipliers). */
    private static double unit = 50.0;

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v487 mentor step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V487 MENTOR " + what + ": " + (ok ? "PASS" : "FAIL")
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
                UUID.nameUUIDFromBytes(("uiprobe487m:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        return p;
    }

    private static void tap(ServerPlayer from, ServerPlayer to) {
        to.m_150110_().f_35934_ = false;
        to.f_19802_ = 0;
        to.m_6469_(from.m_269291_().m_269333_(from), 1.0f);
        to.m_20334_(0.0, 0.0, 0.0);
        to.f_19864_ = true;
    }

    private static void want(ServerPlayer p, BoardSpar.Want w) {
        for (int i = 0; i < 3 && BoardSpar.draft(p.m_20148_()).want() != w; i++) {
            BoardSpar.apply(p, BoardSpar.ACT_WANT, "");
        }
    }

    private static int level(ServerPlayer p) {
        StatsData d = DmzProgression.stats(p);
        return d == null ? -1 : d.getLevel();
    }

    private static double tp(ServerPlayer p) {
        return DmzProgression.stats(p).getResources().getTrainingPointsExact();
    }

    private static int pu(ServerPlayer p) {
        return DmzSkillUtil.level(DmzProgression.stats(p).getSkills(), SKILL);
    }

    private static void setPu(ServerPlayer p, int lvl) {
        DmzSkillUtil.setLevel(DmzProgression.stats(p).getSkills(), SKILL, lvl);
        ProgressionData.storedPut(p, "potentialunlock_last_known_level", lvl);
    }

    private static long puPoints(ServerPlayer p) {
        long sum = 0;
        for (int i = 1; i <= 30; i++) {
            sum += ProgressionData.storedGetLong(p, "potentialunlock_points_to_level_" + i, 0L);
        }
        return sum;
    }

    /** A fresh method each event so the 5-method streak never blocks a case it is not testing. */
    private static void freshEvent(ServerPlayer p) {
        ProgressionData.storedRemove(p, "potentialunlock_last_method");
        ProgressionData.storedRemove(p, "potentialunlock_same_method_streak");
        ProgressionData.storedPut(p, "potential_movement_valid_until", System.currentTimeMillis() + 5000L);
    }

    private static String resultText(UUID id) {
        BoardSpar.Result r = BoardSpar.result(id);
        return r == null ? "no result" : String.join(" / ", r.lines()).replaceAll("§.", "");
    }

    /** f1 posts with {@code postWant}; the player (draft TP, never touched) accepts. */
    private static boolean startBout(String area, BoardSpar.Want postWant) {
        UUID me = player.m_20148_();
        BoardSpar.setDraft(f1.m_20148_(), false, 0);
        want(f1, postWant);
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.TP);
        String posted = BoardSpar.apply(f1, BoardSpar.ACT_POST, "");
        String acc = BoardSpar.apply(player, BoardSpar.ACT_ACCEPT, f1.m_20148_().toString());
        bout = BoardSpar.boutOf(me);
        if (bout == null) {
            line(area + " the player accepts f1's post", false, posted + " | " + acc);
            return false;
        }
        f1.m_6034_(bout.cx - 3, DojoWorld.FLOOR_Y + 1, bout.cz);
        return true;
    }

    private static void endBout() {
        if (BoardSpar.boutOf(player.m_20148_()) != null) {
            BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
        }
    }

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        madeDojos.clear();
        List<String> st = new ArrayList<>(PotentialProgression.selfTest());
        st.addAll(BoardSpar.selfTest());
        line("SELFTEST mentor rule + accept rule (PotentialProgression and BoardSpar self-tests)", st.isEmpty(),
                st.isEmpty() ? "clean" : st.toString());
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            cleanup();
            return;
        }
        later(10, V487Mentor::puPost);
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
        savedPu = pu(player);
        savedKeys.clear();
        for (int i = 1; i <= 30; i++) {
            String k = "potentialunlock_points_to_level_" + i;
            if (ProgressionData.storedHas(player, k)) {
                savedKeys.put(k, ProgressionData.storedGetLong(player, k, 0L));
            }
        }
        f1 = fake(level, "V487Mentor1");
        // The mentor: a much higher character level than the probe player.
        StatsData fd = DmzProgression.stats(f1);
        int target = level(player) + 20;
        for (int s = 50; level(f1) <= target && s <= 200_000; s *= 2) {
            fd.getStats().setStrength(s);
            fd.getStats().setStrikePower(s);
            fd.getStats().setResistance(s);
            fd.getStats().setVitality(s);
            fd.getStats().setKiPower(s);
            fd.getStats().setEnergy(s);
        }
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        if (DojoService.dojoOf(f1) == null) {
            DojoService.found(f1, "V487 Mentor Dojo", "KI", "", List.of());
            madeDojos.add(f1.m_20148_().toString());
        }
        double b0 = tp(f1);
        com.dbzlegacy.adaptivedifficulty.util.DmzRewards.awardTp(f1, 50, "probe", false, "Mentor");
        unit = tp(f1) - b0;
        note.accept("V487 MENTOR SETUP a 50 TP grant adds " + unit + " TP to f1 (the TP gain multipliers)");
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(f1));
        DojoPlacer.finishNow();
        setPu(player, 5);
        line("SETUP the mentor f1 is a higher character level than the probe player",
                level(f1) > level(player), "f1 " + level(f1) + " vs player " + level(player) + ", player PU 5");
    }

    /** Clause 1: a PU post, an acceptor who never set Wants: both train; the mentor earns 50 TP per event. */
    private static void puPost() {
        if (!startBout("C1", BoardSpar.Want.POTENTIAL)) {
            cleanup();
            return;
        }
        line("C1 a PU post: the poster and the acceptor (draft TP, never set) both train",
                bout.potentialA && bout.potentialB && SparringSystem.trainsPotentialInSession(player),
                "A=" + bout.potentialA + " B=" + bout.potentialB);
        later(10, () -> {
            freshEvent(player);
            double before = tp(f1);
            long pts = puPoints(player);
            tap(f1, player);
            double gained = tp(f1) - before;
            long ptsGained = puPoints(player) - pts;
            line("C1 a hit: the acceptor earns PU points and the mentor earns 50 TP (was zero before 4.8.7)",
                    ptsGained > 0 && Math.abs(gained - unit) < 0.01, "PU points +" + ptsGained + ", mentor TP +" + gained);
        });
        later(25, () -> {
            // Level-up: the next hit fills the bar; the mentor gets 50 + (level difference x 500).
            int cur = pu(player);
            ProgressionData.storedPut(player, "potentialunlock_points_to_level_" + (cur + 1), (cur + 1) * 100L - 1L);
            freshEvent(player);
            double before = tp(f1);
            int diff = level(f1) - level(player);
            tap(f1, player);
            double gained = tp(f1) - before;
            line("C1 the trainee levels up mid-spar: the mentor gets 50 + level difference x 500",
                    pu(player) == cur + 1 && gained > unit + diff * 500.0 * 0.99 && gained < (unit + diff * 500.0) * 1.1,
                    "PU " + cur + " -> " + pu(player) + ", mentor TP +" + gained + " (difference " + diff + ")");
        });
        later(5, () -> {
            endBout();
            String r = resultText(player.m_20148_());
            line("C1 the bout result shows 'Potential Unlock: trained this spar' for the acceptor",
                    r.contains("Potential Unlock") && r.contains("trained this spar") && !r.contains("off (not looked for)"), r);
        });
        later(20 * 2, V487Mentor::tpPost);
    }

    /** A TP post and an acceptor who never set Wants: nobody trains, no mentor TP. */
    private static void tpPost() {
        if (!startBout("TP", BoardSpar.Want.TP)) {
            cleanup();
            return;
        }
        later(10, () -> {
            freshEvent(player);
            double before = tp(f1);
            long pts = puPoints(player);
            tap(f1, player);
            line("TP a TP post: neither trains, the hit pays no PU points and no mentor TP",
                    !bout.potentialA && !bout.potentialB && puPoints(player) == pts && tp(f1) == before,
                    "A=" + bout.potentialA + " B=" + bout.potentialB + " mentor TP +" + (tp(f1) - before));
            endBout();
        });
        later(20 * 2, V487Mentor::maxed);
    }

    /** Clause 2: the trainee's Potential at 30: the mentor still earns 50 TP per event that passes the gates. */
    private static void maxed() {
        setPu(player, 30);
        if (!startBout("C2", BoardSpar.Want.POTENTIAL)) {
            cleanup();
            return;
        }
        later(10, () -> {
            freshEvent(player);
            double before = tp(f1);
            long pts = puPoints(player);
            tap(f1, player);
            double gained = tp(f1) - before;
            line("C2 trainee at PU 30: the mentor still earns 50 TP, no PU points accrue, Potential stays 30",
                    Math.abs(gained - unit) < 0.01 && puPoints(player) == pts && pu(player) == 30,
                    "mentor TP +" + gained + ", PU points +" + (puPoints(player) - pts) + ", PU " + pu(player));
        });
        later(25, () -> {
            // The movement gate still applies at max: no movement, no mentor TP.
            ProgressionData.storedRemove(player, "potential_movement_valid_until");
            ProgressionData.storedPut(player, "potential_last_move_x", player.m_20185_());
            ProgressionData.storedPut(player, "potential_last_move_z", player.m_20189_());
            double before = tp(f1);
            tap(f1, player);
            line("C2 at PU 30 a hit without moving pays no mentor TP (the movement gate)", tp(f1) == before,
                    "mentor TP +" + (tp(f1) - before));
        });
        later(25, () -> {
            // The 500 ms duplicate window still applies at max: two hits in one tick pay once.
            freshEvent(player);
            double before = tp(f1);
            tap(f1, player);
            tap(f1, player);
            double gained = tp(f1) - before;
            line("C2 at PU 30 two hits inside the duplicate window pay the mentor once", Math.abs(gained - unit) < 0.01,
                    "mentor TP +" + gained);
            endBout();
        });
        later(20 * 2, V487Mentor::cleanup);
    }

    private static void cleanup() {
        try {
            MinecraftServer server = player.m_20194_();
            UUID me = player.m_20148_();
            endBout();
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(me, false, 0);
            if (f1 != null) {
                BoardSpar.apply(f1, BoardSpar.ACT_UNPOST, "");
                BoardSpar.onLogout(f1.m_20148_());
                online(server, f1, false);
            }
            for (String id : madeDojos) {
                DojoStore.get().dojos.remove(id);
            }
            madeDojos.clear();
            DojoStore.get().markDirty();
            if (savedPu >= 0) {
                setPu(player, savedPu);
                for (int i = 1; i <= 30; i++) {
                    ProgressionData.storedRemove(player, "potentialunlock_points_to_level_" + i);
                }
                for (Map.Entry<String, Long> e : savedKeys.entrySet()) {
                    ProgressionData.storedPut(player, e.getKey(), e.getValue());
                }
                DmzSkillUtil.sync(player);
            }
            player.m_143403_(savedMode == null ? GameType.SURVIVAL : savedMode);
            LmHud.set(player, savedHud);
            note.accept("V487 MENTOR CLEANUP done (Potential restored to " + savedPu + ")");
        } catch (Throwable t) {
            note.accept("V487 MENTOR CLEANUP error " + t);
        }
    }
}
