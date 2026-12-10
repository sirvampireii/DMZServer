package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.Trophy;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * LM 4.8.4 Parts A and F (test only). Stand-in masters found dojos in the dojo world, builds finish at once with
 * {@link DojoPlacer#finishNow()}, and the trophies are read back from the placed blocks, sign and display entities.
 *
 * <p>A: each of the six conditions is forced through the hook the game calls (the audit checks each hook sits on its
 * real path), once below and once at its threshold; the record (id, when, which dojo), the plinth after a rebuild and
 * a tier change, and Dojo Home (earned / locked with the condition); re-earning does nothing; a disband loses them, a
 * close and reopen keeps them. F: the 33 / 34 / 66 / 67 boundaries, a purchase across 34% rebuilds the hall once to
 * refined, a reopen downgrade recomputes, and live-shaped dojos built under the ring rule rebuild once to their share
 * (a mostly-built one stays refined or masterwork, never basic).
 *
 * <p>Lines: {@code V484 TROPHY ...} and {@code V484 HALL ...}: PASS|FAIL | detail.
 */
public final class V484Trophies {
    private V484Trophies() {}

    /** The dojo kept up for the in-world screenshot (only-mode with a real client), or null. */
    static DojoStore.Dojo showcase;
    static final List<DojoStore.Dojo> MADE = new ArrayList<>();

    public static void run(ServerPlayer player, Consumer<String> note) {
        run(player, note, false);
    }

    /**
     * Every check. With {@code keepShowcase} the dojo with all six trophies stays up (owned by the probe player when
     * it has no dojo, so Dojo Home shows it) for {@link #finalStep}; {@link #cleanup} removes it.
     */
    public static void run(ServerPlayer player, Consumer<String> note, boolean keepShowcase) {
        var server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        DojoLayout l = DojoLayout.get();
        if (lvl == null || l == null) {
            note.accept("V484 TROPHY the dojo world and its layout are loaded: FAIL | missing");
            return;
        }
        note.accept("V484 TROPHY six plinth spots in the trophy hall (" + (l.trophyPlinthsFromIndex
                ? "from index.json trophyPlinths" : "fallback: the hall structures' trophyPlinths key is not merged yet")
                + "): " + pf(l.trophyPlinths.size() >= 6) + " | " + spots(l));
        var store = DojoStore.get();
        try {
            boolean ownShow = keepShowcase && DojoService.dojoOf(player.m_20148_()) == null
                    && !store.dojos.containsKey(player.m_20148_().toString());
            ServerPlayer tm = ownShow ? player : fake(lvl, "ProbeTrophyMaster");
            DojoStore.Dojo d = found(tm, "Probe Trophy Hall");
            d.upgrades.put(DojoCatalog.TROPHY, 1);
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            note.accept("V484 TROPHY a fresh dojo has no trophies and nothing on the plinths: " + pf(d.trophies.isEmpty()
                    && tagged(lvl, d) == 0 && DojoWorld.ready(d)) + " | " + d.builtSignature);

            // ---- Dojo Home before: the Trophies button with the count; its page lists every trophy locked with its
            // condition (4.8.4: the list moved off Home so Home fits 300 px)
            String homePage = withButtons(last(open(tm, "home")));
            note.accept("V484 TROPHY Dojo Home has Trophies (4.8.11: a Home section), one tap to the list: "
                    + pf(homePage.contains("page:dojo_trophies")
                    && !homePage.contains("First Blood")) + " | " + snip(homePage, "Trophies"));
            String home = text(last(open(tm, "dojo_trophies")));
            note.accept("V484 TROPHY the Trophies page lists all six locked with the condition: " + pf(home.contains("Trophies")
                    && home.contains("0 of 6 earned") && home.contains("First Blood - locked: win a war bout")
                    && home.contains("War Champion - locked: win a dojo war")
                    && home.contains("Flawless War - locked: win a war without losing a bout")
                    && home.contains("Spar Host - locked: host 100 board spars (0 so far)")
                    && home.contains("Ranked Force - locked: members win 100 ranked spars (0 so far)")
                    && home.contains("Season Champion - locked: finish a season first in clout")) + " | "
                    + snip(home, "Trophies"));

            // ---- each condition
            DojoTrophies.onWarBoutWon(server, d);
            check(note, lvl, d, Trophy.FIRST_BLOOD, "First Blood: a war bout won");
            long firstAt = DojoTrophies.earned(d, Trophy.FIRST_BLOOD).at;

            DojoTrophies.onWarWon(server, d, 2);
            boolean noFlawless = !DojoTrophies.has(d, Trophy.FLAWLESS_WAR);
            check(note, lvl, d, Trophy.WAR_CHAMPION, "War Champion: a war won 3-2");
            note.accept("V484 TROPHY a war won after losing bouts is not flawless: " + pf(noFlawless));
            DojoTrophies.onWarWon(server, d, 0);
            check(note, lvl, d, Trophy.FLAWLESS_WAR, "Flawless War: a war won with the loser on 0");

            d.hostedSpars = 98;
            d.hostedSpars++;
            DojoTrophies.onHosted(server, d);
            boolean notYetHost = !DojoTrophies.has(d, Trophy.SPAR_HOST);
            d.hostedSpars++;
            DojoTrophies.onHosted(server, d);
            note.accept("V484 TROPHY Spar Host waits for 100 hosted spars (99 is not enough): " + pf(notYetHost));
            check(note, lvl, d, Trophy.SPAR_HOST, "Spar Host: the 100th hosted board spar");

            d.memberRankedWins = 98;
            DojoTrophies.onRankedWin(server, d);
            boolean notYetRanked = !DojoTrophies.has(d, Trophy.RANKED_FORCE) && d.memberRankedWins == 99;
            DojoTrophies.onRankedWin(server, d);
            note.accept("V484 TROPHY Ranked Force counts on the dojo (98 -> 99 is not enough): " + pf(notYetRanked));
            check(note, lvl, d, Trophy.RANKED_FORCE, "Ranked Force: the dojo's 100th ranked win");

            // Season Champion through the real season rollover: this dojo first in clout, a second dojo behind it.
            DojoStore.Dojo second = found(fake(lvl, "ProbeTrophyRunnerUp"), "Probe Runner Up");
            Map<String, int[]> keep = new HashMap<>();
            Map<String, Map<String, Integer>> hist = new HashMap<>();
            int top = 0;
            for (DojoStore.Dojo o : store.dojos.values()) {
                keep.put(o.masterUuid, new int[] {o.clout, o.cloutSeason});
                hist.put(o.masterUuid, new LinkedHashMap<>(o.cloutHistory));
                top = Math.max(top, o.clout);
            }
            d.clout = top + 500;
            second.clout = top + 100;
            int season = Math.max(d.cloutSeason, 1);
            DojoService.onSeasonAdvanced(season, season + 1);
            boolean runnerUp = !DojoTrophies.has(second, Trophy.SEASON_CHAMPION);
            for (DojoStore.Dojo o : store.dojos.values()) {
                int[] k = keep.get(o.masterUuid);
                if (k != null) {
                    o.clout = k[0];
                    o.cloutSeason = k[1];
                    o.cloutHistory.clear();
                    o.cloutHistory.putAll(hist.get(o.masterUuid));
                }
            }
            check(note, lvl, d, Trophy.SEASON_CHAMPION, "Season Champion: first in clout at the season rollover");
            note.accept("V484 TROPHY the runner-up gets no Season Champion: " + pf(runnerUp));

            // ---- once only
            int before = d.trophies.size();
            DojoTrophies.onWarBoutWon(server, d);
            DojoTrophies.onWarWon(server, d, 0);
            d.hostedSpars++;
            DojoTrophies.onHosted(server, d);
            DojoTrophies.onRankedWin(server, d);
            DojoPlacer.finishNow();
            note.accept("V484 TROPHY re-earning a trophy does nothing (one record each, first date kept): "
                    + pf(before == 6 && d.trophies.size() == 6 && DojoTrophies.earned(d, Trophy.FIRST_BLOOD).at == firstAt)
                    + " | " + d.trophies.size() + " records");
            note.accept("V484 TROPHY display only: points, clout and TP untouched by the trophies: "
                    + pf(d.points == 0 && d.pointsEarnedTotal == 0) + " | points=" + d.points);

            // ---- the Trophies page after
            home = text(last(open(tm, "dojo_trophies")));
            String day = DojoTrophies.date(firstAt);
            boolean allEarned = home.contains("6 of 6 earned");
            for (Trophy t : Trophy.values()) {
                allEarned &= home.contains(t.label + " - earned " + day);
            }
            // 4.8.11: Trophies is a Home section; the count is on its page
            note.accept("V484 TROPHY the Trophies page shows all six earned with the day: " + pf(allEarned
                    && withButtons(last(open(tm, "home"))).contains("page:dojo_trophies")) + " | "
                    + snip(home, "Trophies"));

            // ---- rebuild and a tier change: re-placed from the record, never doubled
            DojoWorld.rebuild(server, d);
            DojoPlacer.finishNow();
            note.accept("V484 TROPHY after a full rebuild all six stand on their plinths, one display each: "
                    + pf(allOk(lvl, d) && tagged(lvl, d) == 6) + " | displays=" + tagged(lvl, d));
            d.upgrades.put(DojoCatalog.ARENA, 3);
            d.upgrades.put(DojoCatalog.TRAINING, 3);
            d.upgrades.put(DojoCatalog.MEDITATION, 2);             // 3 + 3 + 2 + 1 trophy = 9 of 29 = 31%, basic
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            int t0 = d.builtSignature.contains("|t=1|") ? 1 : 0;
            d.points = 500;
            String bought = DojoService.buy(tm, DojoCatalog.TROPHY);   // 10 of 29 = 34%: refined, the whole hall
            boolean busy = DojoPlacer.busy(d.masterUuid);
            DojoPlacer.finishNow();
            note.accept("V484 TROPHY a hall tier change (basic -> refined) re-places all six: " + pf(t0 == 1 && busy
                    && d.builtSignature.contains("|t=2|") && allOk(lvl, d) && tagged(lvl, d) == 6) + " | " + bought
                    + " | " + d.builtSignature);
            showcase = d;

            // ---- close and reopen keeps them; disband loses them
            DojoStore.Dojo r = found(fake(lvl, "ProbeTrophyReopen"), "Probe Reopen Hall");
            r.upgrades.put(DojoCatalog.TROPHY, 2);
            DojoTrophies.onWarBoutWon(server, r);
            DojoPlacer.finishNow();
            ServerPlayer rm = fake(lvl, "ProbeTrophyReopen");
            String closed = DojoService.close(rm);
            String reopened = DojoService.reopen(rm);
            DojoWorld.ensureBuilt(server, r);
            DojoPlacer.finishNow();
            note.accept("V484 TROPHY a closed and reopened dojo keeps its trophies (on the record and on the plinth): "
                    + pf(r.open && DojoTrophies.has(r, Trophy.FIRST_BLOOD) && r.trophies.size() == 1
                    && DojoService.tier(r, DojoCatalog.TROPHY) == 1 && plinthOk(lvl, r, Trophy.FIRST_BLOOD))
                    + " | " + closed + " | " + reopened);
            java.util.UUID shown = DojoTrophies.entityId(r.masterUuid, Trophy.FIRST_BLOOD);
            var res = DojoService.disband(server, r);
            DojoPlacer.finishNow();
            Entity gone = lvl.m_8791_(shown);
            note.accept("V484 TROPHY a disbanded dojo loses its trophies (record deleted, plinth display cleared): "
                    + pf(res.ok() && !store.dojos.containsKey(r.masterUuid) && (gone == null || gone.m_213877_()))
                    + " | " + res.text());
            MADE.remove(r);

            hall(player, lvl, note);
        } catch (Throwable t) {
            note.accept("V484 TROPHY ERROR: FAIL | " + t + " at " + java.util.Arrays.toString(java.util.Arrays.copyOf(t.getStackTrace(), Math.min(4, t.getStackTrace().length))));
        } finally {
            DojoPlacer.finishNow();
            for (DojoStore.Dojo d : new ArrayList<>(MADE)) {
                if (keepShowcase && d == showcase) {
                    continue;
                }
                store.dojos.remove(d.masterUuid);
                MADE.remove(d);
            }
            if (!keepShowcase) {
                showcase = null;
            }
            store.markDirty();
        }
    }

    /** Part F: the hall tier from the share of upgrade tiers owned. */
    static void hall(ServerPlayer player, ServerLevel lvl, Consumer<String> note) {
        var server = player.m_20194_();
        note.accept("V484 HALL the denominator is every upgrade tier in the catalog: " + pf(DojoCatalog.totalTiers()
                == DojoCatalog.MAX_ARENAS + DojoCatalog.ROOMS.size() * DojoCatalog.MAX_ROOM_TIER
                + DojoCatalog.MAX_CAPACITY_LEVEL) + " | " + DojoCatalog.totalTiers() + " tiers");
        note.accept("V484 HALL 33% basic, 34% refined, 66% refined, 67% masterwork: " + pf(DojoCatalog.hallTier(33) == 1
                && DojoCatalog.hallTier(34) == 2 && DojoCatalog.hallTier(66) == 2 && DojoCatalog.hallTier(67) == 3));
        // Real dojos at the owned counts either side of each split (29 tiers: 9 = 31%, 10 = 34%, 19 = 65%, 20 = 68%).
        ServerPlayer hm = fake(lvl, "ProbeHallMaster");
        DojoStore.Dojo h = found(hm, "Probe Hall Tiers");
        int[][] cases = {{9, 1}, {10, 2}, {19, 2}, {20, 3}};
        StringBuilder sb = new StringBuilder();
        boolean ok = true;
        for (int[] c : cases) {
            own(h, c[0]);
            DojoState s = DojoState.of(h);
            ok &= s.tier == c[1] && s.ownedTiers() == c[0];
            sb.append(c[0]).append("->").append(s.percent()).append("% t").append(s.tier).append(' ');
        }
        note.accept("V484 HALL dojos either side of 34% and 66% get basic / refined / refined / masterwork: " + pf(ok)
                + " | " + sb.toString().trim());
        own(h, 10);
        String home = text(last(open(hm, "home")));
        note.accept("V484 HALL Dojo Home shows the share and the next threshold: "
                + pf(home.contains("Hall refined, 34% of upgrades - masterwork at 67%")
                || home.contains("Hall: refined, 34% of upgrades - masterwork at 67%")) + " | " + snip(home, "Hall"));
        own(h, 20);
        home = text(last(open(hm, "home")));
        note.accept("V484 HALL Dojo Home at masterwork says it is the top look: "
                + pf(home.contains("masterwork, 68% of upgrades - the top look")) + " | " + snip(home, "Hall"));

        // Buying across 34% rebuilds the whole hall once, to refined.
        own(h, 9);
        DojoWorld.ensureBuilt(server, h);
        DojoPlacer.finishNow();
        boolean basic = h.builtSignature.contains("|t=1|");
        h.points = 500;
        String msg = DojoService.buy(hm, DojoCatalog.GARDEN);
        boolean queued = DojoPlacer.busy(h.masterUuid);
        DojoPlacer.finishNow();
        boolean refined = h.builtSignature.contains("|t=2|") && DojoWorld.ready(h);
        DojoWorld.ensureBuilt(server, h);
        boolean again = DojoPlacer.busy(h.masterUuid);
        DojoPlacer.finishNow();
        note.accept("V484 HALL buying one tier across 34% rebuilds the hall once to refined: " + pf(basic && queued
                && refined && !again) + " | " + msg + " | " + h.builtSignature + " | second check queued=" + again);

        // A reopen downgrade (every upgrade one tier down) recomputes the same way.
        own(h, 0);
        h.upgrades.put(DojoCatalog.ARENA, 4);
        h.upgrades.put(DojoCatalog.TRAINING, 3);
        h.upgrades.put(DojoCatalog.MEDITATION, 3);
        h.upgrades.put(DojoCatalog.QUARTERS, 3);                   // 13 of 29 = 44%, refined
        DojoWorld.ensureBuilt(server, h);
        DojoPlacer.finishNow();
        boolean wasRefined = h.builtSignature.contains("|t=2|");
        String c1 = DojoService.close(hm);
        String c2 = DojoService.reopen(hm);                         // 3 + 2 + 2 + 2 = 9 of 29 = 31%, basic
        DojoWorld.ensureBuilt(server, h);
        boolean q2 = DojoPlacer.busy(h.masterUuid);
        DojoPlacer.finishNow();
        note.accept("V484 HALL a reopen downgrade recomputes the share (44% refined -> 31% basic) and rebuilds once: "
                + pf(wasRefined && q2 && DojoState.of(h).percent() == 31 && h.builtSignature.contains("|t=1|"))
                + " | " + c1 + " | " + c2 + " | " + h.builtSignature);

        // Live-shaped dojos built under the ring rule: they rebuild once, to their share, not to basic.
        DojoStore.Dojo m1 = found(fake(lvl, "ProbeLiveMostly"), "Probe Live Mostly");
        m1.upgrades.put(DojoCatalog.ARENA, 2);
        for (String room : DojoCatalog.ROOMS) {
            m1.upgrades.put(room, 3);
        }
        m1.upgrades.put(DojoCatalog.CAPACITY, 2);                  // 2 + 18 + 2 = 22 of 29 = 75%
        m1.builtSignature = DojoState.of(m1).signature().replace("|t=3|", "|t=1|");   // 2 rings: basic under 4.8.3
        DojoStore.Dojo m2 = found(fake(lvl, "ProbeLiveRings"), "Probe Live Rings");
        m2.upgrades.put(DojoCatalog.ARENA, 6);
        for (String room : DojoCatalog.ROOMS) {
            m2.upgrades.put(room, 1);
        }                                                           // 6 + 6 = 12 of 29 = 41%
        m2.builtSignature = DojoState.of(m2).signature().replace("|t=2|", "|t=3|");   // 6 rings: masterwork under 4.8.3
        String old1 = m1.builtSignature, old2 = m2.builtSignature;
        DojoWorld.ensureBuilt(server, m1);
        DojoWorld.ensureBuilt(server, m2);
        boolean q1 = DojoPlacer.busy(m1.masterUuid), q2b = DojoPlacer.busy(m2.masterUuid);
        DojoPlacer.finishNow();
        DojoWorld.ensureBuilt(server, m1);
        DojoWorld.ensureBuilt(server, m2);
        boolean once = !DojoPlacer.busy(m1.masterUuid) && !DojoPlacer.busy(m2.masterUuid);
        DojoPlacer.finishNow();
        note.accept("V484 HALL a live-shaped mostly-built dojo rebuilds once to masterwork (75%), not basic: "
                + pf(old1.contains("|t=1|") && q1 && m1.builtSignature.contains("|t=3|") && once) + " | " + old1
                + " -> " + m1.builtSignature);
        note.accept("V484 HALL a six-ring dojo with basic rooms rebuilds once to refined (41%), not basic: "
                + pf(old2.contains("|t=3|") && q2b && m2.builtSignature.contains("|t=2|") && once) + " | " + old2
                + " -> " + m2.builtSignature);
    }

    // ------------------------------------------------------------------ final phase: the in-world screenshot

    /** Only-mode final script (a real client): the trophy hall, then Dojo Home, then cleanup and quit. */
    static final String[][] SHOTS = {
        {"v484", "tp"}, {"wait", "160"}, {"say", "uirecord trophies1-hall"}, {"wait", "40"},
        {"v484", "tp2"}, {"wait", "60"}, {"say", "uirecord trophies2-plaques"}, {"wait", "40"},
        {"open", "dojo", "home"}, {"wait", "60"}, {"say", "uirecord trophies3-dojo-home"}, {"wait", "20"},
        {"open", "dojo", "dojo_trophies"}, {"wait", "60"}, {"say", "uirecord trophies4-trophies-page"}, {"wait", "20"},
        {"v484", "cleanup"}, {"wait", "20"}, {"say", "uiquit"},
    };

    public static void finalStep(ServerPlayer player, String step, Consumer<String> note) {
        DojoStore.Dojo d = showcase;
        ServerLevel lvl = DojoWorld.level(player.m_20194_());
        DojoLayout l = DojoLayout.get();
        if ("cleanup".equals(step)) {
            cleanup(player);
            note.accept("V484 FINAL showcase removed");
            return;
        }
        if (d == null || lvl == null || l == null) {
            note.accept("V484 FINAL " + step + ": no showcase dojo (SKIP)");
            return;
        }
        player.m_150110_().f_35934_ = true;
        player.m_6885_();
        int[] b = l.boxes.get("trophy_hall").get(0);
        BlockPos c = DojoWorld.plotCorner(d.plot);
        double x, z;
        float yaw, pitch;
        if ("tp".equals(step)) {
            // the middle of the room, looking at the first row of plinths and their plaques
            int[] p = DojoTrophies.plinth(Trophy.WAR_CHAMPION);
            Direction f = DojoTrophies.face(p);
            x = c.m_123341_() + (b[0] + b[3]) / 2.0 + 0.5;
            z = c.m_123343_() + p[2] + 0.5;
            yaw = f.m_122435_() + 180.0f;
            pitch = 15.0f;
        } else {
            // close to the first plinth, facing its plaque
            int[] p = DojoTrophies.plinth(Trophy.FIRST_BLOOD);
            Direction f = DojoTrophies.face(p);
            x = c.m_123341_() + p[0] + 0.5 + f.m_122429_() * 2.6;
            z = c.m_123343_() + p[2] + 0.5 + f.m_122431_() * 2.6;
            yaw = f.m_122435_() + 180.0f;
            pitch = 30.0f;
        }
        player.m_8999_(lvl, x, c.m_123342_() + l.floorY, z, yaw, pitch);
        note.accept("V484 FINAL " + step + " at " + (int) x + " " + (c.m_123342_() + l.floorY) + " " + (int) z
                + " plinths ok=" + allOk(lvl, d));
    }

    public static void cleanup(ServerPlayer player) {
        DojoStore store = DojoStore.get();
        if (showcase != null && DojoWorld.inDojoWorld(player)) {
            DojoWorld.returnPlayer(player);
        }
        for (DojoStore.Dojo d : new ArrayList<>(MADE)) {
            store.dojos.remove(d.masterUuid);
        }
        MADE.clear();
        showcase = null;
        store.markDirty();
    }

    // ------------------------------------------------------------------ helpers

    static void check(Consumer<String> note, ServerLevel lvl, DojoStore.Dojo d, Trophy t, String what) {
        boolean queued = DojoPlacer.busy(d.masterUuid);
        DojoPlacer.finishNow();
        DojoStore.Trophy r = DojoTrophies.earned(d, t);
        boolean rec = r != null && r.at > 0 && d.masterUuid.equals(r.dojo) && d.name.equals(r.dojoName)
                && t.id.equals(r.id);
        boolean plinth = plinthOk(lvl, d, t);
        note.accept("V484 TROPHY " + what + ": on the record (id, when, which dojo), on its plinth after the build: "
                + pf(rec && queued && plinth && DojoWorld.ready(d)) + " | queued=" + queued + " plinth=" + plinth
                + " sig=" + d.builtSignature);
    }

    static boolean allOk(ServerLevel lvl, DojoStore.Dojo d) {
        for (Trophy t : Trophy.values()) {
            if (DojoTrophies.has(d, t) && !plinthOk(lvl, d, t)) {
                return false;
            }
        }
        return true;
    }

    /** The plinth block, the plaque (name, day, dojo) on the room side, and the item display on top. */
    static boolean plinthOk(ServerLevel lvl, DojoStore.Dojo d, Trophy t) {
        int[] p = DojoTrophies.plinth(t);
        DojoStore.Trophy r = DojoTrophies.earned(d, t);
        if (p == null || r == null) {
            return false;
        }
        BlockPos pos = DojoWorld.plotCorner(d.plot).m_7918_(p[0], p[1], p[2]);
        if (lvl.m_8055_(pos).m_60734_() != Blocks.f_50282_) {
            return false;
        }
        BlockEntity be = lvl.m_7702_(pos.m_121945_(DojoTrophies.face(p)));
        if (!(be instanceof SignBlockEntity sign)) {
            return false;
        }
        String l0 = sign.m_277142_().m_277138_(0, false).getString();
        String l1 = sign.m_277142_().m_277138_(1, false).getString();
        String l2 = sign.m_277142_().m_277138_(2, false).getString();
        if (!l0.equals(t.label) || !l1.equals(DojoTrophies.date(r.at)) || l2.isEmpty() || !d.name.startsWith(l2)) {
            return false;
        }
        Entity e = lvl.m_8791_(DojoTrophies.entityId(d.masterUuid, t));
        if (e == null || e.m_213877_() || !e.m_19880_().contains(DojoTrophies.TAG)) {
            return false;
        }
        String item = e.m_20240_(new net.minecraft.nbt.CompoundTag()).m_128469_("item").m_128461_("id");
        return item.equals(t.item) && Math.abs(e.m_20186_() - (pos.m_123342_() + 1.5)) < 0.01
                && Math.abs(e.m_20185_() - (pos.m_123341_() + 0.5)) < 0.01;
    }

    /** Trophy display entities inside {@code d}'s trophy hall. */
    static int tagged(ServerLevel lvl, DojoStore.Dojo d) {
        int[] b = DojoLayout.get().boxes.get("trophy_hall").get(0);
        BlockPos c = DojoWorld.plotCorner(d.plot);
        AABB box = new AABB(c.m_123341_() + b[0], c.m_123342_() + b[1], c.m_123343_() + b[2], c.m_123341_() + b[3] + 1,
                c.m_123342_() + b[4] + 2, c.m_123343_() + b[5] + 1);
        return lvl.m_6249_(null, box, x -> x.m_19880_().contains(DojoTrophies.TAG)).size();
    }

    /** {@code d} owning {@code n} upgrade tiers: rings first (at least one), then rooms, then capacity. */
    static void own(DojoStore.Dojo d, int n) {
        int left = Math.max(1, n);
        d.upgrades.clear();
        int a = Math.min(DojoCatalog.MAX_ARENAS, left);
        d.upgrades.put(DojoCatalog.ARENA, a);
        left -= a;
        for (String room : DojoCatalog.ROOMS) {
            int t = Math.min(DojoCatalog.MAX_ROOM_TIER, left);
            d.upgrades.put(room, t);
            left -= t;
        }
        d.upgrades.put(DojoCatalog.CAPACITY, Math.min(DojoCatalog.MAX_CAPACITY_LEVEL, left));
    }

    static String spots(DojoLayout l) {
        StringBuilder sb = new StringBuilder();
        for (int[] p : l.trophyPlinths) {
            sb.append('[').append(p[0]).append(',').append(p[1]).append(',').append(p[2]).append(']');
        }
        return sb.toString();
    }

    static ServerPlayer fake(ServerLevel lvl, String n) {
        net.minecraft.server.level.ServerPlayer guideSeen = net.minecraftforge.common.util.FakePlayerFactory.get(lvl, new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes(("uiprobe484:" + n).getBytes(StandardCharsets.UTF_8)), n));
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(guideSeen);
        return guideSeen;
    }

    static DojoStore.Dojo found(ServerPlayer m, String name) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = m.m_20148_().toString();
        d.masterName = m.m_7755_().getString();
        d.name = name;
        d.open = true;
        d.style = "KI";
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        DojoStore.get().dojos.put(d.masterUuid, d);
        MADE.add(d);
        return d;
    }

    static List<GuiOpenPacket> open(ServerPlayer p, String page) {
        return UltraScreenSpec.captureSends(() -> UltraDojoScreens.openSystem(p, page));
    }

    static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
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
        return lines.toString().replaceAll("§.", "").replaceAll("\\s+", " ");
    }

    /** {@link #text} plus the buttons (ids and labels), for checks on a page's buttons. */
    static String withButtons(GuiOpenPacket p) {
        return p == null ? "" : (text(p) + " " + p.buttonsJson()).replaceAll("§.", "");
    }

    static String snip(String s, String from) {
        int i = s.indexOf(from);
        return i < 0 ? s.substring(0, Math.min(200, s.length())) : s.substring(i, Math.min(s.length(), i + 420));
    }

    static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }
}
