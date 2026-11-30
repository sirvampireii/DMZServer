package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.Trophy;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.net.gui.NativeHudPacket;
import com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.5 parts E2, E3, E5, E6 probe (test only): the dojo HUD on existing elements.
 *
 * <ul>
 *   <li>TROPHY (E2): a new trophy is one dojo toast (WAR) on the HUD player, both wordings (trophy hall built or
 *       not), tapping opens Dojo &gt; Trophies; a disciple without the HUD gets the chat line; a non-member nothing.</li>
 *   <li>POINTS (E5): a grant toasts "+N Dojo Points - why" (COINS) on the master and the earning members; a grant cut
 *       by the daily cap shows what was granted; 0 granted shows nothing; close grants add up; a real counted board
 *       spar settles through BoardSpar and toasts hosted + training.</li>
 *   <li>GATE (E3): an unranked board bout shows "Ranked in N more spars" on the spar chip while gated; past the gate or
 *       in a ranked bout it is absent; the number follows the counted spars.</li>
 *   <li>MENTOR (E6): a mentor spar keeps a mentor-bond chip line for the whole session on both sides (the bonus on a
 *       ranked spar for the apprentice); a spar with someone else has none; the chip goes when the bout ends.</li>
 * </ul>
 * With a real client ({@link #FINAL}) the trophy toast, the points toast and the mentor chip are screenshotted.
 *
 * <p>Lines: {@code V485 HUD <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V485Hud {
    private V485Hud() {}

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static ServerPlayer pupil;
    private static ServerPlayer mate;
    private static DojoStore.Dojo mine;
    private static DojoStore.Dojo theirs;
    private static Map<String, Integer> savedUpgrades;
    private static Map<String, Integer> savedDaily;
    private static List<DojoStore.Trophy> savedTrophies;
    private static int savedPoints;
    private static int savedEarned;
    private static final Map<String, Integer> SAVED_GATE = new HashMap<>();

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V485 HUD " + what + ": " + pf(ok) + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    // ------------------------------------------------------------------ stand-ins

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
                UUID.nameUUIDFromBytes(("uiprobe485:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(p);
        return p;
    }

    // ------------------------------------------------------------------ capture readers

    private static List<NativeHudPacket> hud(List<LmHud.Sent> sent, ServerPlayer who, String element) {
        List<NativeHudPacket> out = new ArrayList<>();
        for (LmHud.Sent s : sent) {
            if (who != null && s.player().equals(who.m_20148_()) && s.packet().element().equals(element)) {
                out.add(s.packet());
            }
        }
        return out;
    }

    private static List<NativeHudPacket> shown(List<LmHud.Sent> sent, ServerPlayer who, String element) {
        List<NativeHudPacket> out = new ArrayList<>();
        for (NativeHudPacket p : hud(sent, who, element)) {
            if (p.show()) {
                out.add(p);
            }
        }
        return out;
    }

    private static String text(NativeHudPacket p) {
        StringBuilder b = new StringBuilder();
        for (String l : p.lines()) {
            if (b.length() > 0) {
                b.append(' ');
            }
            b.append(UltraStyle.plain(l));
        }
        return b.toString();
    }

    private static String texts(List<NativeHudPacket> ps) {
        List<String> out = new ArrayList<>();
        for (NativeHudPacket p : ps) {
            out.add(text(p));
        }
        return String.join(" || ", out);
    }

    private static List<String> chat(List<LmHud.Vanilla> v, ServerPlayer who) {
        List<String> out = new ArrayList<>();
        for (LmHud.Vanilla x : v) {
            if (who != null && x.player().equals(who.m_20148_())) {
                out.add(UltraStyle.plain(x.text()));
            }
        }
        return out;
    }

    private static boolean anyContains(List<String> l, String s) {
        for (String x : l) {
            if (x.contains(s)) {
                return true;
            }
        }
        return false;
    }

    private static boolean nothingFor(LmHud.Both b, ServerPlayer who, String needle) {
        return !anyContains(chat(b.vanilla(), who), needle) && !texts(hud(b.hud(), who, LmHud.WAR)).contains(needle)
                && !texts(hud(b.hud(), who, LmHud.COINS)).contains(needle);
    }

    // ------------------------------------------------------------------ setup / restore

    private static boolean setup(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        MinecraftServer server = p.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            line("SETUP the dojo world is loaded", false, "");
            return false;
        }
        try {
            pupil = fake(level, "V485Pupil");
            mate = fake(level, "V485Mate");
        } catch (Exception e) {
            line("SETUP stand-ins", false, e.toString());
            return false;
        }
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
        }
        mine = DojoService.dojoOf(player);
        // The pupil is the player's disciple (a mentor bond): a member of the player's dojo.
        SparStore s = SparStore.get();
        s.bond(pupil.m_20148_()).mentorUuid = player.m_20148_().toString();
        s.bond(pupil.m_20148_()).mentorName = player.m_7755_().getString();
        s.bond(player.m_20148_()).addApprentice(pupil.m_20148_().toString(), "V485Pupil");
        if (DojoService.dojoOf(mate) == null) {
            DojoService.found(mate, "V485 Mate Dojo", "KI", "", List.of());
        }
        theirs = DojoService.dojoOf(mate);
        if (mine == null || theirs == null || mine == theirs || DojoService.dojoOf(pupil) != mine) {
            line("SETUP the player's dojo with a disciple, and another dojo", false, "mine=" + mine + " theirs=" + theirs
                    + " pupil's=" + DojoService.dojoOf(pupil));
            return false;
        }
        savedUpgrades = new HashMap<>(mine.upgrades);
        savedDaily = new LinkedHashMap<>(mine.daily);
        savedTrophies = mine.trophies == null ? null : new ArrayList<>(mine.trophies);
        savedPoints = mine.points;
        savedEarned = mine.pointsEarnedTotal;
        DojoStore store = DojoStore.get();
        for (ServerPlayer x : new ServerPlayer[] {player, pupil, mate}) {
            SAVED_GATE.put(x.m_20148_().toString(), store.player(x.m_20148_().toString(), x.m_7755_().getString())
                    .unrankedSpars);
        }
        LmHud.set(player, true);
        note.accept("V485 HUD SETUP hud=" + LmHud.active(player) + " mine=" + mine.name + " theirs=" + theirs.name
                + " disciples=" + DojoService.disciples(mine).size());
        return true;
    }

    private static void restore() {
        try {
            MinecraftServer server = player.m_20194_();
            for (String id : new String[] {player.m_20148_().toString(), pupil.m_20148_().toString(),
                    mate.m_20148_().toString()}) {
                if (BoardSpar.inBout(UUID.fromString(id))) {
                    endBout(BoardSpar.boutOf(UUID.fromString(id)), null, "FORFEIT");
                }
            }
            if (mine != null && savedUpgrades != null) {
                mine.upgrades.clear();
                mine.upgrades.putAll(savedUpgrades);
                mine.daily.clear();
                mine.daily.putAll(savedDaily);
                mine.trophies = savedTrophies == null ? null : new ArrayList<>(savedTrophies);
                mine.points = savedPoints;
                mine.pointsEarnedTotal = savedEarned;
                mine.builtSignature = "";
            }
            DojoStore store = DojoStore.get();
            for (Map.Entry<String, Integer> e : SAVED_GATE.entrySet()) {
                store.player(e.getKey(), "").unrankedSpars = e.getValue();
            }
            store.markDirty();
            SparStore.get().bond(player.m_20148_()).removeApprenticeUuid(pupil.m_20148_().toString());
            SparStore.get().bond(pupil.m_20148_()).mentorUuid = "";
            clearMerge();
            online(server, pupil, false);
            online(server, mate, false);
            if (DojoWorld.inDojoWorld(player)) {
                DojoWorld.returnPlayer(player);
            }
            note.accept("V485 HUD restored");
        } catch (Throwable t) {
            line("CLEANUP " + t, false, "");
        }
    }

    // ------------------------------------------------------------------ helpers for the checks

    private static void clearMerge() {
        try {
            java.lang.reflect.Field f = DojoService.class.getDeclaredField("POINTS_TOAST");
            f.setAccessible(true);
            ((Map<?, ?>) f.get(null)).clear();
        } catch (ReflectiveOperationException e) {
            note.accept("V485 HUD points merge map not reachable: " + e);
        }
    }

    private static String dayKey(DojoCatalog.Earn e) {
        return "pts:" + e.name() + "|" + (System.currentTimeMillis() / DojoService.DAY_MS);
    }

    private static void freshDay(DojoCatalog.Earn... kinds) {
        for (DojoCatalog.Earn e : kinds) {
            mine.daily.remove(dayKey(e));
        }
        clearMerge();
    }

    /** Player posts, {@code who} accepts: a bout in the player's own dojo. */
    private static BoardSpar.Bout bout(ServerPlayer who, boolean ranked, List<LmHud.Sent> sink) {
        DojoWorld.ensureBuilt(player.m_20194_(), mine);
        DojoPlacer.finishNow();
        BoardSpar.setDraft(player.m_20148_(), ranked, 0);
        String[] r = new String[2];
        sink.addAll(LmHud.capture(() -> {
            r[0] = BoardSpar.apply(player, "board_post", "");
            r[1] = BoardSpar.apply(who, "board_accept", player.m_20148_().toString());
        }));
        BoardSpar.Bout b = BoardSpar.boutOf(player.m_20148_());
        if (b != null) {
            who.m_6034_(b.cx + 6, DojoWorld.FLOOR_Y + 1, b.cz);
        }
        note.accept("V485 HUD bout " + (ranked ? "ranked" : "friendly") + " with " + who.m_7755_().getString()
                + ": post=" + r[0] + " accept=" + r[1]);
        return b;
    }

    private static void endBout(BoardSpar.Bout b, UUID winner, String how) throws Exception {
        if (b == null) {
            return;
        }
        java.lang.reflect.Method m = BoardSpar.class.getDeclaredMethod("end", BoardSpar.Bout.class, UUID.class,
                String.class);
        m.setAccessible(true);
        m.invoke(null, b, winner, how);
    }

    private static String chip(SparPlayerRuntime rt, long now) {
        return UltraStyle.plain(String.join(" | ", SparringSystem.sparChipLines(rt, now)));
    }

    private static void setGate(ServerPlayer p, int n) {
        DojoStore.get().player(p.m_20148_().toString(), p.m_7755_().getString()).unrankedSpars = n;
    }

    // ------------------------------------------------------------------ the checks

    public static void run(ServerPlayer p, Consumer<String> out) {
        if (!setup(p, out)) {
            return;
        }
        try {
            trophy();
        } catch (Throwable t) {
            line("TROPHY error " + t, false, "");
        }
        try {
            points();
        } catch (Throwable t) {
            line("POINTS error " + t, false, "");
        }
        try {
            boutChecks();
        } catch (Throwable t) {
            line("GATE/MENTOR error " + t, false, "");
        }
        restore();
    }

    private static LmHud.Both award(int trophyTier) {
        mine.upgrades.put(DojoCatalog.TROPHY, trophyTier);
        if (mine.trophies != null) {
            mine.trophies.removeIf(t -> Trophy.FIRST_BLOOD.id.equals(t.id));
        }
        return LmHud.captureBoth(() -> DojoTrophies.award(player.m_20194_(), mine, Trophy.FIRST_BLOOD));
    }

    private static void trophy() {
        String earned = "earned the " + Trophy.FIRST_BLOOD.label + " trophy.";
        String unbuilt = "Build the trophy hall to put it on display.";
        String built = "It now stands in your trophy hall.";
        LmHud.Both a = award(0);
        List<NativeHudPacket> w = shown(a.hud(), player, LmHud.WAR);
        String wt = texts(w);
        line("TROPHY no trophy hall: the HUD player gets one dojo toast with the chat's words (" + unbuilt + ")",
                w.size() == 1 && wt.contains(mine.name + " " + earned) && wt.contains(unbuilt)
                        && !anyContains(chat(a.vanilla(), player), earned), wt);
        line("TROPHY the toast opens Dojo > Trophies, drains like the other dojo toasts",
                w.size() == 1 && DojoTrophies.TROPHIES_ACTION.equals(w.get(0).action())
                        && "go:dojo|dojo_trophies".equals(w.get(0).action())
                        && w.get(0).durationMs() == LmHud.WAR_TOAST_MS, w.isEmpty() ? "none" : w.get(0).action());
        List<String> pc = chat(a.vanilla(), pupil);
        line("TROPHY an online disciple without the HUD gets the same line in chat", anyContains(pc, earned)
                && anyContains(pc, unbuilt) && hud(a.hud(), pupil, LmHud.WAR).isEmpty(), String.join(" / ", pc));
        line("TROPHY a player outside the dojo gets nothing", nothingFor(a, mate, earned), "");
        LmHud.Both b = award(1);
        List<NativeHudPacket> w2 = shown(b.hud(), player, LmHud.WAR);
        String wt2 = texts(w2);
        line("TROPHY trophy hall built: the toast reads \"" + built + "\"", w2.size() == 1 && wt2.contains(earned)
                && wt2.contains(built) && !wt2.contains(unbuilt), wt2);
        LmHud.Both again = LmHud.captureBoth(() -> DojoTrophies.award(player.m_20194_(), mine, Trophy.FIRST_BLOOD));
        line("TROPHY re-earning a trophy sends no toast", shown(again.hud(), player, LmHud.WAR).isEmpty()
                && chat(again.vanilla(), pupil).isEmpty(), "");
    }

    private static LmHud.Both earn(DojoCatalog.Earn e, String reason, int[] grant, UUID... earners) {
        return LmHud.captureBoth(() -> grant[0] = DojoService.earn(mine, e, reason, earners));
    }

    private static void points() {
        UUID pu = pupil.m_20148_();
        UUID ma = mate.m_20148_();
        int[] g = new int[1];
        // a) a full grant
        freshDay(DojoCatalog.Earn.HOST);
        int before = mine.points;
        LmHud.Both a = earn(DojoCatalog.Earn.HOST, "hosted a spar", g, pu, ma);
        List<NativeHudPacket> c = shown(a.hud(), player, LmHud.COINS);
        String want = "+" + DojoCatalog.Earn.HOST.points + " Dojo Points — hosted a spar";
        line("POINTS a hosted spar: the master's coins toast reads \"" + want + "\" (the grant)", g[0]
                == DojoCatalog.Earn.HOST.points && mine.points - before == g[0] && c.size() == 1
                && want.equals(text(c.get(0))), texts(c));
        line("POINTS the toast is the currency colour, drains, opens Dojo Home", c.size() == 1
                && LmHud.ACCENT_CURRENCY.equals(c.get(0).accent()) && "go:dojo|home".equals(c.get(0).action())
                && c.get(0).durationMs() == LmHud.WAR_TOAST_MS, c.isEmpty() ? "" : c.get(0).accent());
        line("POINTS the earning disciple (no HUD) gets the same line in chat; the master gets no chat",
                anyContains(chat(a.vanilla(), pupil), want) && chat(a.vanilla(), player).isEmpty(),
                String.join(" / ", chat(a.vanilla(), pupil)));
        line("POINTS a fighter from another dojo sees nothing for this dojo's points", nothingFor(a, mate, "Dojo Point"),
                "");
        // b) daily cap reached: 0 granted, nothing shown
        mine.daily.put(dayKey(DojoCatalog.Earn.HOST), DojoCatalog.Earn.HOST.dailyCap);
        clearMerge();
        LmHud.Both b = earn(DojoCatalog.Earn.HOST, "hosted a spar", g, pu);
        line("POINTS daily cap reached: 0 granted, no toast and no chat for anyone", g[0] == 0
                && hud(b.hud(), player, LmHud.COINS).isEmpty() && b.vanilla().isEmpty(), "grant=" + g[0]);
        // c) one point left under the cap: the toast shows what was granted
        mine.daily.put(dayKey(DojoCatalog.Earn.HOST), DojoCatalog.Earn.HOST.dailyCap - 1);
        clearMerge();
        LmHud.Both cc = earn(DojoCatalog.Earn.HOST, "hosted a spar", g, pu);
        List<NativeHudPacket> c1 = shown(cc.hud(), player, LmHud.COINS);
        line("POINTS one point left under the cap: \"+1 Dojo Point — hosted a spar\" (what was granted)",
                g[0] == 1 && c1.size() == 1 && "+1 Dojo Point — hosted a spar".equals(text(c1.get(0))), texts(c1));
        // d) two grants at once add up into one toast; chat keeps each line
        freshDay(DojoCatalog.Earn.HOST, DojoCatalog.Earn.TRAINING);
        LmHud.Both d = LmHud.captureBoth(() -> {
            DojoService.earn(mine, DojoCatalog.Earn.HOST, "hosted a spar", pu);
            DojoService.earn(mine, DojoCatalog.Earn.TRAINING, "training with a disciple", pu);
        });
        List<NativeHudPacket> cd = shown(d.hud(), player, LmHud.COINS);
        int sum = DojoCatalog.Earn.HOST.points + DojoCatalog.Earn.TRAINING.points;
        String merged = "+" + sum + " Dojo Points — hosted a spar, training with a disciple";
        line("POINTS hosted + training at once: the last toast adds up (\"" + merged + "\")", cd.size() == 2
                && merged.equals(text(cd.get(1))) && cd.get(1).lines().size() <= NativeHudPacket.MAX_LINES, texts(cd));
        line("POINTS the disciple's chat keeps each grant on its own line", chat(d.vanilla(), pupil).size() == 2, String
                .join(" / ", chat(d.vanilla(), pupil)));
        // e) war reasons
        freshDay(DojoCatalog.Earn.WAR_WIN, DojoCatalog.Earn.WAR_BOUT, DojoCatalog.Earn.MILESTONE);
        LmHud.Both ww = earn(DojoCatalog.Earn.WAR_WIN, "war win", g, pu, ma);
        String ws = "+" + DojoCatalog.Earn.WAR_WIN.points + " Dojo Points — war win";
        line("POINTS a war win: \"" + ws + "\" on the master, the disciple fighter in chat, not the other side",
                texts(shown(ww.hud(), player, LmHud.COINS)).equals(ws) && anyContains(chat(ww.vanilla(), pupil), ws)
                        && nothingFor(ww, mate, "Dojo Point"), texts(shown(ww.hud(), player, LmHud.COINS)));
        clearMerge();
        LmHud.Both wb = earn(DojoCatalog.Earn.WAR_BOUT, "war bout win", g, ma);
        String bs = "+" + DojoCatalog.Earn.WAR_BOUT.points + " Dojo Points — war bout win";
        line("POINTS a war bout won by the master: \"" + bs + "\"; a non-member earner is never told",
                texts(shown(wb.hud(), player, LmHud.COINS)).equals(bs) && nothingFor(wb, mate, "Dojo Point")
                        && nothingFor(wb, pupil, "Dojo Point"), texts(shown(wb.hud(), player, LmHud.COINS)));
        clearMerge();
        LmHud.Both ms = earn(DojoCatalog.Earn.MILESTONE, "a disciple's first war bout", g, pu);
        String mss = "+" + DojoCatalog.Earn.MILESTONE.points + " Dojo Points — a disciple's first war bout";
        line("POINTS a disciple milestone: \"" + mss + "\" (master toast, disciple chat)",
                texts(shown(ms.hud(), player, LmHud.COINS)).equals(mss) && anyContains(chat(ms.vanilla(), pupil), mss),
                texts(shown(ms.hud(), player, LmHud.COINS)));
        // f) a dojo with no online member: no one to tell, no error
        clearMerge();
        LmHud.Both none = LmHud.captureBoth(() -> DojoService.earn(theirs, DojoCatalog.Earn.WAR_BOUT, "war bout win"));
        line("POINTS the other dojo's grant reaches only its own master (the player sees nothing)",
                nothingFor(none, player, "Dojo Point") && nothingFor(none, pupil, "Dojo Point"), "");
    }

    private static void boutChecks() throws Exception {
        long now = System.currentTimeMillis();
        // ---- mentor spar, friendly, both gated 3 short of the gate (2 of 5 in 4.8.5; 0 of 3 since 4.8.6)
        final int startGate = DojoCatalog.RANKED_GATE - 3;
        setGate(player, startGate);
        setGate(pupil, startGate);
        List<LmHud.Sent> start = new ArrayList<>();
        BoardSpar.Bout b = bout(pupil, false, start);
        if (b == null) {
            line("GATE/MENTOR a friendly bout with the disciple starts", false, "");
            return;
        }
        List<NativeHudPacket> sp = shown(start, player, LmHud.SPAR);
        String last = sp.isEmpty() ? "" : text(sp.get(sp.size() - 1));
        line("GATE friendly bout, 3 short of the gate: the spar chip reads \"Ranked in 3 more spars\" at bout start",
                last.contains("Ranked in 3 more spars"), texts(sp));
        line("MENTOR the master's chip carries the mentor-bond line at bout start",
                last.contains("Mentor spar · training your apprentice"), last);
        SparPlayerRuntime rp = SparringSystem.runtime(player.m_20148_());
        SparPlayerRuntime ru = SparringSystem.runtime(pupil.m_20148_());
        String later = chip(rp, now + 10L * 60_000L);
        line("MENTOR the line stays for the session (still there 10 minutes in, unlike the 6 s start tip)",
                later.contains("Mentor spar") && later.contains("Ranked in 3 more spars"), later);
        String uc = chip(ru, now);
        line("MENTOR the apprentice's chip: \"Mentor spar · training with your mentor\" (friendly spars pay no TP)",
                uc.contains("Mentor spar · training with your mentor") && uc.contains("Ranked in 3 more spars"), uc);
        // Make it a counted spar and settle it through the real board path.
        b.startAt = System.currentTimeMillis() - DojoCatalog.MIN_FIGHT_MS - 5_000L;
        rp.sessionDmg = 50;
        ru.sessionDmg = 50;
        freshDay(DojoCatalog.Earn.HOST, DojoCatalog.Earn.TRAINING);
        int pts = mine.points;
        BoardSpar.Bout fb = b;
        List<LmHud.Sent> end = LmHud.capture(() -> {
            try {
                endBout(fb, player.m_20148_(), "KO");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        int got = mine.points - pts;
        List<NativeHudPacket> ce = shown(end, player, LmHud.COINS);
        String lastCoins = ce.isEmpty() ? "" : text(ce.get(ce.size() - 1));
        line("POINTS a counted board spar in the own arena with a disciple: the settle toasts \"+" + got
                + " Dojo Points — hosted a spar, training with a disciple\"", got > 0 && lastCoins.equals("+" + got
                + " Dojo Points — hosted a spar, training with a disciple"), "points+" + got + " " + texts(ce));
        line("MENTOR/GATE the chip goes when the bout ends", !LmHud.showing(player, LmHud.SPAR)
                && !hud(end, player, LmHud.SPAR).isEmpty(), "");
        int gate = BoardSpar.unranked(player.m_20148_());
        // ---- next friendly bout: the number follows the counted spar
        List<LmHud.Sent> s2 = new ArrayList<>();
        BoardSpar.Bout b2 = bout(pupil, false, s2);
        String t2 = texts(shown(s2, player, LmHud.SPAR));
        line("GATE after one more counted spar the chip reads \"Ranked in 2 more spars\"", gate == startGate + 1
                && t2.contains("Ranked in 2 more spars"), "unranked=" + gate + " " + t2);
        BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
        line("GATE a forfeit ends the bout (setup for the next check)", !BoardSpar.inBout(player.m_20148_())
                && b2 != null, "");
        // ---- past the gate, a spar with someone outside the bond: no gate line, no mentor line
        setGate(player, DojoCatalog.RANKED_GATE);
        setGate(mate, DojoCatalog.RANKED_GATE);
        List<LmHud.Sent> s3 = new ArrayList<>();
        BoardSpar.Bout b3 = bout(mate, false, s3);
        SparPlayerRuntime r3 = SparringSystem.runtime(player.m_20148_());
        String c3 = chip(r3, System.currentTimeMillis()) + " " + texts(shown(s3, player, LmHud.SPAR));
        line("GATE past the gate (at the constant): no \"Ranked in\" line in a friendly bout", b3 != null
                && !c3.contains("Ranked in"), c3);
        line("MENTOR not a mentor spar: no mentor-bond line", b3 != null && !c3.contains("Mentor spar")
                && r3.bondLine.isEmpty(), c3);
        BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
        // ---- ranked mentor spar: no gate line; the apprentice reads the bonus
        setGate(pupil, DojoCatalog.RANKED_GATE);
        List<LmHud.Sent> s4 = new ArrayList<>();
        BoardSpar.Bout b4 = bout(pupil, true, s4);
        String c4 = texts(shown(s4, player, LmHud.SPAR));
        String u4 = chip(SparringSystem.runtime(pupil.m_20148_()), System.currentTimeMillis());
        line("GATE a ranked bout never shows the gate line", b4 != null && b4.ranked && !c4.contains("Ranked in")
                && !u4.contains("Ranked in"), c4);
        line("MENTOR ranked mentor spar: the apprentice reads \"Mentor spar · +18% TP\", the master the bond line",
                b4 != null && u4.contains("Mentor spar · +18% TP") && c4.contains("training your apprentice"),
                u4 + " / " + c4);
        BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
        // ---- a full chip never drops the moment-to-moment lines for the session lines
        SparPlayerRuntime full = new SparPlayerRuntime();
        long n = System.currentTimeMillis();
        full.active = true;
        full.perfectSeenAt = n;
        full.combo = 5;
        full.graceUntil = n + 6_000L;
        full.graceReason = "keep trading";
        full.bondLine = UltraStyle.AQUA + "Mentor spar";
        full.rankedGateLeft = 2;
        List<String> fl = SparringSystem.sparChipLines(full, n);
        line("MENTOR/GATE the chip holds 4 lines: Perfect, combo and recover first, then the mentor line",
                fl.size() == NativeHudPacket.MAX_LINES && UltraStyle.plain(fl.get(3)).equals("Mentor spar"),
                UltraStyle.plain(String.join(" | ", fl)));
    }

    // ------------------------------------------------------------------ real-client screenshots

    /** The FINAL script for -Duiprobe.only=v485hud with a real client: the toasts and the chip on screen. */
    static final String[][] FINAL = {
        // "uihidegui on" switches the client to 1920x1080 at GUI 3 (full-HD shots); "off" shows the GUI again there.
        {"hud485", "prep"}, {"say", "uihidegui on"}, {"wait", "20"}, {"say", "uihidegui off"}, {"wait", "40"},
        {"hud485", "trophy"}, {"wait", "10"}, {"say", "uirecordhud v485-trophy"}, {"wait", "60"},
        {"hud485", "points"}, {"wait", "10"}, {"say", "uirecordhud v485-points"}, {"wait", "60"},
        // The spar chip sits in the bottom row and waits while toast cards fill the right side (a small window at
        // GUI 2), and a stand-in partner idles the session out in ~10 s, so the shot clears the earlier toasts
        // (test only) and is taken 1 s into the bout.
        {"hud485", "mentor"}, {"wait", "20"}, {"hud485", "chipcheck"}, {"say", "uirecordhud v485-mentor-gate"},
        {"wait", "60"},
        {"hud485", "cleanup"}, {"wait", "40"}, {"say", "uiquit"},
    };

    /** One FINAL "hud485" step on the probe player. */
    static void step(ServerPlayer p, String arg, Consumer<String> out) {
        try {
            switch (arg) {
                case "prep" -> {
                    if (setup(p, out)) {
                        player.m_150110_().f_35934_ = true;
                        player.m_6885_();
                        note.accept("V485 HUD SHOT prep done");
                    }
                }
                case "trophy" -> {
                    award(0);
                    note.accept("V485 HUD SHOT trophy toast up");
                }
                case "points" -> {
                    freshDay(DojoCatalog.Earn.HOST, DojoCatalog.Earn.TRAINING);
                    DojoService.earn(mine, DojoCatalog.Earn.HOST, "hosted a spar", pupil.m_20148_());
                    DojoService.earn(mine, DojoCatalog.Earn.TRAINING, "training with a disciple", pupil.m_20148_());
                    note.accept("V485 HUD SHOT points toast up");
                }
                case "mentor" -> {
                    setGate(player, 2);
                    setGate(pupil, 2);
                    BoardSpar.Bout b = bout(pupil, false, new ArrayList<>());
                    for (String e : new String[] {LmHud.WAR, LmHud.TP, LmHud.COINS}) {
                        LmHud.hide(player, e);
                    }
                    note.accept("V485 HUD SHOT mentor bout " + (b == null ? "did not start" : "on") + " chip="
                            + chip(SparringSystem.runtime(player.m_20148_()), System.currentTimeMillis()));
                }
                case "chipcheck" -> note.accept("V485 HUD SHOT 1 s into the mentor bout: in bout="
                        + BoardSpar.inBout(player.m_20148_()) + " chip showing=" + LmHud.showing(player, LmHud.SPAR)
                        + " chip=" + chip(SparringSystem.runtime(player.m_20148_()), System.currentTimeMillis()));
                case "cleanup" -> {
                    if (player != null) {
                        restore();
                    }
                }
                default -> { }
            }
        } catch (Throwable t) {
            out.accept("V485 HUD SHOT " + arg + " ERROR: FAIL | " + t);
        }
    }

    /** The client's "uihudrec v485-..." answer: the element each shot is about was drawn. */
    static void clientReport(String tag, String drawn, String layout, Consumer<String> out) {
        String want = switch (tag) {
            case "v485-trophy" -> "war";
            case "v485-points" -> "coins";
            case "v485-mentor-gate" -> "spar";
            default -> "";
        };
        List<String> got = List.of(drawn.isEmpty() ? new String[0] : drawn.split(","));
        out.accept("V485 HUD CLIENT " + tag + " drew " + (drawn.isEmpty() ? "nothing" : drawn) + ", wants " + want
                + ": " + pf(!want.isEmpty() && got.contains(want)) + " | " + layout);
        if (!layout.isEmpty()) {
            out.accept("V485 HUD CLIENT " + tag + " layout on screen, no overlaps: " + pf(layout.startsWith("ok"))
                    + " | " + layout);
        }
    }
}
