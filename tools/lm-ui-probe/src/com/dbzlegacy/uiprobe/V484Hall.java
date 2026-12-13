package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLook;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * LM 4.8.4 Parts E and K probe (test only): the mezzanine and the garden, read back from the placed blocks.
 *
 * <p>The checks come from the plot index DojoKit exported ({@code checks}: a named spot, the part that builds it, from
 * which level, what block it must be), so the probe tests exactly what the generator claims to have built. A stand-in
 * master's Ki Masters dojo is built (every build finished at once with {@link DojoPlacer#finishNow()}) with every room at
 * level 3 and the garden at 1, 2 and 3, then every room and the garden back to 0 (the downgrade path: a room's upper box
 * must be cleared with it). Also: the both-floor text map, the 45 garden pieces, the layout self-test, the six trophy
 * plinth spots kept clear, and an old (pre-mezzanine) build signature rebuilding once.
 *
 * <p>{@link #FINAL} is the screenshot script for {@code -Duiprobe.only=v484hall}: the real probe client is moved
 * (spectator mode, HUD hidden) to the index's viewpoints and records {@code ui-rec-hall-*.png}.
 *
 * <p>Lines: {@code V484 HALL <what>: PASS|FAIL | detail}.
 */
public final class V484Hall {
    private V484Hall() {}

    static final String[] ROOMS = {DojoCatalog.TRAINING, DojoCatalog.MEDITATION, DojoCatalog.TROPHY, DojoCatalog.QUARTERS};

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    static JsonObject index() {
        try (InputStream in = DojoLayout.class.getClassLoader().getResourceAsStream(DojoLayout.INDEX)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    static DojoStore.Dojo found(ServerLevel lvl, String name) {
        ServerPlayer m = net.minecraftforge.common.util.FakePlayerFactory.get(lvl, new com.mojang.authlib.GameProfile(
                java.util.UUID.nameUUIDFromBytes(("uiprobe484hall:" + name).getBytes(StandardCharsets.UTF_8)), name));
        var store = DojoStore.get();
        var d = new DojoStore.Dojo();
        d.masterUuid = m.m_20148_().toString();
        d.masterName = name;
        d.name = "Probe Mezzanine Hall";
        d.open = true;
        d.style = "KI";
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, DojoCatalog.MAX_ARENAS);
        store.dojos.put(d.masterUuid, d);
        return d;
    }

    static void set(DojoStore.Dojo d, int rooms, int spectator, int garden) {
        for (String r : ROOMS) {
            d.upgrades.put(r, rooms);
        }
        d.upgrades.put(DojoCatalog.SPECTATOR, spectator);
        d.upgrades.put(DojoCatalog.GARDEN, garden);
    }

    static void build(net.minecraft.server.MinecraftServer server, DojoStore.Dojo d) {
        DojoWorld.ensureBuilt(server, d);
        DojoPlacer.finishNow();
    }

    static String blockId(BlockState st) {
        var k = ForgeRegistries.BLOCKS.getKey(st.m_60734_());
        return k == null ? "?" : k.toString();
    }

    static boolean matches(BlockState st, String want) {
        String id = blockId(st);
        return switch (want) {
            case "air" -> st.m_60795_();
            case "solid" -> !st.m_60795_();
            default -> want.startsWith("!") ? !id.contains(want.substring(1)) : id.contains(want);
        };
    }

    /** Every index check against the placed blocks for the levels {@code lv} (part id to level); failures listed. */
    static List<String> verify(ServerLevel lvl, BlockPos corner, JsonObject idx, Map<String, Integer> lv, String only) {
        List<String> bad = new ArrayList<>();
        for (JsonElement el : idx.getAsJsonArray("checks")) {
            JsonObject c = el.getAsJsonObject();
            String part = c.get("part").getAsString();
            if (only != null && !only.equals(part.equals("garden") ? "garden" : "hall")) {
                continue;
            }
            int need = c.get("level").getAsInt();
            JsonArray at = c.getAsJsonArray("at");
            BlockState st = lvl.m_8055_(corner.m_7918_(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()));
            int have = part.equals("hall") ? 99 : lv.getOrDefault(part, 0);
            boolean present = matches(st, c.get("block").getAsString());
            boolean want = need == 0 || have >= need;
            if (present != want) {
                bad.add(c.get("id").getAsString() + (want ? " missing" : " should be gone") + " (" + blockId(st) + ")");
            }
        }
        return bad;
    }

    static Map<String, Integer> levels(int rooms, int garden) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String r : new String[] {"training_hall", "meditation", "trophy_hall", "quarters"}) {
            m.put(r, rooms);
        }
        m.put("garden", garden);
        return m;
    }

    public static void run(ServerPlayer player, Consumer<String> note) {
        var server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        DojoLayout l = DojoLayout.get();
        JsonObject idx = index();
        if (lvl == null || l == null || idx == null) {
            note.accept("V484 HALL the dojo world, layout and index are loaded: FAIL");
            return;
        }
        // ---- the layout: self-test, taller hall, upper boxes, the 45 garden pieces, the plinth spots
        String self = DojoLayout.selfTest();
        note.accept("V484 HALL layout self-test passes after the re-export: " + pf(self.startsWith("OK")) + " | " + self);
        boolean boxes = true;
        for (String r : new String[] {"training_hall", "meditation", "trophy_hall", "quarters"}) {
            boxes &= l.boxes.containsKey(r + "_upper") && l.boxes.get(r).size() == 1
                    && l.boxes.get(r).get(0)[4] < l.boxes.get(r + "_upper").get(0)[1];
        }
        note.accept("V484 HALL raised hall (hall shape " + l.hallVersion + ", floor " + l.floorY + ", ceiling " + l.ceilY
                + ", plot " + l.sx + "x" + l.sy + "x" + l.sz + "), each room's ground box with an upper box over it: "
                + pf(l.hallVersion >= 2 && l.ceilY - l.floorY >= 15 && boxes));   // 4.8.5: shape 3
        int pieces = 0;
        List<String> missing = new ArrayList<>();
        for (int t = 1; t <= 3; t++) {
            for (String st : new String[] {"none", "ki", "melee", "strike", "evasion"}) {
                for (int g = 1; g <= 3; g++) {
                    String key = "t" + t + "_" + st + "/garden_" + g;
                    boolean ok = l.pieces.containsKey(key)
                            && DojoLayout.class.getClassLoader().getResource(DojoLayout.STRUCTURES + key + ".nbt") != null;
                    pieces += ok ? 1 : 0;
                    if (!ok) {
                        missing.add(key);
                    }
                }
            }
        }
        note.accept("V484 HALL all 45 garden pieces are in the jar and the index: " + pf(pieces == 45) + " | " + pieces
                + (missing.isEmpty() ? "" : " missing " + missing));
        note.accept("V484 HALL the index has six trophy plinth spots and their plaques: "
                + pf(idx.getAsJsonArray("trophyPlinths").size() == 6 && idx.getAsJsonArray("trophyPlaques").size() == 6));

        DojoStore.Dojo d = found(lvl, "ProbeHallMaster");
        try {
            // ---- the text map, both floors
            set(d, 1, 1, 1);
            d.upgrades.put(DojoCatalog.QUARTERS, 0);
            List<String> map = DojoWorld.mapLines(d, DojoCatalog.MEDITATION, true);
            String txt = String.join(" / ", map).replaceAll("§.", "");
            note.accept("V484 HALL the text map shows both floors (upper: balcony, walkway, gallery, tea room, trophies "
                    + "open above, elite desks; ground: rings, rooms, garden): "
                    + pf(txt.startsWith(DojoWorld.UPPER_FLOOR) && txt.contains(DojoWorld.GROUND_FLOOR)
                            && txt.indexOf("[Walkway]") < txt.indexOf(DojoWorld.GROUND_FLOOR) && txt.contains("[Balcony]")
                            && txt.contains("[Gallery]") && txt.contains("[Trophies, open above]")
                            && txt.contains("[Elite desks - empty]") && txt.contains("[Ring 6]") && txt.contains("[Garden]"))
                    + " | " + txt);
            note.accept("V484 HALL the starred upgrade is marked on both floors (meditation: tea room and the room): "
                    + pf(txt.contains("*Tea room*") && txt.contains("*Meditation*")));

            // ---- built: every room 3, garden 1 / 2 / 3
            set(d, 3, 3, 1);
            build(server, d);
            BlockPos c = DojoWorld.plotCorner(d.plot);
            for (int g = 1; g <= 3; g++) {
                if (g > 1) {
                    d.upgrades.put(DojoCatalog.GARDEN, g);
                    build(server, d);
                }
                List<String> bad = verify(lvl, c, idx, levels(3, g), null);
                note.accept("V484 HALL rooms at 3, garden " + g + ": every mezzanine and garden spot as the generator says"
                        + " (walkway, stairs, east gallery to the balcony, training gallery, tea room, elite desks, "
                        + "double-height trophy hall with war banners, doors open; garden adds by level): "
                        + pf(bad.isEmpty() && DojoWorld.ready(d)) + (bad.isEmpty() ? "" : " | " + bad));
                note.accept("V484 HALL garden " + g + ": the build check passes (Visit landing point clear): "
                        + pf("OK".equals(DojoWorld.LAST_CHECK.get(d.masterUuid))) + " | "
                        + DojoWorld.LAST_CHECK.get(d.masterUuid));
            }
            // the trophy plinth spots hold only LM's plinths (no trophies earned on this dojo). 4.8.5 D5: every
            // trophy has a plinth now; unearned it is the unlit one (polished blackstone, a locked plaque), with the
            // two cells above it clear
            boolean clear = true;
            for (JsonElement p : idx.getAsJsonArray("trophyPlinths")) {
                JsonArray a = p.getAsJsonArray();
                BlockPos at = c.m_7918_(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
                clear &= blockId(lvl.m_8055_(at)).equals("minecraft:polished_blackstone")
                        && lvl.m_8055_(at.m_6630_(1)).m_60795_() && lvl.m_8055_(at.m_6630_(2)).m_60795_()
                        && blockId(lvl.m_8055_(at.m_122012_())).contains("wall_sign");
            }
            note.accept("V484 HALL the six trophy plinth spots hold only LM's unlit plinths and their plaques (the cells "
                    + "above clear) in a masterwork trophy hall: " + pf(clear));

            // ---- downgrade: rooms and garden back to 0 clear their upper boxes and the garden
            set(d, 0, 0, 0);
            build(server, d);
            List<String> bad = verify(lvl, c, idx, levels(0, 0), null);
            note.accept("V484 HALL every room and the garden taken back to 0: lofts, gallery, banners, pond, posts "
                    + "gone, the walkway and stairs stay: " + pf(bad.isEmpty() && DojoWorld.ready(d))
                    + (bad.isEmpty() ? "" : " | " + bad));

            // ---- a dojo built before the mezzanine (no hall part in its signature) rebuilds once, whole
            set(d, 1, 1, 1);
            build(server, d);
            String sig = DojoState.of(d).signature();
            d.builtSignature = sig.substring(0, sig.lastIndexOf("|h="));
            // 4.8.16: an older hall shape waits for its master (DojoLook); a build check alone rebuilds nothing.
            d.lookHall = 0;
            DojoWorld.ensureBuilt(server, d);
            boolean waited = !DojoPlacer.busy(d.masterUuid) && DojoLook.pending(d);
            note.accept("V484 HALL ... it waits for its master's confirm (4.8.16 new-look gate): " + pf(waited));
            d.lookHall = l.hallVersion;   // what DojoLook.confirm stores
            DojoWorld.ensureBuilt(server, d);
            boolean busy = DojoPlacer.busy(d.masterUuid);
            DojoPlacer.finishNow();
            List<String> bad2 = verify(lvl, c, idx, levels(1, 1), null);
            note.accept("V484 HALL an old build (signature without the hall shape) rebuilds once to the new hall: "
                    + pf(busy && DojoWorld.ready(d) && d.builtSignature.endsWith("|h=" + l.hallVersion) && bad2.isEmpty())
                    + " | " + d.builtSignature + (bad2.isEmpty() ? "" : " " + bad2));
            DojoWorld.ensureBuilt(server, d);
            note.accept("V484 HALL ... and not again: " + pf(!DojoPlacer.busy(d.masterUuid)));
        } catch (Throwable t) {
            note.accept("V484 HALL ERROR: FAIL | " + t);
        } finally {
            DojoPlacer.finishNow();
            DojoStore.get().dojos.remove(d.masterUuid);
            DojoStore.get().markDirty();
        }
    }

    // ------------------------------------------------------------------ screenshots on the real client
    /** The FINAL script for -Duiprobe.only=v484hall: in-game shots of the mezzanine and of the garden at 1, 2, 3. */
    static final String[][] FINAL = {
        {"hall", "prep"}, {"say", "uihidegui on"}, {"wait", "20"},
        {"hall", "view:walkway"}, {"wait", "120"}, {"say", "uiworldrecord hall-mezz-walkway"}, {"wait", "20"},
        {"hall", "view:front"}, {"wait", "80"}, {"say", "uiworldrecord hall-mezz-from-floor"}, {"wait", "20"},
        {"hall", "view:tea"}, {"wait", "80"}, {"say", "uiworldrecord hall-tea-loft"}, {"wait", "20"},
        {"hall", "view:desks"}, {"wait", "80"}, {"say", "uiworldrecord hall-elite-desks"}, {"wait", "20"},
        {"hall", "view:trophy"}, {"wait", "80"}, {"say", "uiworldrecord hall-trophy-double-height"}, {"wait", "20"},
        {"hall", "view:gallery"}, {"wait", "80"}, {"say", "uiworldrecord hall-training-gallery"}, {"wait", "20"},
        {"hall", "view:link"}, {"wait", "80"}, {"say", "uiworldrecord hall-balcony-link"}, {"wait", "20"},
        {"hall", "garden:1"}, {"hall", "view:garden_se"}, {"wait", "160"}, {"say", "uiworldrecord hall-garden1-se"}, {"wait", "20"},
        {"hall", "view:garden_nw"}, {"wait", "120"}, {"say", "uiworldrecord hall-garden1-nw"}, {"wait", "20"},
        {"hall", "view:garden_front"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden1-front"}, {"wait", "20"},
        {"hall", "view:garden_west"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden1-west"}, {"wait", "20"},
        {"hall", "view:garden_east"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden1-east"}, {"wait", "20"},
        {"hall", "garden:2"}, {"hall", "view:garden_se"}, {"wait", "160"}, {"say", "uiworldrecord hall-garden2-se"}, {"wait", "20"},
        {"hall", "view:garden_nw"}, {"wait", "120"}, {"say", "uiworldrecord hall-garden2-nw"}, {"wait", "20"},
        {"hall", "view:garden_east"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden2-east"}, {"wait", "20"},
        {"hall", "view:garden_front"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden2-front"}, {"wait", "20"},
        {"hall", "garden:3"}, {"hall", "view:garden_se"}, {"wait", "160"}, {"say", "uiworldrecord hall-garden3-se"}, {"wait", "20"},
        {"hall", "view:garden_nw"}, {"wait", "120"}, {"say", "uiworldrecord hall-garden3-nw"}, {"wait", "20"},
        {"hall", "view:garden_front"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden3-front"}, {"wait", "20"},
        {"hall", "view:garden_west"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden3-west-yard"}, {"wait", "20"},
        {"hall", "view:garden_east"}, {"wait", "80"}, {"say", "uiworldrecord hall-garden3-east"}, {"wait", "20"},
        {"hall", "cleanup"}, {"say", "uihidegui off"}, {"wait", "40"}, {"say", "uiquit"},
    };

    private static DojoStore.Dojo shotDojo;

    /** One FINAL "hall" step on the probe player. */
    static void step(ServerPlayer player, String arg, Consumer<String> note) {
        var server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        try {
            if (arg.equals("prep")) {
                shotDojo = found(lvl, "ProbeShotMaster");
                set(shotDojo, 3, 3, 1);
                build(server, shotDojo);
                player.m_150110_().f_35934_ = true;
                player.m_143403_(net.minecraft.world.level.GameType.SPECTATOR);
                note.accept("V484 HALL SHOT prep: a masterwork Ki Masters dojo, every room 3, garden 1: "
                        + pf(DojoWorld.ready(shotDojo)) + " | " + shotDojo.builtSignature);
            } else if (arg.startsWith("garden:")) {
                shotDojo.upgrades.put(DojoCatalog.GARDEN, Integer.parseInt(arg.substring(7)));
                build(server, shotDojo);
                List<String> bad = verify(lvl, DojoWorld.plotCorner(shotDojo.plot), index(),
                        levels(3, Integer.parseInt(arg.substring(7))), "garden");
                note.accept("V484 HALL SHOT " + arg + " built, its spots as the generator says: " + pf(bad.isEmpty()
                        && DojoWorld.ready(shotDojo)) + (bad.isEmpty() ? "" : " | " + bad));
            } else if (arg.startsWith("view:")) {
                JsonArray v = index().getAsJsonObject("views").getAsJsonArray(arg.substring(5));
                double[] e = new double[6];
                for (int i = 0; i < 6; i++) {
                    e[i] = v.get(i).getAsDouble();
                }
                double[] w = DojoWorld.world(shotDojo.plot, e[0], e[1] - 1.62, e[2]);
                double dx = e[3] - e[0], dy = e[4] - e[1], dz = e[5] - e[2];
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
                player.m_8999_(lvl, w[0], w[1], w[2], yaw, pitch);
                note.accept("V484 HALL SHOT view " + arg.substring(5) + " at " + String.format(java.util.Locale.ROOT,
                        "%.1f %.1f %.1f yaw %.0f pitch %.0f", w[0], w[1], w[2], yaw, pitch));
            } else if (arg.equals("cleanup")) {
                player.m_143403_(net.minecraft.world.level.GameType.CREATIVE);
                if (shotDojo != null) {
                    DojoStore.get().dojos.remove(shotDojo.masterUuid);
                    DojoStore.get().markDirty();
                }
            }
        } catch (Throwable t) {
            note.accept("V484 HALL SHOT " + arg + " ERROR: FAIL | " + t);
        }
    }
}
