package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.dojo.PracticeSpar;
import com.dbzlegacy.adaptivedifficulty.progression.util.ApothicAttributes;
import com.dbzlegacy.adaptivedifficulty.progression.combat.KiWeapons;
import com.dbzlegacy.adaptivedifficulty.sparring.SparCombat;
import com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.dbzlegacy.adaptivedifficulty.util.DmzRewards;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.15 probe (test only), fixes 3, 4 and 7.
 *
 * <ul>
 *   <li>KI (fix 3): Ki weapon TP is off inside friendly, ranked and practice bouts ({@code KiWeapons.inFormalBout} for
 *       both fighters and the practice dummy) and on again outside. The real Ki weapon TP needs Apothic Attributes'
 *       experience-gained attribute; without it on the rig only the gate is checked (said in a note line).</li>
 *   <li>RANKED (fix 4): ranked hits pay nothing at the hit (held as the session's pending TP, with the mentor share);
 *       a forfeit, a disconnect, a bout under a minute and a one-sided bout pay nothing at all; a counted bout pays the
 *       whole held amount and the mentor share at settle; a friendly bout still holds nothing.</li>
 *   <li>WAGER (fix 7): the escrow record is in dojos.json on disk right at accept; settle removes it from disk before
 *       the winner is paid, and a simulated crash (reload from disk, the startup stale refund) pays nothing again; an
 *       owed payout is gone from disk before the coins, and a second login after a reload pays nothing; escrow then a
 *       crash refunds both stakes exactly once.</li>
 * </ul>
 *
 * <p>Lines: {@code V4815 SPAR <AREA> <what>: PASS|FAIL | detail}. TP, coins, gates, the mentor bond and the dojos the
 * probe made are put back. PU mentor TP in friendly PU bouts is unchanged code (V487Mentor covers it).
 */
public final class V4815Spar {
    private V4815Spar() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer f1;
    private static ServerPlayer mentor;
    private static final List<String> madeDojos = new ArrayList<>();
    private static GameType savedMode;
    private static int gateMe = -1;
    private static int gateF1 = -1;
    private static String bondWas = "";
    private static String bondNameWas = "";
    private static double tpMe;
    private static double tpF1;
    private static double tpMentor;
    private static long coinsMe;
    private static long coinsF1;
    /** What 100 TP through DmzRewards really adds to the player / the mentor (title TP bonus). */
    private static double unitMe = 100.0;
    private static double unitMentor = 100.0;
    private static BoardSpar.Bout bout;

    private static final long STAKE = DojoCatalog.COIN_STEPS[0];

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
                line("STEP", "error " + t, false, "");
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 spar step", t);
            }
        }
        return true;
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4815 SPAR " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    // ------------------------------------------------------------------ helpers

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

    private static void onlineQuiet(ServerPlayer p, boolean on) {
        try {
            online(player.m_20194_(), p, on);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static ServerPlayer fake(ServerLevel level, String name) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe4815s:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        return p;
    }

    private static double tp(ServerPlayer p) {
        return DmzProgression.stats(p).getResources().getTrainingPointsExact();
    }

    private static void setTp(ServerPlayer p, double v) {
        DmzProgression.stats(p).getResources().setTrainingPointsExact(v);
    }

    private static long coins(ServerPlayer p) {
        return AncientCoinEconomy.balance(p);
    }

    /** Coins in the fewest pieces (the same split as the board's own payout). */
    private static void give(ServerPlayer p, long copper) {
        long left = copper;
        AncientCoinEconomy.CoinKind[] kinds = AncientCoinEconomy.CoinKind.values();
        java.util.Arrays.sort(kinds, (x, y) -> Long.compare(y.copperValue, x.copperValue));
        for (AncientCoinEconomy.CoinKind k : kinds) {
            long n = left / k.copperValue;
            if (n > 0) {
                AncientCoinEconomy.grantExact(p, k, n);
                left -= n * k.copperValue;
            }
        }
    }

    private static String onDisk() {
        try {
            return Files.readString(DojoStore.path(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static String escrowKey() {
        return player.m_20148_() + "|" + f1.m_20148_();
    }

    private static boolean owedFor(ServerPlayer p) {
        String id = p.m_20148_().toString();
        for (DojoStore.Escrow e : DojoStore.get().escrow.values()) {
            if ("OWED".equals(e.kind) && id.equals(e.a)) {
                return true;
            }
        }
        return false;
    }

    private static String resultText(UUID id) {
        BoardSpar.Result r = BoardSpar.result(id);
        return r == null ? "no result" : String.join(" / ", r.lines()).replaceAll("§.", "");
    }

    /** The probe player posts (ranked or friendly, wager step), f1 accepts. */
    private static boolean startBout(String area, boolean ranked, int wagerStep) {
        UUID me = player.m_20148_();
        DojoWorld.ensureBuilt(player.m_20194_(), DojoService.dojoOf(player));
        DojoPlacer.finishNow();
        BoardSpar.setDraft(me, ranked, wagerStep);
        BoardSpar.setDraft(f1.m_20148_(), ranked, 0);
        String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
        String acc = BoardSpar.apply(f1, BoardSpar.ACT_ACCEPT, me.toString());
        bout = BoardSpar.boutOf(me);
        if (bout == null) {
            line(area, "a " + (ranked ? "ranked" : "friendly") + " bout starts", false, posted + " | " + acc);
            return false;
        }
        f1.m_6034_(bout.cx + 3, DojoWorld.FLOOR_Y + 1, bout.cz);
        return true;
    }

    private static void end(BoardSpar.Bout b, UUID winner, String how) {
        if (b == null) {
            return;
        }
        try {
            java.lang.reflect.Method m = BoardSpar.class.getDeclaredMethod("end", BoardSpar.Bout.class, UUID.class,
                    String.class);
            m.setAccessible(true);
            m.invoke(null, b, winner, how);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void forfeitIfAny() {
        if (BoardSpar.boutOf(player.m_20148_()) != null) {
            BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
        }
        if (PracticeSpar.active(player.m_20148_())) {
            PracticeSpar.apply(player, PracticeSpar.ACT_FORFEIT, "");
        }
    }

    /** Five real ranked hits through the spar TP path. */
    private static void hits(SparPlayerRuntime rt) {
        for (int i = 0; i < 5; i++) {
            SparCombat.awardCombatTp(player, f1, rt, SparCombat.PREVIEW_MELEE_BASE, "melee");
        }
    }

    private static int shareSum(SparPlayerRuntime rt) {
        return rt.pendingMentorShare.values().stream().flatMap(List::stream).mapToInt(Integer::intValue).sum();
    }

    // ------------------------------------------------------------------ run

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        madeDojos.clear();
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP", "error " + t, false, "");
            cleanup();
            return;
        }
        later(10, V4815Spar::friendly);
        later(40, V4815Spar::practice);
        later(40, () -> rankedEnd("FORFEIT", "a forfeit", false, true));
        later(40, () -> rankedEnd("DISCONNECT", "a disconnect", false, true));
        later(40, () -> rankedEnd("KO", "a KO under a minute", false, true));
        later(40, () -> rankedEnd("KO", "a one-sided KO past a minute", true, false));
        later(40, () -> rankedEnd("KO", "a counted KO (past a minute, both landed damage)", true, true));
        later(40, V4815Spar::wagerSettle);
        later(40, V4815Spar::wagerOwed);
        later(40, V4815Spar::wagerCrash);
        later(40, V4815Spar::cleanup);
    }

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            throw new IllegalStateException("the dojo world is not loaded");
        }
        savedMode = player.f_8941_.m_9290_();
        player.m_143403_(GameType.SURVIVAL);
        f1 = fake(level, "V4815Spar1");
        mentor = fake(level, "V4815Mentor");
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        if (DojoService.dojoOf(f1) == null) {
            DojoService.found(f1, "V4815 Spar Dojo", "KI", "", List.of());
            madeDojos.add(f1.m_20148_().toString());
        }
        DojoStore store = DojoStore.get();
        gateMe = store.player(player.m_20148_().toString(), player.m_7755_().getString()).unrankedSpars;
        gateF1 = store.player(f1.m_20148_().toString(), f1.m_7755_().getString()).unrankedSpars;
        store.player(player.m_20148_().toString(), "").unrankedSpars = DojoCatalog.RANKED_GATE;
        store.player(f1.m_20148_().toString(), "").unrankedSpars = DojoCatalog.RANKED_GATE;
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        bondWas = bond.mentorUuid == null ? "" : bond.mentorUuid;
        bondNameWas = bond.mentorName == null ? "" : bond.mentorName;
        bond.mentorUuid = mentor.m_20148_().toString();
        bond.mentorName = mentor.m_7755_().getString();
        tpMe = tp(player);
        tpF1 = tp(f1);
        tpMentor = tp(mentor);
        coinsMe = coins(player);
        coinsF1 = coins(f1);
        double b0 = tp(player);
        DmzRewards.awardTp(player, 100, "probe", false, "Spar");
        unitMe = tp(player) - b0;
        setTp(player, tpMe);
        double m0 = tp(mentor);
        DmzRewards.awardTp(mentor, 100, "probe", false, "Mentor");
        unitMentor = tp(mentor) - m0;
        setTp(mentor, tpMentor);
        note.accept("V4815 SPAR SETUP 100 TP adds " + unitMe + " to the player, " + unitMentor + " to the mentor");
    }

    /** Friendly bout: Ki weapon TP gate on for both; spar hits hold nothing. */
    private static void friendly() {
        if (!startBout("FRIENDLY", false, 0)) {
            return;
        }
        line("KI", "inside a friendly bout Ki weapon TP is off for both fighters",
                KiWeapons.inFormalBout(player) && KiWeapons.inFormalBout(f1), "");
        SparPlayerRuntime rt = SparringSystem.runtime(player.m_20148_());
        double before = tp(player);
        int got = SparCombat.awardCombatTp(player, f1, rt, SparCombat.PREVIEW_MELEE_BASE, "melee");
        line("FRIENDLY", "a friendly bout still pays no spar TP and holds none", got == 0 && rt.sessionTp == 0.0
                && tp(player) == before && rt.pendingMentorShare.isEmpty(), "award " + got + ", held " + rt.sessionTp);
        forfeitIfAny();
        later(20, () -> {
            line("KI", "outside a bout Ki weapon TP is on again", !KiWeapons.inFormalBout(player)
                    && !KiWeapons.inFormalBout(f1), "");
            if (ApothicAttributes.experienceGained(player) > 1.0) {
                note.accept("V4815 SPAR KI the player has an experience-gained bonus: in-bout hits above were gated");
            } else {
                note.accept("V4815 SPAR KI real Ki weapon TP not measured: no experience-gained attribute on the rig"
                        + " (Apothic Attributes); the bout gate is what decides it");
            }
        });
    }

    /** Practice spar: the player and the shadow dummy are both in a formal bout. */
    private static void practice() {
        String r = PracticeSpar.start(player);
        PracticeSpar.Practice pr = PracticeSpar.practice(player.m_20148_());
        boolean ok = pr != null && KiWeapons.inFormalBout(player)
                && (pr.dummyRef == null || KiWeapons.inFormalBout(pr.dummyRef));
        line("KI", "inside a practice spar Ki weapon TP is off (player and shadow dummy)", ok, r);
        forfeitIfAny();
    }

    /** A ranked bout, five held hits, then one way of ending it. */
    private static void rankedEnd(String how, String label, boolean pastMinute, boolean bothDamage) {
        if (!startBout("RANKED", true, 0)) {
            return;
        }
        UUID me = player.m_20148_();
        SparPlayerRuntime rp = SparringSystem.runtime(me);
        SparPlayerRuntime rf = SparringSystem.runtime(f1.m_20148_());
        double before = tp(player);
        double mBefore = tp(mentor);
        hits(rp);
        double held = rp.sessionTp;
        int share = shareSum(rp);
        List<Integer> heldHits = new ArrayList<>(rp.pendingAwards);
        List<Integer> heldShares = new ArrayList<>();
        rp.pendingMentorShare.values().forEach(heldShares::addAll);
        boolean nothingYet = tp(player) == before && tp(mentor) == mBefore;
        line("RANKED", label + ": hits pay nothing yet, the TP and mentor share are held", nothingYet && held > 0
                && share > 0, "held " + held + ", mentor share held " + share + ", balance +" + (tp(player) - before));
        if (pastMinute) {
            bout.startAt = System.currentTimeMillis() - DojoCatalog.MIN_FIGHT_MS - 5_000L;
        }
        rp.sessionDmg = 50;
        rf.sessionDmg = bothDamage ? 50 : 0;
        BoardSpar.Bout b = bout;
        end(b, "DISCONNECT".equals(how) || "FORFEIT".equals(how) ? f1.m_20148_() : me, how);
        double gained = tp(player) - before;
        double mGained = tp(mentor) - mBefore;
        String res = resultText(me);
        boolean counted = pastMinute && bothDamage && "KO".equals(how);
        if (counted) {
            // What 4.8.14 paid for the same hits: one DmzRewards.awardTp per hit (DragonMineZ rounds each grant).
            double want = perHit(player, before, heldHits);
            double mWant = perHit(mentor, mBefore, heldShares);
            String earned = "TP earned " + DmzRewards.formatWhole(gained);
            line("RANKED", label + ": pays exactly what the same hits paid one by one in 4.8.14, mentor share too",
                    gained == want && mGained == mWant && gained > 0 && mGained > 0,
                    "player +" + gained + " (per hit " + want + "), mentor +" + mGained + " (per hit " + mWant + "), "
                            + heldHits.size() + " hits, summed held " + held);
            line("RANKED", label + ": the result's 'TP earned' is what was paid", res.contains(earned),
                    earned + " | " + res);
        } else {
            line("RANKED", label + ": keeps no TP and pays no mentor share", gained == 0.0 && mGained == 0.0
                    && res.contains("wasn't paid"), "player +" + gained + ", mentor +" + mGained + " | " + res);
        }
    }

    /** Replays {@code grants} one awardTp each from {@code from}, returns the total added, restores the balance. */
    private static double perHit(ServerPlayer p, double from, List<Integer> grants) {
        double now = tp(p);
        setTp(p, from);
        for (Integer g : grants) {
            DmzRewards.awardTp(p, g, null, false, null);
        }
        double total = tp(p) - from;
        setTp(p, now);
        return total;
    }

    /** Escrow on disk at accept; settle removes it on disk before paying; a crash after settle refunds nothing. */
    private static void wagerSettle() {
        give(player, STAKE);
        give(f1, STAKE);
        long me0 = coins(player);
        long f0 = coins(f1);
        if (!startBout("WAGER", false, 1)) {
            return;
        }
        String disk = onDisk();
        line("WAGER", "escrow: the record is in dojos.json on disk right at accept, both stakes taken",
                disk.contains(escrowKey()) && coins(player) == me0 - STAKE && coins(f1) == f0 - STAKE,
                "on disk " + disk.contains(escrowKey()) + ", coins " + (coins(player) - me0) + " / " + (coins(f1) - f0));
        end(bout, player.m_20148_(), "KO");
        String after = onDisk();
        long paid = coins(player) - me0;
        line("WAGER", "settle: the escrow is gone from disk and the winner got both stakes once",
                !after.contains(escrowKey()) && paid == STAKE, "winner net +" + paid + " (want +" + STAKE + ")");
        // Simulated crash before the next periodic save: reload from disk, run the startup refund.
        DojoStore.get().load();
        BoardSpar.refundStaleEscrow();
        line("WAGER", "a crash after settle: the reloaded store refunds nothing (no double refund)",
                !owedFor(player) && !owedFor(f1) && coins(player) - me0 == STAKE, "owed me " + owedFor(player)
                        + ", owed f1 " + owedFor(f1));
    }

    /** f1 wins while offline: owed on disk; the payout at login reaches disk first; a reload and login pays nothing. */
    private static void wagerOwed() {
        give(player, STAKE);
        give(f1, STAKE);
        long f0 = coins(f1);
        if (!startBout("OWED", false, 1)) {
            return;
        }
        onlineQuiet(f1, false);
        end(bout, f1.m_20148_(), "KO");
        boolean owedDisk = onDisk().contains("owed|" + f1.m_20148_());
        onlineQuiet(f1, true);
        SparringSystem.runtime(f1.m_20148_()).resetSession();   // the "offline" side's session never closed
        BoardSpar.onLogin(f1);
        long got = coins(f1) - f0;
        boolean goneDisk = !onDisk().contains("owed|" + f1.m_20148_());
        line("OWED", "an offline winner's coins are owed on disk; at login the record leaves disk and they're paid once",
                owedDisk && goneDisk && got == STAKE, "owed on disk " + owedDisk + ", gone after " + goneDisk
                        + ", f1 net +" + got);
        DojoStore.get().load();
        BoardSpar.onLogin(f1);
        line("OWED", "a crash after the payout: logging in again pays nothing", coins(f1) - f0 == STAKE,
                "f1 net +" + (coins(f1) - f0));
    }

    /** Escrow then a crash: the record survives on disk and the startup refund returns both stakes exactly once. */
    private static void wagerCrash() {
        give(player, STAKE);
        give(f1, STAKE);
        long me0 = coins(player);
        long f0 = coins(f1);
        if (!startBout("CRASH", false, 1)) {
            return;
        }
        DojoStore.get().load();
        boolean held = DojoStore.get().escrow.containsKey(escrowKey());
        BoardSpar.refundStaleEscrow();
        boolean owedBoth = owedFor(player) && owedFor(f1) && !DojoStore.get().escrow.containsKey(escrowKey());
        boolean owedDisk = onDisk().contains("owed|" + player.m_20148_()) && onDisk().contains("owed|" + f1.m_20148_());
        forfeitIfAny();                                    // the bout's escrow is gone: settle pays nothing more
        BoardSpar.onLogin(player);
        BoardSpar.onLogin(f1);
        BoardSpar.refundStaleEscrow();
        BoardSpar.onLogin(player);
        BoardSpar.onLogin(f1);
        line("CRASH", "escrow then a crash: the record was on disk, the startup refund owes both, each gets the stake"
                        + " back exactly once", held && owedBoth && owedDisk && coins(player) == me0 && coins(f1) == f0,
                "held " + held + ", owed both " + owedBoth + " (disk " + owedDisk + "), net " + (coins(player) - me0)
                        + " / " + (coins(f1) - f0));
    }

    private static void cleanup() {
        try {
            MinecraftServer server = player.m_20194_();
            UUID me = player.m_20148_();
            forfeitIfAny();
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(me, false, 0);
            DojoStore store = DojoStore.get();
            if (f1 != null) {
                BoardSpar.apply(f1, BoardSpar.ACT_UNPOST, "");
                BoardSpar.onLogout(f1.m_20148_());
                String fid = f1.m_20148_().toString();
                store.escrow.entrySet().removeIf(e -> e.getKey().contains(fid) || fid.equals(e.getValue().a)
                        || fid.equals(e.getValue().b));
                if (gateF1 >= 0) {
                    store.player(fid, "").unrankedSpars = gateF1;
                }
                long d = coins(f1) - coinsF1;
                if (d > 0) {
                    AncientCoinEconomy.charge(f1, d);
                } else if (d < 0) {
                    give(f1, -d);
                }
                setTp(f1, tpF1);
                online(server, f1, false);
            }
            String mid = me.toString();
            store.escrow.entrySet().removeIf(e -> e.getKey().contains(mid) || mid.equals(e.getValue().a)
                    || mid.equals(e.getValue().b));
            if (gateMe >= 0) {
                store.player(mid, "").unrankedSpars = gateMe;
            }
            long d = coins(player) - coinsMe;
            if (d > 0) {
                AncientCoinEconomy.charge(player, d);
            } else if (d < 0) {
                give(player, -d);
            }
            setTp(player, tpMe);
            SparStore.MentorBond bond = SparStore.get().bond(me);
            bond.mentorUuid = bondWas;
            bond.mentorName = bondNameWas;
            SparStore.get().markDirty();
            if (mentor != null) {
                setTp(mentor, tpMentor);
                online(server, mentor, false);
            }
            for (String id : madeDojos) {
                store.dojos.remove(id);
            }
            madeDojos.clear();
            store.saveNow();
            player.m_143403_(savedMode == null ? GameType.SURVIVAL : savedMode);
            note.accept("V4815 SPAR CLEANUP done (TP, coins, gates, mentor bond restored)");
        } catch (Throwable t) {
            note.accept("V4815 SPAR CLEANUP error " + t);
        }
    }
}
