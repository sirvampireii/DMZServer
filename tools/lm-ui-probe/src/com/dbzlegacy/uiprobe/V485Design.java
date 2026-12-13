package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLook;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.Trophy;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * LM 4.8.5 Part D probe (test only): the dojo room design, read back from the placed blocks.
 *
 * <p>The spots come from the plot index DojoKit exported ({@code checks485}: a named spot, the part that builds it, from
 * which level, what block it must be; a negative level is an unbuilt-room marker, present until the part reaches
 * -level), so the probe tests what the generator claims to have built: furnished t1/t2 rooms (D1-D4, D6), banner poles
 * and plaques (D5), the gallery opening (D6), the unbuilt-room markers (D8), ring corner dressing (D9) and the basic
 * garden's pond and benches (D10). Also: the trophy plinths lit vs unlit by code (D5), the hall shape 3 and a tier
 * change leaving no old roof standing (D7), and an old shape-2 build rebuilding once.
 *
 * <p>{@link #FINAL} is the screenshot script for {@code -Duiprobe.only=v485design}: the real probe client is moved
 * (spectator mode, HUD hidden) to the index's viewpoints and records {@code ui-rec-design-*.png}, then the Dojo upgrade
 * pages whose pictures were re-rendered.
 *
 * <p>Lines: {@code V485 DESIGN <what>: PASS|FAIL | detail}.
 */
public final class V485Design {
    private V485Design() {}

    static final String[] ROOMS = {DojoCatalog.TRAINING, DojoCatalog.MEDITATION, DojoCatalog.TROPHY, DojoCatalog.QUARTERS};

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    static ServerPlayer fake(ServerLevel lvl, String n) {
        net.minecraft.server.level.ServerPlayer guideSeen = net.minecraftforge.common.util.FakePlayerFactory.get(lvl, new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes(("uiprobe485design:" + n).getBytes(StandardCharsets.UTF_8)), n));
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
        return d;
    }

    /** Every room at {@code rooms}, then the balcony, the garden and the rings; capacity 0 (the hall tier follows). */
    static void set(DojoStore.Dojo d, int rooms, int spectator, int garden, int arenas) {
        for (String r : ROOMS) {
            d.upgrades.put(r, rooms);
        }
        d.upgrades.put(DojoCatalog.SPECTATOR, spectator);
        d.upgrades.put(DojoCatalog.GARDEN, garden);
        d.upgrades.put(DojoCatalog.ARENA, arenas);
        d.upgrades.put(DojoCatalog.CAPACITY, 0);
    }

    static void build(MinecraftServer server, DojoStore.Dojo d) {
        DojoWorld.ensureBuilt(server, d);
        DojoPlacer.finishNow();
    }

    /** The levels the index's parts are at for {@code d} ("arena": the number of rings). */
    static Map<String, Integer> levels(DojoStore.Dojo d) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String r : new String[] {DojoCatalog.TRAINING, DojoCatalog.MEDITATION, DojoCatalog.TROPHY, DojoCatalog.QUARTERS,
                DojoCatalog.SPECTATOR, DojoCatalog.GARDEN, DojoCatalog.ARENA}) {
            m.put(r, DojoService.tier(d, r));
        }
        return m;
    }

    /** Every checks485 spot against the placed blocks; failures listed. */
    static List<String> verify(ServerLevel lvl, BlockPos corner, JsonObject idx, Map<String, Integer> lv) {
        List<String> bad = new ArrayList<>();
        for (JsonElement el : idx.getAsJsonArray("checks485")) {
            JsonObject c = el.getAsJsonObject();
            int need = c.get("level").getAsInt();
            JsonArray at = c.getAsJsonArray("at");
            var st = lvl.m_8055_(corner.m_7918_(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()));
            int have = lv.getOrDefault(c.get("part").getAsString(), 0);
            boolean present = V484Hall.matches(st, c.get("block").getAsString());
            boolean want = need == 0 || (need > 0 ? have >= need : have < -need);
            if (present != want) {
                bad.add(c.get("id").getAsString() + (want ? " missing" : " should be gone") + " (" + V484Hall.blockId(st) + ")");
            }
        }
        return bad;
    }

    /** The highest plot y in column (x, z) holding a block of the hall (air and the barrier shell's ceiling, which LM
     *  places over the plot, not counted), or -1. */
    static int top(ServerLevel lvl, BlockPos c, int x, int z, int sy) {
        for (int y = sy + 4; y >= 0; y--) {
            var st = lvl.m_8055_(c.m_7918_(x, y, z));
            if (!st.m_60795_() && !V484Hall.blockId(st).equals("minecraft:barrier")) {
                return y;
            }
        }
        return -1;
    }

    static String signLine(ServerLevel lvl, BlockPos at, int i) {
        BlockEntity be = lvl.m_7702_(at);
        return be instanceof SignBlockEntity s ? s.m_277142_().m_277138_(i, false).getString() : "";
    }

    static int displays(ServerLevel lvl, DojoStore.Dojo d) {
        int[] b = DojoLayout.get().boxes.get("trophy_hall").get(0);
        BlockPos c = DojoWorld.plotCorner(d.plot);
        AABB box = new AABB(c.m_123341_() + b[0], c.m_123342_() + b[1], c.m_123343_() + b[2], c.m_123341_() + b[3] + 1,
                c.m_123342_() + b[4] + 2, c.m_123343_() + b[5] + 1);
        return lvl.m_6249_(null, box, x -> x.m_19880_().contains(DojoTrophies.TAG)).size();
    }

    /** Each plinth as it stands: "lit" (quartz, light, item, plaque with the date), "unlit" (blackstone, locked plaque,
     *  no item, nothing above), "none" (no plinth), or what is wrong with it. */
    static List<String> plinths(ServerLevel lvl, DojoStore.Dojo d) {
        List<String> out = new ArrayList<>();
        BlockPos c = DojoWorld.plotCorner(d.plot);
        for (Trophy t : Trophy.values()) {
            int[] p = DojoTrophies.plinth(t);
            BlockPos pos = c.m_7918_(p[0], p[1], p[2]);
            String block = V484Hall.blockId(lvl.m_8055_(pos)), above = V484Hall.blockId(lvl.m_8055_(pos.m_6630_(1)));
            BlockPos sign = pos.m_121945_(DojoTrophies.face(p));
            Entity e = lvl.m_8791_(DojoTrophies.entityId(d.masterUuid, t));
            boolean item = e != null && !e.m_213877_();
            if (block.equals("minecraft:chiseled_quartz_block")) {
                boolean ok = above.equals("minecraft:light") && item && signLine(lvl, sign, 0).equals(t.label)
                        && !signLine(lvl, sign, 1).equals("Not earned yet");
                out.add(ok ? "lit" : "lit-broken(" + above + "," + item + ")");
            } else if (block.equals("minecraft:polished_blackstone")) {
                boolean ok = above.equals("minecraft:air") && !item && signLine(lvl, sign, 0).equals(t.label)
                        && signLine(lvl, sign, 1).equals("Not earned yet");
                out.add(ok ? "unlit" : "unlit-broken(" + above + "," + item + "," + signLine(lvl, sign, 1) + ")");
            } else {
                out.add(item ? "none-with-item" : "none");
            }
        }
        return out;
    }

    public static void run(ServerPlayer player, Consumer<String> note) {
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        DojoLayout l = DojoLayout.get();
        JsonObject idx = V484Hall.index();
        if (lvl == null || l == null || idx == null || !idx.has("checks485")) {
            note.accept("V485 DESIGN the dojo world, layout and index (with checks485) are loaded: FAIL");
            return;
        }
        String self = DojoLayout.selfTest();
        note.accept("V485 DESIGN layout self-test passes after the re-export: " + pf(self.startsWith("OK")) + " | " + self);
        boolean same = l.floorY == 3 && l.ceilY == 18 && l.sx == 119 && l.sz == 113 && l.boxes.get("meditation").size() == 1
                && l.trophyPlinths.size() == 6 && l.trophyPlinthsFromIndex;
        // 4.8.11 (addendum 3): shape 4 (re-dressed); the check holds for any shape from 3 on
        note.accept("V485 DESIGN hall shape 3 or later; the 4.8.4 interfaces kept (floor 3, ceiling 18, plot 119 x " + l.sy
                + " x 113, the one ground-floor meditation box, six plinths from the index): "
                + pf(l.hallVersion >= 3 && same) + " | shape " + l.hallVersion);
        note.accept("V485 DESIGN the index has " + idx.getAsJsonArray("checks485").size() + " room-design spots: "
                + pf(idx.getAsJsonArray("checks485").size() >= 28));
        // D9: every corner post outside every ring's ring-out half
        boolean outside = true;
        for (JsonElement el : idx.getAsJsonArray("checks485")) {
            JsonObject c = el.getAsJsonObject();
            if (c.get("part").getAsString().equals("arena")) {
                JsonArray at = c.getAsJsonArray("at");
                for (int[] r : l.rings) {
                    outside &= Math.abs(at.get(0).getAsInt() - r[0]) > DojoWorld.RING_OUT_HALF
                            || Math.abs(at.get(2).getAsInt() - r[1]) > DojoWorld.RING_OUT_HALF;
                }
            }
        }
        note.accept("V485 DESIGN D9 ring corner dressing stands outside every ring's " + DojoWorld.RING_OUT_HALF
                + "-block ring-out half: " + pf(outside));

        DojoStore.Dojo d = found(fake(lvl, "ProbeDesignMaster"), "Probe Design Hall");
        try {
            BlockPos c;
            // ---- a new dojo: every room unbuilt (D8 markers), one ring (D9 corner dressing), no garden
            set(d, 0, 0, 0, 1);
            build(server, d);
            c = DojoWorld.plotCorner(d.plot);
            List<String> bad = verify(lvl, c, idx, levels(d));
            List<String> bad484 = V484Hall.verify(lvl, c, idx, V484Hall.levels(0, 0), null);
            note.accept("V485 DESIGN a new dojo: every unbuilt room has its outline and rope, the doors under the walkway "
                    + "stay open, ring 1's corner dressing stands: " + pf(bad.isEmpty() && bad484.isEmpty() && DojoWorld.ready(d))
                    + " | " + d.builtSignature + (bad.isEmpty() && bad484.isEmpty() ? "" : " " + bad + " " + bad484));
            // ---- basic, refined, masterwork rooms (each level adds; the markers go)
            int[][] steps = {{1, 1, 1, 1}, {2, 2, 2, 4}, {3, 3, 3, 6}};
            String[] names = {"basic rooms (D1-D6, D10 at level 1)", "refined rooms (bamboo, nook, plaques, second mat row, full pond)",
                "masterwork rooms"};
            for (int i = 0; i < steps.length; i++) {
                set(d, steps[i][0], steps[i][1], steps[i][2], steps[i][3]);
                build(server, d);
                bad = verify(lvl, c, idx, levels(d));
                bad484 = V484Hall.verify(lvl, c, idx, V484Hall.levels(steps[i][0], steps[i][2]), null);
                note.accept("V485 DESIGN " + names[i] + ": every spot as the generator says, the 4.8.4 mezzanine and "
                        + "garden spots too: " + pf(bad.isEmpty() && bad484.isEmpty() && DojoWorld.ready(d)) + " | "
                        + d.builtSignature + (bad.isEmpty() && bad484.isEmpty() ? "" : " " + bad + " " + bad484));
                note.accept("V485 DESIGN " + names[i] + ": the build check passes (Visit landing point clear): "
                        + pf("OK".equals(DojoWorld.LAST_CHECK.get(d.masterUuid))) + " | "
                        + DojoWorld.LAST_CHECK.get(d.masterUuid));
            }
            // ---- D7: a masterwork hall taken down to basic leaves none of its taller roof standing
            int cx = l.hall[0] + (l.hall[2] - l.hall[0]) / 2, cz = l.hall[1] + (l.hall[3] - l.hall[1]) / 2;
            int top3 = top(lvl, c, cx, cz, l.sy);
            boolean t3 = d.builtSignature.contains("|t=3|");
            set(d, 1, 1, 1, 1);
            build(server, d);
            int top1 = top(lvl, c, cx, cz, l.sy);
            boolean clear = top1 > 0;
            for (int y = top1 + 1; y <= top3; y++) {
                var st = lvl.m_8055_(c.m_7918_(cx, y, cz));
                clear &= st.m_60795_() || V484Hall.blockId(st).equals("minecraft:barrier");
            }
            note.accept("V485 DESIGN D7 a masterwork hall rebuilt as basic: the basic roof is lower and nothing of the "
                    + "masterwork roof stays over it: " + pf(t3 && d.builtSignature.contains("|t=1|") && top1 < top3 && clear)
                    + " | roof top y " + top3 + " -> " + top1 + " (" + V484Hall.blockId(lvl.m_8055_(c.m_7918_(cx, top1, cz))) + ")");
            bad = verify(lvl, c, idx, levels(d));
            note.accept("V485 DESIGN ... and the basic rooms are back as the generator says: " + pf(bad.isEmpty())
                    + (bad.isEmpty() ? "" : " | " + bad));

            // ---- D5: lit and unlit plinths, by code, only with the trophy hall
            List<String> p0 = plinths(lvl, d);
            note.accept("V485 DESIGN D5 a trophy hall with no trophies: six unlit plinths with a Not earned yet plaque, "
                    + "no item: " + pf(p0.stream().allMatch("unlit"::equals) && displays(lvl, d) == 0) + " | " + p0);
            DojoTrophies.onWarBoutWon(server, d);
            DojoTrophies.onWarWon(server, d, 1);
            DojoPlacer.finishNow();
            List<String> p1 = plinths(lvl, d);
            boolean two = p1.get(0).equals("lit") && p1.get(1).equals("lit")
                    && p1.subList(2, 6).stream().allMatch("unlit"::equals);
            note.accept("V485 DESIGN D5 two trophies earned: their plinths lit (quartz, a light, the item, the dated "
                    + "plaque), the other four unlit: " + pf(two && displays(lvl, d) == 2) + " | " + p1);
            DojoWorld.rebuild(server, d);
            DojoPlacer.finishNow();
            List<String> p2 = plinths(lvl, d);
            note.accept("V485 DESIGN D5 a full rebuild places the same plinths again, one item each (idempotent): "
                    + pf(p2.equals(p1) && displays(lvl, d) == 2) + " | " + p2);
            d.upgrades.put(DojoCatalog.TROPHY, 0);
            build(server, d);
            List<String> p3 = plinths(lvl, d);
            note.accept("V485 DESIGN D5 the trophy hall taken down: no plinths, no items (and its unbuilt marker back): "
                    + pf(p3.stream().allMatch("none"::equals) && displays(lvl, d) == 0
                            && verify(lvl, c, idx, levels(d)).isEmpty()) + " | " + p3);

            // ---- a dojo built as hall shape 2 (4.8.4) rebuilds once, whole, then not again
            d.upgrades.put(DojoCatalog.TROPHY, 1);
            build(server, d);
            String sig = DojoState.of(d).signature();
            d.builtSignature = sig.substring(0, sig.lastIndexOf("|h=")) + "|h=2";
            // 4.8.16: an older hall shape waits for its master (DojoLook); a build check alone rebuilds nothing.
            d.lookHall = 0;
            DojoWorld.ensureBuilt(server, d);
            boolean waited = !DojoPlacer.busy(d.masterUuid) && DojoLook.pending(d);
            note.accept("V485 DESIGN ... it waits for its master's confirm (4.8.16 new-look gate): " + pf(waited));
            d.lookHall = l.hallVersion;   // what DojoLook.confirm stores
            DojoWorld.ensureBuilt(server, d);
            boolean busy = DojoPlacer.busy(d.masterUuid);
            DojoPlacer.finishNow();
            bad = verify(lvl, c, idx, levels(d));
            note.accept("V485 DESIGN a dojo built under 4.8.4 (hall shape 2) rebuilds once to the current shape: "
                    + pf(busy && DojoWorld.ready(d) && d.builtSignature.endsWith("|h=" + l.hallVersion) && bad.isEmpty())
                    + " | " + d.builtSignature + (bad.isEmpty() ? "" : " " + bad));
            DojoWorld.ensureBuilt(server, d);
            note.accept("V485 DESIGN ... and not again: " + pf(!DojoPlacer.busy(d.masterUuid)));
        } catch (Throwable t) {
            note.accept("V485 DESIGN ERROR: FAIL | " + t);
        } finally {
            DojoPlacer.finishNow();
            DojoStore.get().dojos.remove(d.masterUuid);
            DojoStore.get().markDirty();
        }
    }

    // ------------------------------------------------------------------ screenshots on the real client
    /** The FINAL script for -Duiprobe.only=v485design. */
    static final String[][] FINAL = {
        {"design", "prep"}, {"say", "uihidegui on"}, {"wait", "20"},
        {"design", "view:unbuilt"}, {"wait", "160"}, {"say", "uiworldrecord design-t1-unbuilt-quarters"}, {"wait", "20"},
        {"design", "state:1"},
        {"design", "view:med_eye"}, {"wait", "80"}, {"say", "uiworldrecord design-t1-meditation"}, {"wait", "20"},
        {"design", "view:quarters_eye"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-quarters"}, {"wait", "20"},
        {"design", "view:balcony_eye"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-balcony"}, {"wait", "20"},
        {"design", "view:training_eye"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-training"}, {"wait", "20"},
        {"design", "view:trophy_far"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-trophy-plinths"}, {"wait", "20"},
        {"design", "view:overlook"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-walkway-overlook"}, {"wait", "20"},
        {"design", "view:ring_corner"}, {"wait", "60"}, {"say", "uiworldrecord design-t1-ring-corner"}, {"wait", "20"},
        {"design", "view:garden_pond"}, {"wait", "120"}, {"say", "uiworldrecord design-t1-garden-pond"}, {"wait", "20"},
        {"design", "view:garden_benches"}, {"wait", "80"}, {"say", "uiworldrecord design-t1-garden-benches"}, {"wait", "20"},
        {"design", "view:street"}, {"wait", "120"}, {"say", "uiworldrecord design-t1-street"}, {"wait", "20"},
        {"say", "uihidegui off"}, {"wait", "20"},
        {"design", "page:meditation"}, {"wait", "60"}, {"say", "uirecord design-page-meditation"}, {"wait", "20"},
        {"design", "page:training_hall"}, {"wait", "60"}, {"say", "uirecord design-page-training"}, {"wait", "20"},
        {"design", "page:trophy_hall"}, {"wait", "60"}, {"say", "uirecord design-page-trophy"}, {"wait", "20"},
        {"design", "page:quarters"}, {"wait", "60"}, {"say", "uirecord design-page-quarters"}, {"wait", "20"},
        {"design", "page:spectator"}, {"wait", "60"}, {"say", "uirecord design-page-balcony"}, {"wait", "20"},
        {"design", "page:garden"}, {"wait", "60"}, {"say", "uirecord design-page-garden"}, {"wait", "20"},
        {"design", "page:arena"}, {"wait", "60"}, {"say", "uirecord design-page-rings"}, {"wait", "20"},
        {"say", "uihidegui on"}, {"wait", "20"},
        {"design", "state:2"},
        {"design", "view:training_eye"}, {"wait", "80"}, {"say", "uiworldrecord design-t2-training"}, {"wait", "20"},
        {"design", "view:med_eye"}, {"wait", "60"}, {"say", "uiworldrecord design-t2-meditation"}, {"wait", "20"},
        {"design", "view:quarters_eye"}, {"wait", "60"}, {"say", "uiworldrecord design-t2-quarters"}, {"wait", "20"},
        {"design", "view:street"}, {"wait", "120"}, {"say", "uiworldrecord design-t2-street"}, {"wait", "20"},
        {"design", "state:3"},
        {"design", "view:street"}, {"wait", "120"}, {"say", "uiworldrecord design-t3-street"}, {"wait", "20"},
        {"design", "view:ring_corner"}, {"wait", "60"}, {"say", "uiworldrecord design-t3-ring-corner"}, {"wait", "20"},
        {"design", "cleanup"}, {"say", "uihidegui off"}, {"wait", "40"}, {"say", "uiquit"},
    };

    private static DojoStore.Dojo shot;
    private static boolean ownShot;

    /** One FINAL "design" step on the probe player. */
    static void step(ServerPlayer player, String arg, Consumer<String> note) {
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        try {
            if (arg.equals("prep")) {
                // the probe player's own dojo when it has none (so the upgrade pages show it), else a stand-in's
                ownShot = DojoService.dojoOf(player.m_20148_()) == null
                        && !DojoStore.get().dojos.containsKey(player.m_20148_().toString());
                shot = found(ownShot ? player : fake(lvl, "ProbeDesignShots"), "Probe Design Shots");
                set(shot, 1, 1, 1, 1);
                shot.upgrades.put(DojoCatalog.QUARTERS, 0);                 // the unbuilt marker first
                build(server, shot);
                DojoTrophies.onWarBoutWon(server, shot);                     // two lit plinths, four unlit
                DojoTrophies.onWarWon(server, shot, 1);
                DojoPlacer.finishNow();
                player.m_150110_().f_35934_ = true;
                player.m_143403_(net.minecraft.world.level.GameType.SPECTATOR);
                note.accept("V485 DESIGN SHOT prep: a basic Ki Masters dojo, rooms 1 (quarters unbuilt), two trophies: "
                        + pf(DojoWorld.ready(shot) && shot.builtSignature.contains("|t=1|")) + " | own=" + ownShot + " "
                        + shot.builtSignature + " plinths " + plinths(lvl, shot));
            } else if (arg.startsWith("state:")) {
                int t = Integer.parseInt(arg.substring(6));
                if (t == 1) {
                    set(shot, 1, 1, 1, 1);
                } else if (t == 2) {
                    set(shot, 2, 2, 2, 4);
                } else {
                    set(shot, 3, 3, 3, 6);
                }
                build(server, shot);
                List<String> bad = verify(lvl, DojoWorld.plotCorner(shot.plot), V484Hall.index(), levels(shot));
                note.accept("V485 DESIGN SHOT state " + t + " built (hall tier " + t + "), its spots as the generator "
                        + "says: " + pf(bad.isEmpty() && DojoWorld.ready(shot) && shot.builtSignature.contains("|t=" + t + "|"))
                        + " | " + shot.builtSignature + (bad.isEmpty() ? "" : " " + bad));
            } else if (arg.startsWith("view:")) {
                JsonArray v = V484Hall.index().getAsJsonObject("views").getAsJsonArray(arg.substring(5));
                double[] e = new double[6];
                for (int i = 0; i < 6; i++) {
                    e[i] = v.get(i).getAsDouble();
                }
                double[] w = DojoWorld.world(shot.plot, e[0], e[1] - 1.62, e[2]);
                double dx = e[3] - e[0], dy = e[4] - e[1], dz = e[5] - e[2];
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
                player.m_8999_(lvl, w[0], w[1], w[2], yaw, pitch);
                note.accept("V485 DESIGN SHOT view " + arg.substring(5) + " at " + String.format(java.util.Locale.ROOT,
                        "%.1f %.1f %.1f yaw %.0f pitch %.0f", w[0], w[1], w[2], yaw, pitch));
            } else if (arg.startsWith("page:")) {
                if (!ownShot) {
                    note.accept("V485 DESIGN SHOT page " + arg.substring(5) + ": SKIP (the probe player has its own dojo)");
                    return;
                }
                com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui.open(player, "dojo", "dojo_up:" + arg.substring(5));
                note.accept("V485 DESIGN SHOT page " + arg.substring(5) + " opened (its Now / After pictures re-rendered)");
            } else if (arg.equals("cleanup")) {
                player.m_143403_(net.minecraft.world.level.GameType.CREATIVE);
                if (shot != null) {
                    DojoStore.get().dojos.remove(shot.masterUuid);
                    DojoStore.get().markDirty();
                }
            }
        } catch (Throwable t) {
            note.accept("V485 DESIGN SHOT " + arg + " ERROR: FAIL | " + t);
        }
    }
}
