package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.dojo.PracticeSpar;
import com.dbzlegacy.adaptivedifficulty.goals.WeeklyGoals;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.PracticeSparScreen;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.8 part A probe (test only): practice spars against a shadow dummy. Sparring Home's Practice spar button and
 * friendly spar count line, the practice page's strength picker (25 / 50 / 75 / 100), the shadow's stats at each share,
 * a counted bout (real 60 s, damage both ways, the shadow's own fight-back measured), bouts that don't count (an early
 * KO, no damage at all), no TP / PU points / weekly spar win from a practice, a mix of practice and board bouts to 3
 * unlocking ranked, practice still open after that, the shadow gone after every end, and the pages within the 300 px
 * height budget (kept for the GUI 3 and 4 screenshots).
 *
 * <p>Lines: {@code V488 PRACTICE <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V488Practice {
    private V488Practice() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static BiConsumer<String, List<GuiOpenPacket>> keep;
    private static ServerPlayer f1;
    private static final List<String> madeDojos = new ArrayList<>();
    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();
    private static GameType savedMode;
    private static boolean savedHud;
    private static int savedUnranked;
    private static final double[] HP = new double[4];
    private static final double[] MELEE = new double[4];
    private static final int[] BP = new int[4];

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
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v488 practice step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V488 PRACTICE " + what + ": " + (ok ? "PASS" : "FAIL")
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

    private static ServerPlayer fake(ServerLevel level, String name) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe488p:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(level, gp);
        online(level.m_7654_(), p, true);
        return p;
    }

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

    private static List<GuiOpenPacket> seen(List<GuiOpenPacket> got) {
        if (got != null) {
            SEEN.addAll(got);
        }
        return got;
    }

    private static GuiOpenPacket open(String screen, String page) {
        return last(seen(UltraScreenSpec.captureSends(() -> UltraGui.open(player, screen, page))));
    }

    private static GuiOpenPacket click(String screen, String page, String actionId) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        return last(seen(UltraScreenSpec.captureSends(
                () -> UltraGuiActions.dispatch(player, screen, actionId, args.toString()))));
    }

    private static GuiOpenPacket shot(String tag, GuiOpenPacket g) {
        if (g != null && keep != null) {
            keep.accept("v488practice " + tag, List.of(g));
        }
        return g;
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static String page(GuiOpenPacket p) {
        return p == null ? "none" : p.screenId() + "|" + p.pageId();
    }

    private static List<String> lines(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
            out.add(el.isJsonPrimitive() ? el.getAsString().replaceAll("§.", "").trim() : "");
        }
        return out;
    }

    private static String text(GuiOpenPacket p) {
        return p == null ? "" : (buttons(p) + " " + String.join(" ", lines(p))).replace("\\u0027", "'");
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return text(p).contains(t);
    }

    private static JsonObject find(GuiOpenPacket p, String actionId) {
        if (p == null) {
            return null;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            if (actionId.equals(bare(b.has("id") ? b.get("id").getAsString() : ""))) {
                return b;
            }
        }
        return null;
    }

    private static String label(JsonObject b) {
        return b == null || !b.has("label") ? "" : b.get("label").getAsString().replaceAll("§.", "");
    }

    private static String buttons(GuiOpenPacket p) {
        StringBuilder sb = new StringBuilder();
        if (p == null) {
            return "";
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            sb.append('[').append(bare(b.has("id") ? b.get("id").getAsString() : "")).append('=').append(label(b))
                    .append(']');
        }
        return sb.toString();
    }

    /** The y of each button with one of these ids (one row = one y). */
    private static List<Integer> ys(GuiOpenPacket p, List<String> ids) {
        List<Integer> out = new ArrayList<>();
        for (String id : ids) {
            JsonObject b = find(p, id);
            out.add(b != null && b.has("y") ? b.get("y").getAsInt() : -1);
        }
        return out;
    }

    private static int minW(GuiOpenPacket p, List<String> ids) {
        int w = Integer.MAX_VALUE;
        for (String id : ids) {
            JsonObject b = find(p, id);
            w = Math.min(w, b != null && b.has("w") ? b.get("w").getAsInt() : -1);
        }
        return w;
    }

    private static String bare(String id) {
        if (id.startsWith("@")) {
            int c = id.indexOf(':');
            return c > 0 ? id.substring(c + 1) : id;
        }
        return id;
    }

    private static double tp(ServerPlayer p) {
        return DmzProgression.stats(p).getResources().getTrainingPointsExact();
    }

    private static long puPoints(ServerPlayer p) {
        long sum = 0;
        for (int i = 1; i <= 30; i++) {
            sum += ProgressionData.storedGetLong(p, "potentialunlock_points_to_level_" + i, 0L);
        }
        return sum;
    }

    private static int unranked() {
        return BoardSpar.unranked(player.m_20148_());
    }

    private static void setUnranked(int n) {
        DojoStore.get().player(player.m_20148_().toString(), player.m_7755_().getString()).unrankedSpars = n;
        DojoStore.get().markDirty();
    }

    private static PracticeSpar.Practice pr() {
        return PracticeSpar.practice(player.m_20148_());
    }

    private static LivingEntity dummy(PracticeSpar.Practice pr) {
        LivingEntity d = pr == null ? null : pr.dummyRef;
        return d != null && !d.m_213877_() && d.m_6084_() ? d : null;
    }

    /** True when no entity with the practice tag is left in the dojo world (the shadow is gone). */
    private static boolean noShadowLeft(UUID dummyId) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        if (level == null) {
            return false;
        }
        Entity e = dummyId == null ? null : level.m_8791_(dummyId);
        if (e != null && e.m_6084_() && !e.m_213877_()) {
            return false;
        }
        for (Entity x : level.m_8583_()) {
            if (com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.flag(x, PracticeSpar.TAG) && x.m_6084_()) {
                return false;
            }
        }
        return true;
    }

    /** A melee-style hit through the real damage path. */
    private static void hit(LivingEntity from, LivingEntity to, float amount) {
        if (to instanceof ServerPlayer sp) {
            sp.m_150110_().f_35934_ = false;
        }
        to.f_19802_ = 0;
        to.m_6469_(from.m_269291_().m_269333_(from), amount);
        to.m_20334_(0.0, 0.0, 0.0);
        to.f_19864_ = true;
    }

    private static String start(int share) {
        click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_SHARE + ":" + share);
        GuiOpenPacket g = click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_START);
        return text(g);
    }

    // ------------------------------------------------------------------ run

    public static void run(ServerPlayer p, Consumer<String> out, BiConsumer<String, List<GuiOpenPacket>> k) {
        player = p;
        note = out;
        keep = k;
        STEPS.clear();
        now = 0;
        madeDojos.clear();
        SEEN.clear();
        List<String> st = PracticeSparScreen.selfTest();
        line("SELFTEST picker, counted rule, no-payout settlement, Home button (PracticeSparScreen.selfTest)",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            return;
        }
        menus();
        later(5, V488Practice::shares);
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
        SparringTutorial.markDone(player);
        f1 = fake(level, "V488Prac1");
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        if (DojoService.dojoOf(f1) == null) {
            paperDojo(f1, "V488 Paper Dojo");
        }
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(player));
        DojoPlacer.finishNow();
        savedUnranked = unranked();
        setUnranked(0);
        note.accept("V488 PRACTICE SETUP mine=" + DojoService.dojoOf(player).name + " unranked was " + savedUnranked);
    }

    /** Sparring Home, the practice page, the picker; the guide's step 2. */
    private static void menus() {
        GuiOpenPacket home = shot("home", open("spar", "main"));
        // 4.8.11 (Addendum 7): Practice spar is the Spar Board's button only; Sparring Home has none.
        GuiOpenPacket board = shot("board", open("spar", "sparboard"));
        JsonObject btn = find(board, "page:" + PracticeSparScreen.PAGE);
        line("HOME the Spar Board has a Practice spar button (80 px or wider); Sparring Home has none",
                btn != null && "Practice spar".equals(label(btn)) && btn.get("w").getAsInt() >= 80
                        && find(home, "page:" + PracticeSparScreen.PAGE) == null,
                page(board) + " " + buttons(board) + " | " + buttons(home));
        line("HOME Sparring Home shows the friendly spar count line", has(home, "Friendly spars 0 of 3 for ranked"),
                String.join(" / ", lines(home)));
        GuiOpenPacket pg = shot("page", click("spar", "main", "page:" + PracticeSparScreen.PAGE));
        List<String> ids = PracticeSparScreen.shareActions();
        List<Integer> y = ys(pg, ids);
        boolean oneRow = y.stream().distinct().count() == 1 && y.get(0) >= 0;
        line("PAGE the practice page opens with the four strength buttons 25 / 50 / 75 / 100% on one row, each 80 px+",
                PracticeSparScreen.PAGE.equals(pg == null ? "" : pg.pageId()) && oneRow && minW(pg, ids) >= 80
                        && "25%".equals(label(find(pg, ids.get(0)))) && "100%".equals(label(find(pg, ids.get(3)))),
                page(pg) + " ys=" + y + " minW=" + minW(pg, ids) + " " + buttons(pg));
        JsonObject hundred = find(pg, ids.get(3));
        line("PAGE 100% is picked by default; Start practice and the count line are there",
                hundred != null && "confirm".equals(hundred.get("style").getAsString())
                        && find(pg, "do:" + PracticeSpar.ACT_START) != null && has(pg, "Friendly spars 0 of 3")
                        && has(pg, "Shadow strength 100% of yours"),
                String.join(" / ", lines(pg)));
        GuiOpenPacket fifty = shot("page-50", click("spar", PracticeSparScreen.PAGE, ids.get(1)));
        JsonObject f = find(fifty, ids.get(1));
        line("PAGE tapping 50% picks it (the notice says so, the button is selected, the line reads 50%)",
                f != null && "confirm".equals(f.get("style").getAsString()) && has(fifty, "50% of yours")
                        && has(fifty, "fight at 50% of your strength"),
                String.join(" / ", lines(fifty)));
        GuiOpenPacket step2 = shot("guide-step2", open("spar", SparringTutorial.PAGE_STEP2));
        line("GUIDE the guide's step 2 names the practice option in one row",
                has(step2, "Solo:") && has(step2, "a practice spar on Sparring Home counts too."),
                page(step2) + " " + String.join(" / ", lines(step2)));
    }

    /** Each share: the shadow spawns in the ring with stats scaled to the pick; stopping despawns it, counts nothing. */
    private static void shares() {
        int[] shares = PracticeSpar.SHARES;
        for (int i = 0; i < shares.length; i++) {
            final int k = i;
            final int share = shares[i];
            final UUID[] dummyId = {null};
            later(i == 0 ? 1 : 30, () -> {
                String msg = start(share);
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                dummyId[0] = pr == null ? null : pr.dummy;
                if (pr != null) {
                    HP[k] = pr.dummyMaxHp;
                    MELEE[k] = pr.dummyMelee;
                    BP[k] = pr.dummyBp;
                }
                line("SHARE " + share + "% the shadow spawns in the player's ring at " + share + "%",
                        pr != null && d != null && pr.share == share
                                && Math.abs(d.m_20185_() - pr.cx) <= DojoWorld.RING_OUT_HALF,
                        msg + " | hp=" + (int) HP[k] + " melee=" + String.format("%.1f", MELEE[k]) + " bp=" + BP[k]
                                + " class=" + (d == null ? "none" : d.getClass().getSimpleName()));
            });
            later(20, () -> {
                int before = unranked();
                GuiOpenPacket g = click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_FORFEIT);
                if (k == 0) {
                    shot("result-stop", g);
                }
                PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
                line("SHARE " + share + "% stopping ends it uncounted and the shadow is gone",
                        pr() == null && r != null && !r.counted() && unranked() == before && noShadowLeft(dummyId[0]),
                        page(g) + " counted=" + (r != null && r.counted()) + " gone=" + noShadowLeft(dummyId[0]));
            });
        }
        later(5, () -> {
            boolean up = HP[0] < HP[1] && HP[1] < HP[2] && HP[2] < HP[3] && BP[0] <= BP[1] && BP[1] <= BP[2]
                    && BP[2] <= BP[3] && MELEE[0] < MELEE[3];
            double ratio = HP[3] <= 0 ? 0 : HP[0] / HP[3];
            line("SCALE the shadow's max HP and battle power grow with the pick (25% about a quarter of 100%)",
                    up && ratio > 0.15 && ratio < 0.4,
                    "hp " + (int) HP[0] + "/" + (int) HP[1] + "/" + (int) HP[2] + "/" + (int) HP[3] + " bp " + BP[0]
                            + "/" + BP[1] + "/" + BP[2] + "/" + BP[3] + " melee " + String.format("%.1f/%.1f/%.1f/%.1f",
                            MELEE[0], MELEE[1], MELEE[2], MELEE[3]) + " ratio25=" + String.format("%.2f", ratio));
            later(10, V488Practice::noHit);
        });
    }

    /** No hit at all: the 15 s first-hit grace runs out (a timeout draw with no damage), not counted, shadow gone. */
    private static void noHit() {
        final int before = unranked();
        final UUID[] id = {null};
        final long[] at = {0L};
        later(1, () -> {
            start(25);
            PracticeSpar.Practice pr = pr();
            id[0] = pr == null ? null : pr.dummy;
            at[0] = System.currentTimeMillis();
            // The shadow must not land a hit for this case: it is moved off to the far side of the ring each step.
        });
        for (int i = 0; i < 20 * 20 / 5; i++) {
            later(5, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                if (pr != null && d != null) {
                    d.m_6021_(pr.cx + 8, DojoWorld.FLOOR_Y + 1, pr.cz);
                    player.m_21153_(player.m_21233_());
                }
            });
        }
        later(1, () -> {
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            line("NOHIT with no damage the practice ends on the first-hit grace (about 15 s) and does not count",
                    pr() == null && r != null && !r.counted() && unranked() == before && r.durMs() >= 13_000L
                            && r.durMs() <= 18_000L && noShadowLeft(id[0]),
                    r == null ? "no result" : "how=" + r.how() + " dur=" + r.durMs() + " dmg " + (long) r.playerDmg()
                            + "/" + (long) r.dummyDmg() + " counted=" + r.counted() + " gone=" + noShadowLeft(id[0]));
            later(10, V488Practice::shortKo);
        });
    }

    /** Hits both ways but a KO at about 8 s: under the minute, so it does not count. */
    private static void shortKo() {
        final int before = unranked();
        final UUID[] id = {null};
        later(1, () -> {
            start(25);
            id[0] = pr() == null ? null : pr().dummy;
        });
        for (int i = 0; i < 4; i++) {
            later(40, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                if (d != null) {
                    hit(player, d, 15f);
                    hit(d, player, 15f);
                    player.m_21153_(player.m_21233_());
                }
            });
        }
        later(5, () -> {
            LivingEntity d = dummy(pr());
            if (d != null) {
                // 4.8.9: the shadow can't be knocked out, so the short KO is the shadow's, on the player.
                hit(d, player, 1.0e9f);
            }
        });
        later(10, () -> {
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            player.m_21153_(player.m_21233_());
            line("SHORT a KO with damage both ways but under 1 minute does not count; the shadow is gone",
                    pr() == null && r != null && "KO".equals(r.how()) && !r.won() && !r.counted() && unranked() == before
                            && noShadowLeft(id[0]),
                    r == null ? "no result" : "how=" + r.how() + " won=" + r.won() + " dur=" + r.durMs() + " dmg "
                            + (long) r.playerDmg() + "/" + (long) r.dummyDmg() + " counted=" + r.counted());
            later(10, V488Practice::counted);
        });
    }

    /**
     * A counted bout in real time: the shadow's own fight-back is measured for 10 s (no scripted shadow hits), then
     * hits both ways and steps every 2 s past the minute, then the player's KO. Counts once; no TP, PU points or weekly
     * spar win.
     */
    private static void counted() {
        final int before = unranked();
        final double[] tp0 = {0};
        final long[] pu0 = {0};
        final long[] wins0 = {0};
        final UUID[] id = {null};
        final double[] aiDmg = {0};
        later(1, () -> {
            tp0[0] = tp(player);
            pu0[0] = puPoints(player);
            wins0[0] = WeeklyGoals.progress(player.m_20148_(), WeeklyGoals.SPAR_WINS);
            start(25);
            PracticeSpar.Practice pr = pr();
            id[0] = pr == null ? null : pr.dummy;
            LivingEntity d = dummy(pr);
            if (d != null) {
                player.m_150110_().f_35934_ = false;
                DojoWorld.teleport(player, DojoWorld.level(player.m_20194_()), pr.cx + 4, DojoWorld.FLOOR_Y + 1, pr.cz,
                        90f);
                hit(player, d, 5f);
            }
        });
        later(20 * 10, () -> {
            PracticeSpar.Practice pr = pr();
            aiDmg[0] = pr == null ? -1 : pr.dummyDmg;
            line("FIGHTBACK the shadow fights back on its own (damage on the player in 10 s with no scripted hits)",
                    aiDmg[0] > 0, "shadow dealt " + String.format("%.1f", aiDmg[0]) + " in the first 10 s");
        });
        final int[] flip = {1};
        final double[] hitTp = {0, 0};
        for (int i = 0; i < 27; i++) {
            final int k = i;
            later(40, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                if (pr == null || d == null) {
                    return;
                }
                if (k == 5) {
                    hitTp[0] = tp(player);
                }
                flip[0] = -flip[0];
                DojoWorld.teleport(player, DojoWorld.level(player.m_20194_()), pr.cx + 2 * flip[0],
                        DojoWorld.FLOOR_Y + 1, pr.cz, 0f);
                hit(player, d, 6f);
                hit(d, player, 6f);
                if (k == 5) {
                    hitTp[1] = tp(player);
                    line("NOPAY a hit on the shadow and a hit taken pay no TP (TP read right before and after)",
                            hitTp[1] - hitTp[0] < 0.5, "TP " + hitTp[0] + " -> " + hitTp[1]);
                }
                player.m_21153_(player.m_21233_());
                d.m_21153_(d.m_21233_());
            });
        }
        final double[] koTp = {0};
        later(10, () -> {
            PracticeSpar.Practice pr = pr();
            line("COUNTED the practice is still running past the minute (the graces kept it alive)", pr != null,
                    pr == null ? "ended early: " + describe(PracticeSpar.result(player.m_20148_()))
                            : "running " + (System.currentTimeMillis() - pr.startAt) + " ms, dmg " + (long) pr.playerDmg
                                    + "/" + (long) pr.dummyDmg);
            koTp[0] = tp(player);
            if (pr != null) {
                // 4.8.9: the shadow can't be knocked out; the clock ends a counted practice (moved to its end here).
                pr.startAt -= DojoCatalog.BOUT_TIMEOUT_MS;
            }
        });
        later(10, () -> {
            line("NOPAY the end paid no TP (no kill reward)",
                    tp(player) - koTp[0] < 0.5, "TP " + koTp[0] + " -> " + tp(player));
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            line("COUNTED the clock after the minute with damage both ways counts: friendly spars +1",
                    pr() == null && r != null && r.counted() && "TIMEOUT".equals(r.how())
                            && unranked() == before + 1 && r.unrankedAfter() == before + 1,
                    describe(r) + " unranked " + before + " -> " + unranked());
            GuiOpenPacket res = shot("result-counted", open("spar", PracticeSparScreen.PAGE_RESULT));
            line("COUNTED the result page says it counted and offers Practice again",
                    has(res, "Counted toward ranked") && find(res, "do:" + PracticeSpar.ACT_START) != null
                            && has(res, "Friendly spars " + (before + 1) + " of 3"),
                    String.join(" / ", lines(res)) + " " + buttons(res));
            GuiOpenPacket home = shot("home-1of3", open("spar", "main"));
            line("COUNTED Sparring Home's count line moved to " + (before + 1) + " of 3",
                    has(home, "Friendly spars " + (before + 1) + " of 3 for ranked"), String.join(" / ", lines(home)));
            line("GONE the shadow is gone after the clock", noShadowLeft(id[0]), "dummy " + id[0]);
            double tp1 = tp(player);
            long pu1 = puPoints(player);
            long wins1 = WeeklyGoals.progress(player.m_20148_(), WeeklyGoals.SPAR_WINS);
            line("NOPAY a won, counted practice paid no TP over the whole bout, no PU points and no weekly spar win",
                    tp1 - tp0[0] < 1.0 && pu1 == pu0[0] && wins1 == wins0[0],
                    "TP " + tp0[0] + " -> " + tp1 + ", PU points " + pu0[0] + " -> " + pu1 + ", spar wins " + wins0[0]
                            + " -> " + wins1);
            SparPlayerRuntime rt = SparringSystem.runtime(player.m_20148_());
            line("NOPAY the practice never opened a spar session (no session TP, PU training or mentor TP path)",
                    !rt.active && rt.sessionTp == 0 && !SparringSystem.trainsPotentialInSession(player),
                    "active=" + rt.active + " sessionTp=" + rt.sessionTp);
            later(10, V488Practice::boardBout);
        });
    }

    private static String describe(PracticeSpar.Result r) {
        return r == null ? "no result" : "how=" + r.how() + " won=" + r.won() + " dur=" + r.durMs() + " dmg "
                + (long) r.playerDmg() + "/" + (long) r.dummyDmg() + " counted=" + r.counted() + " spars "
                + r.unrankedBefore() + "->" + r.unrankedAfter();
    }

    /** A counted friendly board bout with a stand-in (settled through the board's own end): friendly spars +1. */
    private static void boardBout() {
        later(1, () -> {
            int before = unranked();
            UUID me = player.m_20148_();
            BoardSpar.setDraft(me, false, 0);
            BoardSpar.setDraft(f1.m_20148_(), false, 0);
            String posted = BoardSpar.apply(player, BoardSpar.ACT_POST, "");
            String acc = BoardSpar.apply(f1, BoardSpar.ACT_ACCEPT, me.toString());
            BoardSpar.Bout b = BoardSpar.boutOf(me);
            if (b == null) {
                line("MIX a friendly board bout starts", false, posted + " | " + acc);
                later(10, V488Practice::cleanup);
                return;
            }
            try {
                b.startAt -= DojoCatalog.MIN_FIGHT_MS + 2000L;
                SparringSystem.runtime(b.a).sessionDmg = 40;
                SparringSystem.runtime(b.b).sessionDmg = 40;
                java.lang.reflect.Method end = BoardSpar.class.getDeclaredMethod("end", BoardSpar.Bout.class,
                        UUID.class, String.class);
                end.setAccessible(true);
                end.invoke(null, b, me, "KO");
            } catch (Throwable t) {
                line("MIX board bout end " + t, false, "");
            }
            line("MIX a counted friendly board bout adds one (practice + board together)", unranked() == before + 1,
                    "unranked " + before + " -> " + unranked());
            later(20 * 3, V488Practice::secondCounted);
        });
    }

    /** A second counted practice (clock moved past the minute): the third friendly spar unlocks ranked. */
    private static void secondCounted() {
        final int before = unranked();
        final UUID[] id = {null};
        later(1, () -> {
            start(50);
            PracticeSpar.Practice pr = pr();
            id[0] = pr == null ? null : pr.dummy;
            if (pr != null) {
                pr.startAt -= DojoCatalog.MIN_FIGHT_MS + 1000L;
            }
        });
        // 4.8.9: six exchanges (the KO that used to add the shadow's whole HP is gone; 10 damage each way still needed).
        for (int i = 0; i < 6; i++) {
            later(20, () -> {
                LivingEntity d = dummy(pr());
                if (d != null) {
                    hit(player, d, 12f);
                    hit(d, player, 12f);
                    player.m_21153_(player.m_21233_());
                    d.m_21153_(d.m_21233_());
                }
            });
        }
        later(5, () -> {
            PracticeSpar.Practice pr = pr();
            if (pr != null) {
                // 4.8.9: ends on the clock (the shadow can't be knocked out).
                pr.startAt -= DojoCatalog.BOUT_TIMEOUT_MS;
            }
        });
        later(10, () -> {
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            line("GATE the third friendly spar (a practice) unlocks ranked",
                    r != null && r.counted() && unranked() == before + 1 && unranked() >= DojoCatalog.RANKED_GATE
                            && BoardSpar.rankedUnlocked(player.m_20148_()) && noShadowLeft(id[0]),
                    describe(r) + " unranked=" + unranked() + " unlocked=" + BoardSpar.rankedUnlocked(player.m_20148_()));
            GuiOpenPacket home = shot("home-open", open("spar", "main"));
            line("GATE Sparring Home says ranked is open", has(home, "ranked is open"), String.join(" / ", lines(home)));
            later(10, V488Practice::afterUnlock);
        });
    }

    /** After the gate: practice still opens and starts (a test of strength), then stops; the shadow goes. */
    private static void afterUnlock() {
        final UUID[] id = {null};
        later(1, () -> {
            GuiOpenPacket pg = shot("page-open", open("spar", PracticeSparScreen.PAGE));
            String msg = start(100);
            PracticeSpar.Practice pr = pr();
            id[0] = pr == null ? null : pr.dummy;
            line("AFTER with ranked open the practice page still opens and a practice still starts",
                    PracticeSparScreen.PAGE.equals(pg == null ? "" : pg.pageId()) && pr != null && dummy(pr) != null,
                    msg);
            shot("page-running", open("spar", PracticeSparScreen.PAGE));
        });
        later(40, () -> {
            click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_FORFEIT);
            line("AFTER stopped; the shadow is gone", pr() == null && noShadowLeft(id[0]), "dummy " + id[0]);
            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            line("FIT every page opened here (Home, practice page, picker, result, guide step 2) fits the 300 px budget",
                    over.isEmpty(), SEEN.size() + " pages" + (over.isEmpty() ? "" : " " + over));
            StringBuilder hs = new StringBuilder();
            for (GuiOpenPacket g : SEEN) {
                hs.append(g.pageId()).append('=').append(UltraScreenSelfTest.nativePanelHeight(g)).append(' ');
            }
            note.accept("V488 PRACTICE HEIGHTS " + hs);
            cleanup();
        });
    }

    private static void cleanup() {
        try {
            MinecraftServer server = player.m_20194_();
            UUID me = player.m_20148_();
            if (pr() != null) {
                PracticeSpar.apply(player, PracticeSpar.ACT_FORFEIT, "");
            }
            if (BoardSpar.boutOf(me) != null) {
                BoardSpar.apply(player, BoardSpar.ACT_FORFEIT, "");
            }
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(me, false, 0);
            PracticeSpar.apply(player, PracticeSpar.ACT_SHARE, "100");
            setUnranked(savedUnranked);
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
            player.m_21153_(player.m_21233_());
            note.accept("V488 PRACTICE CLEANUP done");
        } catch (Throwable t) {
            note.accept("V488 PRACTICE CLEANUP error " + t);
        }
    }
}
