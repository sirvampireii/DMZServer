package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoRoomEffects;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.progression.Momentum;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.dbzlegacy.adaptivedifficulty.util.DmzRewards;
import com.dragonminez.common.init.MainEffects;
import com.dragonminez.server.util.PotionEffectHelper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.4 parts B, C, G, M probe (test only). Some checks need real ticks (an effect running out, the queued
 * Friendly Fist heal and KO), so {@link #run} does the instant checks and queues the rest; {@link #tick} (called by
 * UiProbe every server tick) runs them and returns true until the last one is done.
 *
 * <p>Lines: {@code V484 <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V484Rules {
    private V484Rules() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer mate;
    private static ServerPlayer pupil;
    private static DojoStore.Dojo mine;
    private static DojoStore.Dojo theirs;
    private static Map<String, Integer> savedUpgrades;
    private static GameType savedMode;
    private static double baseTp;
    private static double baseMastery;
    private static MobEffectInstance outsideMastery;
    private static Mob mob;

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v484 rules step", t);
            }
        }
        return true;
    }

    public static boolean busy() {
        return !STEPS.isEmpty();
    }

    // ------------------------------------------------------------------ helpers

    private static void line(String what, boolean ok) {
        note.accept("V484 " + what + ": " + (ok ? "PASS" : "FAIL"));
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V484 " + what + ": " + (ok ? "PASS" : "FAIL") + " | " + detail);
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
            list.add(p);
            by.put(p.m_20148_(), p);
        } else {
            list.remove(p);
            by.remove(p.m_20148_());
        }
    }

    private static ServerPlayer fake(ServerLevel level, String name) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe484:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(p);
        return p;
    }

    private static double tp() {
        return DmzProgression.stats(player).getResources().getTrainingPointsExact();
    }

    /** TP actually gained from an LM award of {@code amount} (DmzRewards.awardTp, the call every LM payout makes). */
    private static double gain(float amount) {
        double before = tp();
        DmzRewards.awardTp(player, amount, null, false, null);
        return tp() - before;
    }

    private static double mastery() {
        return PotionEffectHelper.applyMasteryGainMultiplier(player, 1.0);
    }

    /** DMZ's hit-mastery multiplier for a hit by the player on {@code victim}, through Momentum's real mark. */
    private static double hitMastery(Mob victim) {
        net.minecraftforge.event.entity.living.LivingHurtEvent ev = new net.minecraftforge.event.entity.living.LivingHurtEvent(
                victim, player.m_269291_().m_269075_(player), 5f);
        Momentum.begin(ev);
        try {
            return PotionEffectHelper.applyMasteryGainMultiplier(player, 1.0);
        } finally {
            Momentum.end();
        }
    }

    private static Integer amp(MobEffect e) {
        MobEffectInstance i = player.m_21124_(e);
        return i == null ? null : i.m_19564_();
    }

    private static String fx() {
        MobEffectInstance m = player.m_21124_(MainEffects.MASTERY_GAIN.get());
        MobEffectInstance t = player.m_21124_(MainEffects.TP_GAIN.get());
        return "mastery=" + (m == null ? "none" : m.m_19564_() + "/" + m.m_19557_() + "t") + " tp="
                + (t == null ? "none" : t.m_19564_() + "/" + t.m_19557_() + "t");
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) <= Math.max(0.02 * Math.abs(b), 0.011);
    }

    private static void at(DojoStore.Dojo d, double x, double y, double z) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        double[] w = DojoWorld.world(d.plot, x, y, z);
        DojoWorld.teleport(player, level, w[0], w[1], w[2], 0f);
    }

    private static void fly(boolean on) {
        player.m_150110_().f_35936_ = on;
        player.m_150110_().f_35935_ = on;
        player.m_150110_().f_35934_ = on;
        player.m_6885_();
    }

    private static void clearFx() {
        player.m_21195_(MainEffects.MASTERY_GAIN.get());
        player.m_21195_(MainEffects.TP_GAIN.get());
    }

    private static void ff(ServerPlayer p, boolean on) {
        var data = DmzProgression.stats(p);
        if (data != null) {
            data.getStatus().setFriendlyFistEnabled(on);
        }
    }

    private static List<GuiOpenPacket> page(ServerPlayer p, String screen, String pg) {
        try {
            return UltraScreenSpec.captureSends(() -> UltraGui.open(p, screen, pg));
        } catch (Throwable t) {
            return List.of();
        }
    }

    private static String text(List<GuiOpenPacket> ps) {
        StringBuilder b = new StringBuilder();
        for (GuiOpenPacket p : ps) {
            b.append(p.linesJson()).append(p.buttonsJson());
        }
        return b.toString().replaceAll("§.", "");
    }

    /** Player posts, the mate accepts: a bout in the player's own dojo, ring 1. */
    private static BoardSpar.Bout bout(boolean ranked) {
        DojoWorld.ensureBuilt(player.m_20194_(), mine);
        DojoPlacer.finishNow();
        BoardSpar.setDraft(player.m_20148_(), ranked, 0);
        String post = BoardSpar.apply(player, "board_post", "");
        String acc = BoardSpar.apply(mate, "board_accept", player.m_20148_().toString());
        BoardSpar.Bout b = BoardSpar.boutOf(player.m_20148_());
        if (b != null) {
            // A fake player ignores a same-world teleport: put it on its mark in the ring directly.
            mate.m_6034_(b.cx + 6, DojoWorld.FLOOR_Y + 1, b.cz);
        }
        note.accept("V484 bout " + (ranked ? "ranked" : "friendly") + ": post=" + post + " accept=" + acc);
        return b;
    }

    private static boolean hit() {
        player.m_150110_().f_35934_ = false;
        player.m_21153_(player.m_21233_());
        player.f_19802_ = 0;
        return player.m_6469_(mate.m_269291_().m_269333_(mate), 1.0e6f);
    }

    // ------------------------------------------------------------------ the checks

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false);
            return;
        }
        if (mine == null || theirs == null) {
            return;
        }
        try {
            meditationAndTraining();
        } catch (Throwable t) {
            line("MEDITATION/TRAINING error " + t, false);
        }
    }

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            line("SETUP the dojo world is loaded", false);
            return;
        }
        savedMode = player.f_8941_.m_9290_();
        player.m_143403_(GameType.SURVIVAL);
        mate = fake(level, "V484Mate");
        pupil = fake(level, "V484Pupil");
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
        }
        if (DojoService.dojoOf(mate) == null) {
            DojoService.found(mate, "V484 Mate Dojo", "KI", "", List.of());
        }
        mine = DojoService.dojoOf(player);
        theirs = DojoService.dojoOf(mate);
        if (mine == null || theirs == null || mine == theirs) {
            line("SETUP two dojos", false, "mine=" + mine + " theirs=" + theirs);
            mine = null;
            return;
        }
        savedUpgrades = new HashMap<>(mine.upgrades);
        // 4.8.6 (Part C): room boosts scale with the tier; tier 2 gives the 4.8.4 values these checks pin (training
        // 2x TP = amp 3, meditation 1.5x mastery = amp 1). V486RoomsBoard checks every tier.
        mine.upgrades.put(DojoCatalog.TRAINING, 2);
        mine.upgrades.put(DojoCatalog.MEDITATION, 2);
        theirs.upgrades.put(DojoCatalog.MEDITATION, 1);
        mine.builtSignature = "";
        theirs.builtSignature = "";
        DojoWorld.ensureBuilt(server, mine);
        DojoWorld.ensureBuilt(server, theirs);
        DojoPlacer.finishNow();
        // The pupil is the player's disciple (a bond), for the mentor share.
        SparStore s = SparStore.get();
        s.bond(pupil.m_20148_()).mentorUuid = player.m_20148_().toString();
        s.bond(pupil.m_20148_()).mentorName = player.m_7755_().getString();
        s.bond(player.m_20148_()).addApprentice(pupil.m_20148_().toString(), "V484Pupil");
        Momentum.clear(player);
        clearFx();
        fly(true);
        at(theirs, 59.5, 30, 105.5);
        baseTp = gain(1000f);
        baseMastery = mastery();
        note.accept("V484 SETUP base TP for a 1000 award=" + baseTp + " base mastery x" + baseMastery);
    }

    private static int[] medBox() {
        return com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout.get().boxes.get(DojoCatalog.MEDITATION).get(0);
    }

    private static void meditationAndTraining() {
        int[] b = medBox();
        double mx = (b[0] + b[3]) / 2.0 + 0.5;
        double mz = (b[2] + b[5]) / 2.0 + 0.5;
        double fy = com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout.get().floorY;
        MobEffect mg = MainEffects.MASTERY_GAIN.get();
        MobEffect tg = MainEffects.TP_GAIN.get();

        // ---- B: in the room
        at(mine, mx, fy, mz);
        DojoRoomEffects.apply(player);
        double m = mastery();
        line("MEDITATION member in own room carries MASTERY_GAIN amp 1, form and skill mastery x1.5 (one DMZ helper)",
                Integer.valueOf(1).equals(amp(mg)) && near(m / baseMastery, 1.5), fx() + " ratio=" + m / baseMastery);
        MobEffectInstance roomInst = player.m_21124_(mg);
        line("MEDITATION effect is short (a few seconds) and refreshed by the pulse", roomInst != null
                && roomInst.m_19557_() <= DojoRoomEffects.DURATION_TICKS, fx());

        // ---- C: training hall (tier 2 since 4.8.6), own plot, not fighting
        line("TRAINING tier-2 hall, member in own plot carries TP_GAIN amp 3", Integer.valueOf(3).equals(amp(tg)), fx());
        double award = gain(1000f);
        line("TRAINING an LM TP award (DmzRewards.awardTp) doubles in own plot", near(award / baseTp, 2.0),
                "ratio=" + award / baseTp);
        double t0 = tp();
        mentorShare(pupil, 5000);
        double shareWith = tp() - t0;
        // ---- Momentum (owner revision): the hit scale takes the max of the effect and the bank, never both.
        Mob z = (Mob) net.minecraft.world.entity.EntityType.f_20501_.m_20615_(player.m_284548_());
        z.m_6034_(player.m_20185_() + 2, player.m_20186_(), player.m_20189_());
        z.m_21557_(true);
        player.m_284548_().m_7967_(z);
        com.dbzlegacy.adaptivedifficulty.scaling.MobScaling.retargetToPlayer(z, player);
        if (!com.dbzlegacy.adaptivedifficulty.scaling.MobScaling.isAdPainted(z)) {
            com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.get(z).m_128379_(
                    com.dbzlegacy.adaptivedifficulty.scaling.MobScaling.TAG_ATTR_DMG_SCALED, true);
        }
        mob = z;
        double noBank = hitMastery(z) / baseMastery;
        line("MEDITATION in-room with no Momentum: x1.5 (mob hit and other mastery)", near(noBank, 1.5)
                && near(mastery() / baseMastery, 1.5), "hit=" + noBank + " " + fx());
        Momentum.bank(player);
        DojoRoomEffects.apply(player);
        double hitBank = hitMastery(z) / baseMastery;
        line("MEDITATION in-room difficulty-mob hit with banked Momentum: x1.5, never x2.25", near(hitBank, 1.5)
                && hitBank <= 1.5001, "hit=" + hitBank + " " + fx());
        double otherBank = mastery() / baseMastery;
        line("MEDITATION in-room non-mob mastery with banked Momentum: x1.5 (the room effect, not x1)",
                Integer.valueOf(1).equals(amp(mg)) && near(otherBank, 1.5), "ratio=" + otherBank + " " + fx());
        line("MEDITATION the room effect stays up while Momentum is banked (never withheld or removed)",
                Integer.valueOf(1).equals(amp(mg)), fx());
        // Any MASTERY_GAIN source: a bought 2x boost with Momentum banked is x2 (the higher), not x3.
        MobEffectInstance boughtTwo = new MobEffectInstance(mg, 6000, 3, false, true, true);
        player.m_21195_(mg);
        player.m_7292_(boughtTwo);
        double bought2 = hitMastery(z) / baseMastery;
        line("MEDITATION a bought 2x mastery boost with banked Momentum: x2 (the higher), never x3", near(bought2, 2.0),
                "hit=" + bought2);
        player.m_21195_(mg);
        Momentum.clear(player);
        DojoRoomEffects.apply(player);

        // ---- bought boosts are never downgraded or stripped
        clearFx();
        MobEffectInstance bought = new MobEffectInstance(mg, 6000, 3, false, true, true);
        player.m_7292_(bought);
        MobEffectInstance boughtTp = new MobEffectInstance(tg, 6000, 5, false, true, true);
        player.m_7292_(boughtTp);
        DojoRoomEffects.apply(player);
        line("MEDITATION/TRAINING a stronger bought boost is kept as it is (same effect, same time left)",
                player.m_21124_(mg) == bought && player.m_21124_(tg) == boughtTp && bought.m_19557_() == 6000, fx());
        DojoRoomEffects.boutStarted(player);
        line("TRAINING a bout start never takes away a bought TP boost", player.m_21124_(tg) == boughtTp, fx());
        clearFx();
        player.m_7292_(new MobEffectInstance(tg, 6000, 1, false, true, true));
        DojoRoomEffects.apply(player);
        line("TRAINING a weaker bought TP boost: the higher (the hall's 2x) wins, never both",
                Integer.valueOf(3).equals(amp(tg)) && near(gain(1000f) / baseTp, 2.0), fx());
        clearFx();

        // ---- war: fighters get no room boost; war rewards are Dojo Points and clout, which no TP effect touches.
        DojoRoomEffects.apply(player);
        int pts = mine.points;
        int earned = DojoService.earn(mine, DojoCatalog.Earn.WAR_WIN);
        line("TRAINING a war reward is not doubled (Dojo Points, not TP)", mine.points - pts == earned
                && earned <= 25, "earned=" + earned + " with " + fx());
        try {
            java.lang.reflect.Field f = DojoWar.class.getDeclaredField("FIGHTER");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, String> fighters = (Map<UUID, String>) f.get(null);
            fighters.put(player.m_20148_(), "probe484");
            DojoRoomEffects.apply(player);
            boolean off = amp(tg) == null;
            double w = gain(1000f);
            fighters.remove(player.m_20148_());
            line("TRAINING a war fighter in their own plot carries no 2x (the room takes back its own effect)",
                    off && near(w / baseTp, 1.0), "ratio=" + w / baseTp);
        } catch (Throwable t) {
            line("TRAINING war fighter check " + t, false);
        }
        clearFx();
        DojoRoomEffects.apply(player);

        // ---- one step outside the room box: not refreshed, runs out within seconds; TP stays (still own plot).
        at(mine, mx, fy, b[5] + 1.5);
        outsideMastery = player.m_21124_(mg);
        DojoRoomEffects.apply(player);
        line("MEDITATION one step outside the box the pulse no longer refreshes it", outsideMastery != null
                && player.m_21124_(mg) == outsideMastery, fx());
        final double share = shareWith;
        later(DojoRoomEffects.DURATION_TICKS + 30, () -> {
            line("MEDITATION one step outside, the effect ran out by itself within seconds; mastery x1.0",
                    player.m_21124_(mg) == null && near(mastery() / baseMastery, 1.0), fx());
            double outHit = mob == null ? 0 : hitMastery(mob) / baseMastery;
            Momentum.bank(player);
            double outBank = mob == null ? 0 : hitMastery(mob) / baseMastery;
            Momentum.clear(player);
            line("MEDITATION out of the room: difficulty-mob hit with banked Momentum x1.5 (as before), without x1.0",
                    near(outBank, 1.5) && near(outHit, 1.0), "bank=" + outBank + " none=" + outHit);
            if (mob != null) {
                mob.m_146870_();
                mob = null;
            }
            line("TRAINING still in the own plot (outside the room) the TP boost stays", Integer.valueOf(3)
                    .equals(amp(tg)), fx());
            // Mentor share without the boost, for the ratio.
            at(theirs, 59.5, 30, 105.5);
            clearFx();
            double t1 = tp();
            mentorShare(pupil, 5000);
            double shareWithout = tp() - t1;
            line("TRAINING the mentor share (the one training award LM has) doubles for a mentor in their own plot",
                    shareWithout > 0 && near(share / shareWithout, 2.0), "with=" + share + " without=" + shareWithout);
            // A visitor in another dojo's meditation room gets nothing.
            int[] tb = medBox();
            at(theirs, (tb[0] + tb[3]) / 2.0 + 0.5, fy, (tb[2] + tb[5]) / 2.0 + 0.5);
            DojoRoomEffects.apply(player);
            line("MEDITATION a visitor in another dojo's room gets x1.0 (no effect)", amp(mg) == null
                    && near(mastery() / baseMastery, 1.0), fx());
            line("TRAINING outside the own plot x1.0 (no effect)", amp(tg) == null && near(gain(1000f) / baseTp, 1.0),
                    fx());
            // Back in the own plot: the boost comes up; then wait outside to watch it run out.
            at(mine, mx, fy, mz);
            DojoRoomEffects.apply(player);
            at(theirs, 59.5, 30, 105.5);
        });
        later(DojoRoomEffects.DURATION_TICKS + 30, () -> {
            line("TRAINING after leaving the own plot the TP boost ran out by itself; awards x1.0", amp(tg) == null
                    && near(gain(1000f) / baseTp, 1.0), fx());
            rankedGate();
        });
    }

    // ------------------------------------------------------------------ G + C in a bout + M1

    private static void rankedGate() {
        DojoStore store = DojoStore.get();
        String me = player.m_20148_().toString();
        String them = mate.m_20148_().toString();
        // 4.8.6: the gate reads the constant (5 in 4.8.4, 3 since 4.8.6); "below" is one spar short of it.
        final int gate = com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog.RANKED_GATE;
        final int below = gate - 1;
        store.player(me, "").unrankedSpars = below;
        store.player(them, "V484Mate").unrankedSpars = below;
        BoardSpar.setDraft(player.m_20148_(), false, 0);
        String r4 = BoardSpar.apply(player, "board_mode", "");
        line("RANKED GATE one short of the gate: ranked stays locked, the copy reads the gate", r4.contains("after " + gate + " friendly spars")
                && !BoardSpar.draft(player.m_20148_()).ranked(), r4);
        String board = text(page(player, "spar", "sparboard"));
        line("RANKED GATE board counter reads the constant (one short: 1 to go)", board.contains(
                gate + " friendly spars: " + below + " done, 1 to go") && !board.contains("30 friendly"), "");
        BoardSpar.Post ranked = new BoardSpar.Post(mate.m_20148_(), "V484Mate", true, "", 0L, 0, null, "",
                System.currentTimeMillis(), BoardSpar.Want.TP);
        String why4 = BoardSpar.whyNot(player, ranked);
        line("RANKED GATE one short of the gate cannot accept a ranked post", why4 != null && why4.contains(
                "after " + gate + " friendly spars") && why4.contains("1 to go"), why4);
        store.player(me, "").unrankedSpars = gate;
        String r5 = BoardSpar.apply(player, "board_mode", "");
        line("RANKED GATE at the gate: ranked unlocks", BoardSpar.draft(player.m_20148_()).ranked(), r5);
        // Ranked post by the player (5); the mate with 4 cannot accept it, with 5 it can.
        DojoRoomEffects.apply(player);
        BoardSpar.setDraft(player.m_20148_(), true, 0);
        String post = BoardSpar.apply(player, "board_post", "");
        String acc4 = BoardSpar.apply(mate, "board_accept", me);
        line("RANKED GATE at the gate can post ranked; one short cannot accept it", post.contains("Posted a ranked spar")
                && acc4.contains("after " + gate + " friendly spars") && !BoardSpar.inBout(player.m_20148_()), post + " / " + acc4);
        store.player(them, "V484Mate").unrankedSpars = gate;
        BoardSpar.apply(player, "board_unpost", "");
        // Go into the own plot first so the hall's 2x is up when the bout starts.
        int[] b = medBox();
        at(mine, (b[0] + b[3]) / 2.0 + 0.5, com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout.get().floorY,
                (b[2] + b[5]) / 2.0 + 0.5);
        DojoRoomEffects.apply(player);
        boolean upBefore = Integer.valueOf(3).equals(amp(MainEffects.TP_GAIN.get()));
        BoardSpar.Bout bt = bout(true);
        line("RANKED GATE at the gate can accept ranked", bt != null && bt.ranked, "");
        if (bt == null) {
            cleanup();
            return;
        }
        // C: in the bout (in the own plot) no 2x: the bout start took the hall's effect back and the pulse skips it.
        DojoRoomEffects.apply(player);
        boolean off = amp(MainEffects.TP_GAIN.get()) == null;
        double before = tp();
        var rt = SparringSystem.runtime(player.m_20148_());
        int paid = com.dbzlegacy.adaptivedifficulty.sparring.SparCombat.awardCombatTp(player, mate, rt, 5f, "melee");
        double got = tp() - before;
        String how = "spar payout awardCombatTp=" + paid;
        // 4.8.15 (fix 4): a ranked hit is held, not paid; the held TP is paid at a counted settle. Check the hit paid
        // nothing, then pay the held hits the way settle does (still in the own plot, hall effect off) and measure.
        if (paid > 0) {
            boolean held = got == 0.0 && rt.pendingAwards.contains(paid);
            line("TRAINING a ranked hit is held until settle (4.8.15), nothing paid on the hit", held,
                    "got " + got + " pending " + rt.pendingAwards);
            try {
                java.lang.reflect.Method pay = BoardSpar.class.getDeclaredMethod("payRankedTp", BoardSpar.Bout.class,
                        boolean.class, com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime.class,
                        com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime.class);
                pay.setAccessible(true);
                java.util.List<Integer> heldAwards = new java.util.ArrayList<>(rt.pendingAwards);
                double b2 = tp();
                pay.invoke(null, bt, true, bt.a.equals(player.m_20148_()) ? rt : null,
                        bt.a.equals(player.m_20148_()) ? null : rt);
                got = tp() - b2;
                paid = heldAwards.stream().mapToInt(Integer::intValue).sum();
                how = "settle payout of the held hits " + heldAwards;
            } catch (Exception e) {
                how = "settle payout could not run: " + e;
            }
        }
        if (paid <= 0) {
            got = gain(1000f);
            paid = 1000;
            how = "stand-in has no DMZ stats, so the spar payout's own call (DmzRewards.awardTp) was measured";
        }
        line("TRAINING a ranked board-spar payout in the own plot does NOT double", upBefore && off
                && near(got / paid / (baseTp / 1000.0), 1.0), how + " ratio=" + (got / paid / (baseTp / 1000.0))
                + " upBefore=" + upBefore);
        // M1 with Friendly Fist on (the victim's switch), first knockdown heals.
        ff(player, true);
        ff(mate, false);
        boolean took = hit();
        later(5, () -> {
            BoardSpar.Bout x = BoardSpar.boutOf(player.m_20148_());
            line("FREE HEAL FF on: the first knockdown heals to full and the bout continues", x == bt && !boutSettled(bt)
                    && player.m_6084_() && player.m_21223_() >= player.m_21233_() - 0.01f && bt.freeHeal.containsKey(
                    player.m_20148_()), "took=" + took + " hp=" + player.m_21223_());
            // 4.8.5 (B1): ten heals per bout now (V485Fights counts them one by one); spend the rest so the next
            // knockdown is the KO, as this 4.8.4 check expects.
            bt.freeHeal.put(player.m_20148_(), BoardSpar.FF_SAVES);
            hit();
        });
        later(5, () -> {
            var res = BoardSpar.result(player.m_20148_());
            line("FREE HEAL FF on: the knockdown after the last save in the same bout is the KO", boutSettled(bt) && !BoardSpar.inBout(
                    player.m_20148_()) && player.m_6084_() && res != null && res.lines().toString().contains("knockout"),
                    res == null ? "no result" : res.lines().toString());
            ff(player, false);
            ff(mate, false);
            BoardSpar.Bout b2 = bout(false);
            if (b2 == null) {
                line("FREE HEAL FF off bout started", false);
                return;
            }
            line("FREE HEAL a new bout starts with the latch reset", b2.freeHeal.isEmpty());
            hit();
            later(5, () -> {
                var r2 = BoardSpar.result(player.m_20148_());
                line("FREE HEAL FF off for both: the first knockdown is the KO, as before", boutSettled(b2)
                        && player.m_6084_() && r2 != null && r2.lines().toString().contains("knockout"),
                        r2 == null ? "no result" : r2.lines().toString());
                keepIn();
            });
        });
    }

    private static boolean boutSettled(BoardSpar.Bout b) {
        return BoardSpar.boutOf(player.m_20148_()) != b;
    }

    // ------------------------------------------------------------------ M2

    private static void keepIn() {
        MinecraftServer server = player.m_20194_();
        BoardSpar.Bout b = bout(false);
        if (b == null) {
            line("KEEP-IN bout started", false);
            cleanup();
            return;
        }
        ServerLevel level = DojoWorld.level(server);
        DojoWorld.teleport(player, level, b.cx + DojoWorld.RING_OUT_HALF + 4, DojoWorld.FLOOR_Y + 1, b.cz, 0f);
        BoardSpar.pulse(server);
        boolean walkBack = BoardSpar.boutOf(player.m_20148_()) == b && Math.abs(player.m_20185_() - b.cx) < 1.0
                && Math.abs(player.m_20189_() - b.cz) < 1.0;
        line("KEEP-IN walking past the ring edge mid-bout: pulled back to the centre, the bout continues", walkBack,
                (int) player.m_20185_() + "," + (int) player.m_20189_() + " centre " + (int) b.cx + "," + (int) b.cz);
        DojoWorld.teleport(player, level, b.cx, DojoWorld.FLOOR_Y + 8, b.cz - DojoWorld.RING_OUT_HALF - 5, 0f);
        BoardSpar.pulse(server);
        boolean flyBack = BoardSpar.boutOf(player.m_20148_()) == b && Math.abs(player.m_20189_() - b.cz) < 1.0;
        line("KEEP-IN flying past the ring edge mid-bout: pulled back, the bout continues", flyBack, "");
        ServerLevel home = server.m_129783_();
        DojoWorld.teleport(player, home, home.m_220360_().m_123341_(), home.m_220360_().m_123342_() + 1,
                home.m_220360_().m_123343_(), 0f);
        BoardSpar.pulse(server);
        var res = BoardSpar.result(player.m_20148_());
        line("KEEP-IN teleporting out of the dojo world mid-bout still ends it", BoardSpar.boutOf(player.m_20148_()) != b
                && res != null && res.lines().toString().contains("ring-out"), res == null ? "no result"
                : res.lines().toString());
        cleanup();
    }

    private static void cleanup() {
        later(5, () -> {
            try {
                MinecraftServer server = player.m_20194_();
                if (savedUpgrades != null) {
                    mine.upgrades.clear();
                    mine.upgrades.putAll(savedUpgrades);
                    mine.builtSignature = "";
                }
                SparStore.get().bond(player.m_20148_()).removeApprenticeUuid(pupil.m_20148_().toString());
                SparStore.get().bond(pupil.m_20148_()).mentorUuid = "";
                clearFx();
                Momentum.clear(player);
                DojoRoomEffects.forget(player.m_20148_());
                online(server, mate, false);
                online(server, pupil, false);
                if (DojoWorld.inDojoWorld(player)) {
                    DojoWorld.returnPlayer(player);
                }
                fly(false);
                player.m_150110_().f_35934_ = true;
                player.m_21153_(player.m_21233_());
                if (savedMode != null) {
                    player.m_143403_(savedMode);
                }
                note.accept("V484 rules done");
            } catch (Throwable t) {
                line("CLEANUP " + t, false);
            }
        });
    }

    /** 4.8.15: a ranked hit's mentor share is held and paid at a counted settle; this runs both steps at once. */
    private static void mentorShare(ServerPlayer apprentice, int amount) {
        com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime held =
                new com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime();
        SparringSystem.accrueMentorShare(apprentice, held, amount);
        SparringSystem.payMentorShares(apprentice, held);
    }
}
