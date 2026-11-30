package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import java.nio.charset.StandardCharsets;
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
 * LM 4.8.7 part B probe (test only): the spar first-hit grace. A friendly TP bout with no hit stays alive past the
 * 9 s mark that ended the Umaredzuki bout and ends about 15 s after accept (the grace set at the start is 15 s); a
 * hit landed early drops the rest of the grace to the 6 s one; after an exchange, a later lapse gets 6 s; drifting
 * apart before the first hit still ends on the 4 s distance grace. PU bouts (no grace at all) stay covered by
 * V486Challenge. No menus are touched.
 *
 * <p>Lines: {@code V487 GRACE <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V487Grace {
    private V487Grace() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer f1;
    private static final List<String> madeDojos = new ArrayList<>();
    private static GameType savedMode;
    private static boolean savedHud;
    private static BoardSpar.Bout bout;
    private static long boutAt;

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v487 grace step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V487 GRACE " + what + ": " + (ok ? "PASS" : "FAIL")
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
                UUID.nameUUIDFromBytes(("uiprobe487g:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        return p;
    }

    /** A dojo record only (no plot build): enough for "is in a dojo" to accept a post. */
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

    private static boolean ended(BoardSpar.Bout b) {
        return b == null || BoardSpar.boutOf(b.a) != b;
    }

    /** A 1-damage melee hit from {@code from} on {@code to} through the real damage path. */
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

    private static void place(ServerPlayer p, double x, double z) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        if (p == player) {
            DojoWorld.teleport(p, level, x, DojoWorld.FLOOR_Y + 1, z, 0f);
        } else {
            p.m_6034_(x, DojoWorld.FLOOR_Y + 1, z);
        }
    }

    private static long since() {
        return System.currentTimeMillis() - boutAt;
    }

    /** The player posts a friendly TP spar and f1 accepts; false (with a FAIL line) when no bout started. */
    private static boolean startBout(String area) {
        UUID me = player.m_20148_();
        BoardSpar.setDraft(me, false, 0);
        want(player, BoardSpar.Want.TP);
        BoardSpar.setDraft(f1.m_20148_(), false, 0);
        want(f1, BoardSpar.Want.TP);
        String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
        String acc = BoardSpar.apply(f1, BoardSpar.ACT_ACCEPT, me.toString());
        bout = BoardSpar.boutOf(me);
        boutAt = System.currentTimeMillis();
        if (bout == null) {
            line(area + " f1 accepts the player's friendly TP post", false, posted + " | " + acc);
            return false;
        }
        place(f1, bout.cx + 6, bout.cz);
        return true;
    }

    /** Polls once a second for {@code seconds}; then {@code after} gets the ms from accept to the end (or -1). */
    private static void watchEnd(int seconds, java.util.function.LongConsumer after) {
        final long[] endedAt = {-1L};
        for (int i = 1; i <= seconds; i++) {
            later(20, () -> {
                if (endedAt[0] < 0 && ended(bout)) {
                    endedAt[0] = since();
                }
            });
        }
        later(1, () -> after.accept(endedAt[0]));
    }

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        madeDojos.clear();
        List<String> st = SparringSystem.graceSelfTest();
        line("SELFTEST the grace pick (first-hit damage 15 s; later damage and movement 6 s; distance 4 s)",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        line("CONST first-hit 15 s, session 6 s, distance 4 s",
                SparringSystem.FIRST_HIT_GRACE_PERIOD_MS == 15_000L && SparringSystem.SESSION_GRACE_PERIOD_MS == 6000L
                        && SparringSystem.DISTANCE_GRACE_PERIOD_MS == 4000L,
                SparringSystem.FIRST_HIT_GRACE_PERIOD_MS + " / " + SparringSystem.SESSION_GRACE_PERIOD_MS + " / "
                        + SparringSystem.DISTANCE_GRACE_PERIOD_MS);
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            return;
        }
        later(10, V487Grace::noHit);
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
        f1 = fake(level, "V487Grace1");
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        if (DojoService.dojoOf(f1) == null) {
            paperDojo(f1, "V487 Paper Dojo");
        }
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(player));
        DojoPlacer.finishNow();
        note.accept("V487 GRACE SETUP mine=" + DojoService.dojoOf(player).name);
    }

    /** No hit at all: alive at 10 s (the Umaredzuki bout died at 9 s), grace 15 s from the start, ends about 15 s. */
    private static void noHit() {
        if (!startBout("NOHIT")) {
            cleanup();
            return;
        }
        final long[] graceLen = {-1L};
        later(20 * 2, () -> {
            SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
            graceLen[0] = ra.graceUntil - ra.startAt;
            line("NOHIT with no hit the damage grace that starts is the 15 s first-hit grace ('Recover within 15s')",
                    "both fighters must resume exchanging damage".equals(ra.graceReason)
                            && graceLen[0] >= 14_000L && graceLen[0] <= 15_500L,
                    "reason=" + ra.graceReason + " grace=" + graceLen[0] + " ms from the start");
        });
        later(20 * 8, () -> line("NOHIT still alive " + since() / 1000L + " s after accept (past the 9 s mark)",
                !ended(bout), "ended=" + ended(bout)));
        watchEnd(9, endedAt -> {
            line("NOHIT the bout ends about 15 s after accept", endedAt >= 13_500L && endedAt <= 17_500L,
                    "ended " + endedAt + " ms after accept");
            later(20 * 2, V487Grace::earlyHit);
        });
    }

    /** One hit at ~3 s (the match has started): the rest of the grace drops to 6 s, so the bout ends near 9 s. */
    private static void earlyHit() {
        if (!startBout("EARLY")) {
            cleanup();
            return;
        }
        final long[] hitAt = {-1L};
        later(20 * 3, () -> {
            tap(f1, player); // a hit on the real player (a fake player takes no hits through this path)
            hitAt[0] = since();
        });
        later(5, () -> {
            SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
            long left = ra.graceUntil - System.currentTimeMillis();
            line("EARLY after the first hit the grace left is the 6 s exchange grace, not the 15 s one",
                    "both fighters must resume exchanging damage".equals(ra.graceReason) && left > 0L && left <= 6000L,
                    "hit at " + hitAt[0] + " ms; grace left " + left + " ms; reason=" + ra.graceReason);
        });
        watchEnd(12, endedAt -> {
            long afterHit = endedAt - hitAt[0];
            line("EARLY the bout ends about 6 s after the first hit (well before 15 s)",
                    endedAt > 0 && afterHit >= 4_500L && afterHit <= 8_000L && endedAt < 13_000L,
                    "hit at " + hitAt[0] + " ms, ended " + endedAt + " ms after accept (" + afterHit + " ms after the hit)");
            later(20 * 2, V487Grace::exchange);
        });
    }

    /** f1 lands a hit at ~2 s (a fake fighter takes no hits here, so it is one-sided): the grace that runs is 6 s. */
    private static void exchange() {
        if (!startBout("EXCH")) {
            cleanup();
            return;
        }
        later(20 * 2, () -> {
            tap(f1, player);
        });
        final long[] graceSeen = {-1L};
        final String[] reasonSeen = {""};
        for (int i = 0; i < 20 * 20; i++) {
            later(1, () -> {
                if (graceSeen[0] >= 0 || ended(bout)) {
                    return;
                }
                SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
                if (ra.graceUntil > 0L && since() > 2_500L) {
                    graceSeen[0] = ra.graceUntil - System.currentTimeMillis();
                    reasonSeen[0] = ra.graceReason;
                }
            });
        }
        later(1, () -> {
            line("EXCH after hits have landed the damage grace is the 6 s one",
                    graceSeen[0] > 4_500L && graceSeen[0] <= 6000L,
                    "grace " + graceSeen[0] + " ms; reason=" + reasonSeen[0] + "; ended=" + ended(bout));
            later(20 * 8, () -> {
                line("EXCH the bout has ended on that 6 s grace", ended(bout), "ended=" + ended(bout));
                later(20 * 2, V487Grace::apart);
            });
        });
    }

    /** Drifting apart before the first hit still ends on the 4 s distance grace. */
    private static void apart() {
        if (!startBout("APART")) {
            cleanup();
            return;
        }
        final long[] apartAt = {-1L};
        later(10, () -> {
            place(player, bout.cx - 11, bout.cz - 11);
            place(f1, bout.cx + 11, bout.cz + 11);
            apartAt[0] = since();
        });
        later(20, () -> {
            SparPlayerRuntime ra = SparringSystem.runtime(bout.a);
            long left = ra.graceUntil - System.currentTimeMillis();
            line("APART drifting apart before the first hit starts the 4 s distance grace",
                    "fighters moved too far apart".equals(ra.graceReason) && left > 0L && left <= 4000L,
                    "reason=" + ra.graceReason + " left=" + left + " ms dist=" + String.format("%.1f", player.m_20270_(f1)));
        });
        watchEnd(8, endedAt -> {
            long after = endedAt - apartAt[0];
            line("APART the bout ends about 4 s after drifting apart", endedAt > 0 && after >= 3_000L && after <= 6_500L,
                    "apart at " + apartAt[0] + " ms, ended " + endedAt + " ms after accept");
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
            if (f1 != null) {
                BoardSpar.onLogout(f1.m_20148_());
                online(server, f1, false);
            }
            for (String id : madeDojos) {
                DojoStore.get().dojos.remove(id);
            }
            madeDojos.clear();
            DojoStore.get().markDirty();
            player.m_143403_(savedMode == null ? GameType.SURVIVAL : savedMode);
            LmHud.set(player, savedHud);
            note.accept("V487 GRACE CLEANUP done");
        } catch (Throwable t) {
            note.accept("V487 GRACE CLEANUP error " + t);
        }
    }
}
