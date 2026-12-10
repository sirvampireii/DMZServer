package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoRoomEffects;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.BoardRefresh;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.NavHistory;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import com.dbzlegacy.adaptivedifficulty.net.gui.MenuRefresh;
import com.dbzlegacy.adaptivedifficulty.progression.tp.DeathTpPenalty;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * LM 4.8.6 part "roomsboard" probe (test only): Part C, room boosts scale with the room's tier (amps, pill lines, the
 * bought-boost rule at each tier, bouts, the death penalty, a reopen's step-down on the real player, Momentum's max)
 * and Part F, a post that leaves the Spar Board leaves every open board (logout, expiry, unpost, accept, staff
 * removal; page kept or clamped; the accept-ask page and other pages untouched; no removal, no refresh).
 *
 * <p>Viewers are server-side stand-in players (FakePlayerFactory, put in the player list): each opens the real board
 * through {@code UltraDojoScreens.open}, which records it in NavHistory exactly like a client click would, and the
 * refresh builds each viewer's real board packet ({@link BoardRefresh#lastSent}). Stand-ins have no LM client, so the
 * refresh records but does not send for them; the probe player (a real LM client) is a viewer too and does get the
 * re-sent page on the wire. {@link #run} queues everything; {@link #tick} (UiProbe calls it every tick, after
 * V485Fights) runs it.
 *
 * <p>Lines: {@code V486RB <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V486RoomsBoard {
    private V486RoomsBoard() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static DojoStore.Dojo mine;
    private static Map<String, Integer> savedUpgrades;
    private static ServerPlayer pupil;
    private static final List<ServerPlayer> FAKES = new ArrayList<>();
    private static final List<DojoStore.Dojo> MADE = new ArrayList<>();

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v486 roomsboard step", t);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private static void line(String what, boolean ok) {
        note.accept("V486RB " + what + ": " + (ok ? "PASS" : "FAIL"));
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V486RB " + what + ": " + (ok ? "PASS" : "FAIL") + " | " + detail);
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
                UUID.nameUUIDFromBytes(("uiprobe486rb:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        FAKES.add(p);
        return p;
    }

    /** A stand-in with a dojo of its own (no plot: posting and the board need only the membership). */
    private static ServerPlayer member(ServerLevel level, String name) throws Exception {
        ServerPlayer p = fake(level, name);
        if (DojoService.dojoOf(p) == null) {
            MADE.add(V484Shell.found(DojoStore.get(), p, name + " Dojo", "KI", new ArrayList<>()));
        }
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

    private static MobEffectInstance bought(ServerPlayer p, MobEffect e, int amp) {
        MobEffectInstance i = new MobEffectInstance(e, 20 * 600, amp, false, true, true);
        p.m_21195_(e);
        p.m_7292_(i);
        return i;
    }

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
        int[] b = DojoLayout.get().boxes.get(DojoCatalog.MEDITATION).get(0);
        at(p, d, (b[0] + b[3]) / 2.0 + 0.5, DojoLayout.get().floorY, (b[2] + b[5]) / 2.0 + 0.5);
    }

    private static void tiers(int med, int train) {
        mine.upgrades.put(DojoCatalog.MEDITATION, med);
        mine.upgrades.put(DojoCatalog.TRAINING, train);
    }

    private static List<String> lines(ServerPlayer p) {
        return DojoRoomEffects.hudLines(p);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, BoardSpar.Post> posts() throws Exception {
        java.lang.reflect.Field f = BoardSpar.class.getDeclaredField("POSTS");
        f.setAccessible(true);
        return (Map<UUID, BoardSpar.Post>) f.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, String> warFighters() throws Exception {
        java.lang.reflect.Field f = DojoWar.class.getDeclaredField("FIGHTER");
        f.setAccessible(true);
        return (Map<UUID, String>) f.get(null);
    }

    /** {@code p} opens the real Spar Board on page {@code page} (recorded in NavHistory like a click). */
    private static GuiOpenPacket openBoard(ServerPlayer p, int page) {
        List<GuiOpenPacket> got = UltraScreenSpec.captureSends(() -> UltraDojoScreens.open(p,
                page > 0 ? "sparboard:" + page : "sparboard", null));
        return got.isEmpty() ? null : got.get(got.size() - 1);
    }

    private static boolean shows(GuiOpenPacket p, String name) {
        return p != null && p.buttonsJson().contains("Accept " + name);
    }

    private static String post(ServerPlayer p) {
        BoardSpar.setDraft(p.m_20148_(), false, 0);
        return BoardSpar.apply(p, BoardSpar.ACT_POST, "");
    }

    // ------------------------------------------------------------------ entry

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        FAKES.clear();
        MADE.clear();
        now = 0;
        List<String> st = new ArrayList<>(DojoRoomEffects.selfTest());
        st.addAll(BoardRefresh.selfTest());
        String nav = NavHistory.selfTest();
        if (!"OK".equals(nav)) {
            st.add("nav: " + nav);
        }
        line("SELFTEST room tiers (DojoRoomEffects), board refresh (MenuRefresh) and NavHistory.viewing self-tests",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        // Everything else waits for the first tick this probe gets (after V485Fights has put the dojo back).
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
                roomsInstant();
            } catch (Throwable t) {
                line("ROOMS error " + t, false);
            }
            roomsStepDown();
            // The board steps queue their own follow-ups; the last one queues the cleanup.
            board();
        });
    }

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            line("SETUP the dojo world is loaded", false);
            return;
        }
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
        }
        mine = DojoService.dojoOf(player);
        if (mine == null || mine.plot < 0) {
            line("SETUP the probe player's dojo with a plot", false, String.valueOf(mine));
            mine = null;
            return;
        }
        savedUpgrades = new HashMap<>(mine.upgrades);
        tiers(1, 1);
        mine.builtSignature = "";
        DojoWorld.ensureBuilt(server, mine);
        DojoPlacer.finishNow();
        pupil = fake(level, "V486Pupil");
        SparStore s = SparStore.get();
        s.bond(pupil.m_20148_()).mentorUuid = player.m_20148_().toString();
        s.bond(pupil.m_20148_()).mentorName = player.m_7755_().getString();
        s.bond(player.m_20148_()).addApprentice(pupil.m_20148_().toString(), "V486Pupil");
        note.accept("V486RB SETUP dojo " + mine.name + " plot " + mine.plot);
    }

    // ---- Part C: instant checks on a disciple standing in the master's meditation room

    private static void roomsInstant() throws Exception {
        MobEffect mg = MainEffects.MASTERY_GAIN.get();
        MobEffect tg = MainEffects.TP_GAIN.get();
        inRoom(pupil, mine);
        int[][] want = {{0, 1}, {1, 3}, {3, 7}};
        String[] med = {"Meditation ×1.25 mastery", "Meditation ×1.5 mastery", "Meditation ×2 mastery"};
        String[] train = {"Training hall 1.5x TP", "Training hall 2x TP", "Training hall 3x TP"};
        for (int t = 1; t <= 3; t++) {
            tiers(t, t);
            clearFx(pupil);
            DojoRoomEffects.apply(pupil);
            List<String> l = lines(pupil);
            line("TIER " + t + " meditation room: MASTERY_GAIN amp " + want[t - 1][0] + " and the pill reads \""
                    + med[t - 1] + "\"", Integer.valueOf(want[t - 1][0]).equals(amp(pupil, mg)) && l.contains(med[t - 1]),
                    l + " " + fx(pupil));
            line("TIER " + t + " training hall: TP_GAIN amp " + want[t - 1][1] + " and the pill reads \"" + train[t - 1]
                    + "\"", Integer.valueOf(want[t - 1][1]).equals(amp(pupil, tg)) && l.contains(train[t - 1]),
                    l + " " + fx(pupil));
        }
        // Bought boosts at each tier: equal blocks (no line), stronger blocks, weaker is replaced (line shows).
        for (int t = 1; t <= 3; t++) {
            tiers(t, t);
            int ma = DojoRoomEffects.meditationAmp(t);
            int ta = DojoRoomEffects.trainingAmp(t);
            clearFx(pupil);
            MobEffectInstance eqM = bought(pupil, mg, ma);
            MobEffectInstance eqT = bought(pupil, tg, ta);
            DojoRoomEffects.apply(pupil);
            List<String> l = lines(pupil);
            line("BOUGHT tier " + t + ": a bought boost equal to the room's (mastery amp " + ma + ", TP amp " + ta
                    + ") blocks both rooms and hides both lines", l.isEmpty() && pupil.m_21124_(mg) == eqM
                    && pupil.m_21124_(tg) == eqT, l + " " + fx(pupil));
            clearFx(pupil);
            MobEffectInstance stM = bought(pupil, mg, ma + 2);
            MobEffectInstance stT = bought(pupil, tg, ta + 2);
            DojoRoomEffects.apply(pupil);
            l = lines(pupil);
            line("BOUGHT tier " + t + ": a stronger bought boost blocks both rooms and hides both lines",
                    l.isEmpty() && pupil.m_21124_(mg) == stM && pupil.m_21124_(tg) == stT, l + " " + fx(pupil));
            clearFx(pupil);
            if (ma > 0) {
                bought(pupil, mg, ma - 1);
            }
            bought(pupil, tg, ta - 1);
            DojoRoomEffects.apply(pupil);
            l = lines(pupil);
            line("BOUGHT tier " + t + ": a weaker bought boost is replaced by the room's amp and the room line shows",
                    Integer.valueOf(ma).equals(amp(pupil, mg)) && Integer.valueOf(ta).equals(amp(pupil, tg))
                            && l.contains(med[t - 1]) && l.contains(train[t - 1]), l + " " + fx(pupil));
        }
        // Brief examples.
        tiers(1, 1);
        clearFx(pupil);
        bought(pupil, tg, 1);
        DojoRoomEffects.apply(pupil);
        List<String> l = lines(pupil);
        line("BOUGHT training tier 1 (1.5x) against an equal bought 1.5x TP: no training line", l.stream()
                .noneMatch(x -> x.startsWith("Training hall")), l + " " + fx(pupil));
        tiers(1, 3);
        clearFx(pupil);
        bought(pupil, tg, 3);
        DojoRoomEffects.apply(pupil);
        l = lines(pupil);
        line("BOUGHT training tier 3 (3x) against a bought 2x TP: the room lands and shows \"Training hall 3x TP\"",
                l.contains("Training hall 3x TP") && Integer.valueOf(7).equals(amp(pupil, tg)), l + " " + fx(pupil));
        // Never in a bout: a fighting disciple gets no training boost, and the pulse takes back only the room's own.
        tiers(3, 3);
        clearFx(pupil);
        DojoRoomEffects.apply(pupil);
        boolean had = Integer.valueOf(7).equals(amp(pupil, tg));
        try {
            warFighters().put(pupil.m_20148_(), "probe486");
            DojoRoomEffects.apply(pupil);
            var a = DojoRoomEffects.active(pupil);
            line("BOUT a fighting disciple: the pulse takes back the hall's own 3x, no training line (no doubled"
                    + " payout), meditation stays", had && amp(pupil, tg) == null && !a.training() && a.meditation(),
                    fx(pupil) + " " + lines(pupil));
        } finally {
            warFighters().remove(pupil.m_20148_());
        }
        clearFx(pupil);
        DojoRoomEffects.apply(pupil);
        DojoRoomEffects.boutStarted(pupil);
        boolean ownGone = amp(pupil, tg) == null;
        MobEffectInstance b2 = bought(pupil, tg, 3);
        DojoRoomEffects.boutStarted(pupil);
        line("BOUT a bout start takes back only the room's own TP instance, never a bought one", ownGone
                && pupil.m_21124_(tg) == b2, fx(pupil));
        // Never under the death TP penalty.
        clearFx(pupil);
        PersistentDataAccess.putLong(pupil, DeathTpPenalty.KEY, System.currentTimeMillis() + DeathTpPenalty.DURATION_MS);
        try {
            DojoRoomEffects.apply(pupil);
            l = lines(pupil);
            line("PENALTY under the death TP penalty: no training boost at tier 3 and no training line",
                    amp(pupil, tg) == null && l.stream().noneMatch(x -> x.startsWith("Training hall"))
                            && Integer.valueOf(3).equals(amp(pupil, mg)), l + " " + fx(pupil));
        } finally {
            PersistentDataAccess.putLong(pupil, DeathTpPenalty.KEY, System.currentTimeMillis() - 1000L);
        }
        // Momentum banked + the room effect: the higher, never both (DMZ's own reader for the effect multiplier).
        java.lang.reflect.Method eff = com.dbzlegacy.adaptivedifficulty.progression.Momentum.class
                .getDeclaredMethod("effectMultiplier", net.minecraft.world.entity.Entity.class);
        eff.setAccessible(true);
        java.lang.reflect.Method sc = com.dbzlegacy.adaptivedifficulty.progression.Momentum.class
                .getDeclaredMethod("scale", Object.class, Object.class, double.class, double.class, double.class);
        sc.setAccessible(true);
        StringBuilder mom = new StringBuilder();
        boolean momOk = true;
        for (int t = 1; t <= 3; t++) {
            tiers(t, 3);
            clearFx(pupil);
            DojoRoomEffects.apply(pupil);
            double e = (Double) eff.invoke(null, pupil);
            double base = 100.0;
            double withEffect = base * e;
            double low = (Double) sc.invoke(null, pupil, pupil, 1.1, e, withEffect);
            double high = (Double) sc.invoke(null, pupil, pupil, 2.5, e, withEffect);
            double roomMult = DojoRoomEffects.multiplierOf(DojoRoomEffects.meditationAmp(t));
            boolean ok = Math.abs(e - roomMult) < 1e-6 && Math.abs(low - base * Math.max(1.1, e)) < 1e-6
                    && Math.abs(high - base * 2.5) < 1e-6;
            momOk &= ok;
            mom.append(" t").append(t).append(" e=").append(e).append(" x1.1->").append(low).append(" x2.5->")
                    .append(high);
        }
        line("MOMENTUM banked Momentum and the meditation room take the higher of the two at every tier, never both",
                momOk, mom.toString());
        clearFx(pupil);
        tiers(1, 1);
    }

    // ---- Part C: a reopen drops every tier by one; the real player's effect steps down by itself

    private static void roomsStepDown() {
        MinecraftServer server = player.m_20194_();
        MobEffect mg = MainEffects.MASTERY_GAIN.get();
        MobEffect tg = MainEffects.TP_GAIN.get();
        later(1, () -> {
            clearFx(player);
            ServerLevel home = server.m_129783_();
            if (player.m_9236_() != home) {
                DojoWorld.teleport(player, home, home.m_220360_().m_123341_() + 0.5, home.m_220360_().m_123342_() + 1,
                        home.m_220360_().m_123343_() + 0.5, 0f);
            }
        });
        later(60, () -> {
            tiers(3, 3);
            inRoom(player, mine);
        });
        later(60, () -> {
            DojoRoomEffects.apply(player);
            List<String> l = lines(player);
            line("STEPDOWN the master in their tier-3 room carries mastery amp 3 and TP amp 7 (×2, 3x)",
                    Integer.valueOf(3).equals(amp(player, mg)) && Integer.valueOf(7).equals(amp(player, tg))
                            && l.contains("Meditation ×2 mastery") && l.contains("Training hall 3x TP"),
                    l + " " + fx(player));
            // A reopen: every upgrade one tier lower (the same rule DojoService.reopen applies).
            for (String up : new String[] {DojoCatalog.MEDITATION, DojoCatalog.TRAINING}) {
                mine.upgrades.put(up, DojoCatalog.afterReopen(up, DojoService.tier(mine, up)));
            }
            DojoRoomEffects.apply(player);
            l = lines(player);
            line("STEPDOWN right after the reopen (tiers 2): the room's stronger instance stays until it runs out, the"
                    + " line names what is really on", DojoService.tier(mine, DojoCatalog.TRAINING) == 2
                    && Integer.valueOf(7).equals(amp(player, tg)) && l.contains("Training hall 3x TP"),
                    l + " " + fx(player));
        });
        // 3 s duration + one pulse cycle: the pulse is the server's own (the player stands on the plot).
        later(DojoRoomEffects.DURATION_TICKS + 30, () -> {
            List<String> l = lines(player);
            line("STEPDOWN within one pulse cycle after it ran out: mastery amp 1 and TP amp 3, the pill reads "
                    + "\"Meditation ×1.5 mastery\" and \"Training hall 2x TP\"", Integer.valueOf(1).equals(amp(player,
                    mg)) && Integer.valueOf(3).equals(amp(player, tg)) && l.contains("Meditation ×1.5 mastery")
                    && l.contains("Training hall 2x TP"), l + " " + fx(player));
            // A bought boost is never touched by the step-down: a bought 3x TP over a tier-2 hall stays.
            MobEffectInstance b = bought(player, tg, 7);
            DojoRoomEffects.apply(player);
            line("STEPDOWN a bought 3x TP over the tier-2 hall stays as it is (no line, never downgraded)",
                    player.m_21124_(tg) == b && lines(player).stream().noneMatch(x -> x.startsWith("Training hall")),
                    fx(player));
            clearFx(player);
            tiers(1, 1);
        });
    }

    // ---- Part F: a post that leaves the board leaves every open board

    private static ServerPlayer viewer;
    private static ServerPlayer pager;
    private static ServerPlayer asker;
    private static ServerPlayer elsewhere;
    private static int runsBefore;

    private static void expectGone(String what, ServerPlayer gone, String goneName) {
        later(5, () -> {
            Map<UUID, GuiOpenPacket> sent = BoardRefresh.lastSent();
            GuiOpenPacket b = sent.get(viewer.m_20148_());
            boolean ran = BoardRefresh.runs() > runsBefore;
            line("BOARD " + what + ": the open board of a viewer re-renders without the post, no navigation",
                    ran && b != null && !shows(b, goneName) && MenuRefresh.isRefresh(b) && b.pageId().startsWith(
                            "sparboard"), "runs " + runsBefore + "->" + BoardRefresh.runs() + " viewers "
                            + sent.size() + " page " + (b == null ? "none" : b.pageId()));
            line("BOARD " + what + ": the accept-ask viewer and the Sparring Home viewer are not re-rendered",
                    !sent.containsKey(asker.m_20148_()) && !sent.containsKey(elsewhere.m_20148_()), sent.keySet()
                            .toString());
        });
    }

    private static void arm(ServerPlayer poster, String posterName) {
        BoardRefresh.resetForTest();
        GuiOpenPacket before = openBoard(viewer, 0);
        NavHistory.record(asker.m_20148_(), "spar", "board_accept:" + poster.m_20148_());
        NavHistory.record(elsewhere.m_20148_(), "spar", "home");
        runsBefore = BoardRefresh.runs();
        if (!shows(before, posterName)) {
            line("BOARD setup: the viewer sees " + posterName + "'s post before it goes", false,
                    before == null ? "no packet" : before.buttonsJson());
        }
    }

    private static void board() {
        later(1, () -> {
            try {
                ServerLevel level = DojoWorld.level(player.m_20194_());
                viewer = member(level, "V486View");
                pager = member(level, "V486Pager");
                asker = member(level, "V486Ask");
                elsewhere = member(level, "V486Home");
                posts().clear();
                // Logout.
                ServerPlayer a = member(level, "V486Lout");
                String p = post(a);
                arm(a, "V486Lout");
                // The real logout order: LM's logout handler runs (history cleared, post and draft removed), then the
                // player leaves the list.
                NavHistory.clear(a.m_20148_());
                BoardSpar.onLogout(a.m_20148_());
                online(player.m_20194_(), a, false);
                note.accept("V486RB BOARD logout: posted=" + p);
                expectGone("poster logs out", a, "V486Lout");
                later(1, () -> {
                    try {
                        ServerPlayer fresh = member(level, "V486Fresh");
                        GuiOpenPacket f = openBoard(fresh, 0);
                        line("BOARD a board opened fresh after the poster logged out never shows the post (regression)",
                                f != null && !shows(f, "V486Lout") && BoardSpar.postOf(a.m_20148_()) == null,
                                f == null ? "none" : f.buttonsJson().length() + " chars");
                    } catch (Throwable t) {
                        line("BOARD fresh " + t, false);
                    }
                });
                // Expiry: the post is made 15 minutes old; the bout pulse (once a second) sweeps it.
                later(2, () -> {
                    try {
                        ServerPlayer e = member(level, "V486Expy");
                        post(e);
                        arm(e, "V486Expy");
                        BoardSpar.Post x = posts().get(e.m_20148_());
                        posts().put(e.m_20148_(), new BoardSpar.Post(x.poster(), x.name(), x.ranked(), x.wagerKind(),
                                x.wager(), x.range(), x.target(), x.targetName(),
                                System.currentTimeMillis() - BoardSpar.POST_MS - 1000L, x.want()));
                    } catch (Throwable t) {
                        line("BOARD expiry setup " + t, false);
                    }
                });
                later(30, () -> line("BOARD expiry: the 15-minute post is swept by the once-a-second pulse",
                        BoardRefresh.runs() > runsBefore, "runs " + runsBefore + "->" + BoardRefresh.runs()));
                expectGoneNow("the post expires (15 min)", "V486Expy");
                // Unpost.
                later(2, () -> {
                    try {
                        ServerPlayer u = member(level, "V486Unpo");
                        post(u);
                        arm(u, "V486Unpo");
                        String r = BoardSpar.apply(u, BoardSpar.ACT_UNPOST, "");
                        note.accept("V486RB BOARD unpost: " + r);
                    } catch (Throwable t) {
                        line("BOARD unpost setup " + t, false);
                    }
                });
                expectGoneNow("the poster takes the post down", "V486Unpo");
                // Staff removal.
                later(2, () -> {
                    try {
                        ServerPlayer s = member(level, "V486Staf");
                        post(s);
                        arm(s, "V486Staf");
                        note.accept("V486RB BOARD staff remove: " + BoardSpar.staffRemovePost(s.m_20148_()));
                    } catch (Throwable t) {
                        line("BOARD staff setup " + t, false);
                    }
                });
                expectGoneNow("staff removes the post", "V486Staf");
                accept(level);
            } catch (Throwable t) {
                line("BOARD error " + t, false);
            }
        });
    }

    /** The check for a removal made by the step just queued (expectGone measured from the queue end). */
    private static void expectGoneNow(String what, String name) {
        expectGone(what, null, name);
    }

    private static void accept(ServerLevel level) {
        // Accept: the probe player (a real LM client, its dojo on a built plot) posts; a stand-in with a dojo accepts.
        // The probe player is a board viewer too, so the re-sent page goes on the wire to a real client.
        later(2, () -> {
            try {
                ServerPlayer c = fake(level, "V486Acc");
                if (DojoService.dojoOf(c) == null) {
                    DojoService.found(c, "V486 Acc Dojo", "KI", "", List.of());
                }
                tiers(1, 1);
                DojoWorld.ensureBuilt(player.m_20194_(), mine);
                DojoPlacer.finishNow();
                String p = post(player);
                arm(player, player.m_7755_().getString());
                NavHistory.record(player.m_20148_(), "spar", "sparboard");
                String r = BoardSpar.apply(c, BoardSpar.ACT_ACCEPT, player.m_20148_().toString());
                note.accept("V486RB BOARD accept: post=" + p + " accept=" + r + " bout="
                        + (BoardSpar.boutOf(player.m_20148_()) != null));
            } catch (Throwable t) {
                line("BOARD accept setup " + t, false);
            }
        });
        later(5, () -> {
            Map<UUID, GuiOpenPacket> sent = BoardRefresh.lastSent();
            GuiOpenPacket b = sent.get(viewer.m_20148_());
            GuiOpenPacket mineB = sent.get(player.m_20148_());
            line("BOARD a third player accepts the post: the open board of a viewer re-renders without it",
                    BoardRefresh.runs() > runsBefore && b != null && !shows(b, player.m_7755_().getString()),
                    "viewers " + sent.size());
            line("BOARD the probe player (real LM client, on the board) gets the re-sent page on the wire, marked"
                    + " refreshOnly (the poster now sees \"You're fighting\")", mineB != null && MenuRefresh.isRefresh(
                    mineB) && LmNativeNetwork.hasNativeClient(player) && mineB.linesJson().contains("fighting"),
                    "native=" + LmNativeNetwork.hasNativeClient(player) + " lines " + (mineB == null ? "none"
                            : mineB.linesJson()));
            if (BoardSpar.boutOf(player.m_20148_()) != null) {
                BoardSpar.staffCancelBout(player.m_20148_());
            }
            paging(level);
        });
    }

    private static void paging(ServerLevel level) {
        later(2, () -> {
            try {
                posts().clear();
                for (int i = 1; i <= 6; i++) {
                    post(member(level, "V486Pg" + i));
                }
                BoardRefresh.resetForTest();
                // 4.8.11 (C): two cards a page, so six posts are three pages; the pager opens the third. 4.8.11
                // (Addendum 7): two a page needs no ranked-gate line, so the pager is past the gate here.
                com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.get().player(pager.m_20148_().toString(),
                        pager.m_7755_().getString()).unrankedSpars = com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog
                        .RANKED_GATE;
                GuiOpenPacket p2 = openBoard(pager, 2);
                openBoard(viewer, 0);
                runsBefore = BoardRefresh.runs();
                note.accept("V486RB PAGE the pager opened page 3: " + (p2 == null ? "none" : p2.pageId()));
                BoardSpar.apply(member(level, "V486Pg6"), BoardSpar.ACT_UNPOST, "");
            } catch (Throwable t) {
                line("PAGE setup " + t, false);
            }
        });
        later(5, () -> {
            GuiOpenPacket b = BoardRefresh.lastSent().get(pager.m_20148_());
            line("PAGE a viewer on page 3 stays on page 3 when a post goes and the page still exists (5 posts)",
                    b != null && "sparboard:2".equals(b.pageId()), b == null ? "none" : b.pageId());
            try {
                runsBefore = BoardRefresh.runs();
                BoardSpar.apply(member(level, "V486Pg5"), BoardSpar.ACT_UNPOST, "");
            } catch (Throwable t) {
                line("PAGE second removal " + t, false);
            }
        });
        later(5, () -> {
            GuiOpenPacket b = BoardRefresh.lastSent().get(pager.m_20148_());
            line("PAGE page 3 emptied (4 posts): the viewer clamps to the last page (page 2)", b != null
                    && "sparboard:1".equals(b.pageId()) && BoardRefresh.runs() > runsBefore, b == null ? "none"
                    : b.pageId());
            // Two removals in one tick: one refresh.
            runsBefore = BoardRefresh.runs();
            try {
                BoardSpar.apply(member(level, "V486Pg4"), BoardSpar.ACT_UNPOST, "");
                BoardSpar.apply(member(level, "V486Pg3"), BoardSpar.ACT_UNPOST, "");
            } catch (Throwable t) {
                line("PAGE double removal " + t, false);
            }
        });
        later(5, () -> {
            line("CHEAP two posts gone in one tick: one refresh, not two", BoardRefresh.runs() == runsBefore + 1,
                    "runs " + runsBefore + "->" + BoardRefresh.runs());
            // No removal, no refresh: a new post and a Looking-for change re-render nothing.
            runsBefore = BoardRefresh.runs();
            try {
                ServerPlayer n = member(level, "V486New");
                post(n);
                BoardSpar.apply(n, BoardSpar.ACT_WANT, "");
            } catch (Throwable t) {
                line("CHEAP new post " + t, false);
            }
        });
        later(40, () -> {
            line("CHEAP a new post and a Looking-for change (no post left the board): no refresh, across a pulse",
                    BoardRefresh.runs() == runsBefore, "runs " + runsBefore + "->" + BoardRefresh.runs());
            later(5, V486RoomsBoard::cleanup);
        });
    }

    // ------------------------------------------------------------------ cleanup

    private static void cleanup() {
        try {
            MinecraftServer server = player.m_20194_();
            posts().clear();
            for (ServerPlayer f : FAKES) {
                NavHistory.clear(f.m_20148_());
                BoardSpar.onLogout(f.m_20148_());
                online(server, f, false);
            }
            for (DojoStore.Dojo d : MADE) {
                DojoStore.get().dojos.remove(d.masterUuid);
            }
            SparStore s = SparStore.get();
            if (pupil != null) {
                s.bond(pupil.m_20148_()).mentorUuid = "";
                s.bond(pupil.m_20148_()).mentorName = "";
            }
            if (mine != null && savedUpgrades != null) {
                mine.upgrades.clear();
                mine.upgrades.putAll(savedUpgrades);
                mine.builtSignature = "";
            }
            DojoStore.get().markDirty();
            clearFx(player);
            note.accept("V486RB cleanup done");
        } catch (Throwable t) {
            line("CLEANUP " + t, false);
        }
    }
}
