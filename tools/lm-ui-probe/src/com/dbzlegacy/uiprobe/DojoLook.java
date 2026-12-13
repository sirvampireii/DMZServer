package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 2026-12-13 dojo look rework, Phase 2 proof (-Duiprobe.only=dojolook, a real client): the dojo LM builds from the
 * shipped pieces, photographed at the angles of the approved Phase 1 renders (docs/dojo-visuals/pagoda_*), and walked.
 * <ul>
 *   <li>The states are the renders' showcase: Ki Masters, hall tier t, every part at level t, 2t rings (t = 1, 2, 3).</li>
 *   <li>{@link #CAMS} comes from DojoCams (tools/fx): each render's camera in plot coordinates and its field of view;
 *       the client takes each shot at that field of view ("uifov"). The shots are ui-rec-look-&lt;render name&gt;.png.</li>
 *   <li>At each state: the index's checks (V484Hall and V485Design's rule) and LM's own after-build check, and a walk:
 *       which standing cells a player can reach on foot from the Visit landing point over the placed blocks (step up
 *       one block, never onto a fence, wall or pane): every ring, every room's floor, the lofts, the training
 *       gallery, the balcony.</li>
 * </ul>
 */
public final class DojoLook {
    private DojoLook() {}

    /** Render name, hall tier, "eye x,y,z,look-at x,y,z" (plot coordinates), field of view. */
    static final String[][] CAMS = {
        {"pagoda_front_ki_t1", "1", "59.50,44.95,169.67,59.50,41.48,149.97", "70"},
        {"pagoda_d485_overlook_ki_t1", "1", "28.50,10.62,64.40,28.50,3.00,73.00", "84"},
        {"pagoda_d485_street_ki_t1", "1", "73.50,10.00,107.50,53.00,15.00,74.00", "84"},
        {"pagoda_int_training_ki_t1", "1", "33.50,4.62,66.50,25.50,4.00,80.00", "84"},
        {"pagoda_int_meditation_ki_t1", "1", "42.50,4.62,66.50,46.50,3.00,74.50", "84"},
        {"pagoda_int_trophy_ki_t1", "1", "72.50,4.62,66.50,72.50,4.00,83.00", "84"},
        {"pagoda_int_quarters_ki_t1", "1", "93.50,4.62,66.50,88.50,3.30,81.00", "84"},
        {"pagoda_int_hall_ki_t1", "1", "35.50,5.60,43.50,19.00,6.20,43.50", "70"},
        {"pagoda_int_rings_ki_t1", "1", "62.50,11.92,22.40,62.50,3.00,47.50", "84"},
        {"pagoda_int_balcony_ki_t1", "1", "27.50,10.62,22.30,44.00,11.50,19.50", "84"},
        {"pagoda_int_garden_ki_t1", "1", "32.50,5.20,97.50,55.00,5.50,84.00", "70"},
        {"pagoda_int_tealoft_ki_t1", "1", "43.50,10.62,66.30,47.50,9.00,83.00", "84"},
        {"pagoda_front_ki_t2", "2", "59.50,45.47,169.76,59.50,42.00,150.06", "70"},
        {"pagoda_d485_overlook_ki_t2", "2", "28.50,10.62,64.40,28.50,3.00,73.00", "84"},
        {"pagoda_d485_street_ki_t2", "2", "73.50,10.00,107.50,53.00,15.00,74.00", "84"},
        {"pagoda_front_ki_t3", "3", "59.50,46.50,169.93,59.50,43.03,150.23", "70"},
        {"pagoda_d485_overlook_ki_t3", "3", "28.50,10.62,64.40,28.50,3.00,73.00", "84"},
        {"pagoda_d485_street_ki_t3", "3", "73.50,10.00,107.50,53.00,15.00,74.00", "84"},
        {"pagoda_int_training_ki_t3", "3", "33.50,4.62,66.50,25.50,4.00,80.00", "84"},
        {"pagoda_int_meditation_ki_t3", "3", "42.50,4.62,66.50,46.50,3.00,74.50", "84"},
        {"pagoda_int_trophy_ki_t3", "3", "72.50,4.62,66.50,72.50,4.00,83.00", "84"},
        {"pagoda_int_quarters_ki_t3", "3", "93.50,4.62,66.50,88.50,3.30,81.00", "84"},
        {"pagoda_int_hall_ki_t3", "3", "35.50,5.60,43.50,19.00,6.20,43.50", "70"},
        {"pagoda_int_rings_ki_t3", "3", "62.50,11.92,22.40,62.50,3.00,47.50", "84"},
        {"pagoda_int_balcony_ki_t3", "3", "27.50,10.62,22.30,44.00,11.50,19.50", "84"},
        {"pagoda_int_garden_ki_t3", "3", "32.50,5.20,97.50,55.00,5.50,84.00", "70"},
        {"pagoda_int_tealoft_ki_t3", "3", "43.50,10.62,66.30,47.50,9.00,83.00", "84"},
        {"pagoda_int_meditation_focal_ki_t3", "3", "46.50,4.62,75.00,46.50,4.80,84.00", "75"},
        {"pagoda_int_quarters_focal_ki_t3", "3", "90.50,4.62,75.00,90.50,4.80,84.00", "75"},
        {"pagoda_int_trophy_focal_ki_t3", "3", "72.50,4.62,74.00,72.50,7.50,84.00", "80"},
        {"pagoda_int_training_focal_ki_t3", "3", "25.50,5.20,74.50,38.00,5.00,74.50", "80"}
    };

    static final String[][] FINAL;
    static {
        List<String[]> f = new ArrayList<>();
        f.add(new String[] {"look", "prep"});
        f.add(new String[] {"say", "uihidegui on"});
        f.add(new String[] {"wait", "20"});
        String tier = "";
        for (String[] c : CAMS) {
            boolean first = !c[1].equals(tier);
            if (first) {
                tier = c[1];
                f.add(new String[] {"look", "state:" + tier});
                f.add(new String[] {"look", "walk"});
            }
            f.add(new String[] {"look", "cam:" + c[2]});
            f.add(new String[] {"say", "uifov " + c[3]});
            f.add(new String[] {"wait", first ? "200" : "80"});
            f.add(new String[] {"say", "uiworldrecord look-" + c[0]});
            f.add(new String[] {"wait", "20"});
        }
        f.add(new String[] {"say", "uifov off"});
        f.add(new String[] {"look", "cleanup"});
        f.add(new String[] {"say", "uihidegui off"});
        f.add(new String[] {"wait", "40"});
        f.add(new String[] {"say", "uiquit"});
        FINAL = f.toArray(new String[0][]);
    }

    private static DojoStore.Dojo shot;

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    /** Without a real client: the three states, their checks and the walk (no shots). */
    public static void run(ServerPlayer player, Consumer<String> note) {
        for (String s : new String[] {"prep", "state:1", "walk", "state:2", "walk", "state:3", "walk", "cleanup"}) {
            step(player, s, note);
        }
    }

    static void step(ServerPlayer player, String arg, Consumer<String> note) {
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        try {
            if (arg.equals("prep")) {
                shot = V485Design.found(V485Design.fake(lvl, "ProbeLookShots"), "Probe Look Shots");
                player.m_150110_().f_35934_ = true;
                player.m_143403_(net.minecraft.world.level.GameType.SPECTATOR);
                server.m_6846_().m_11217_(12);   // the far shots (front, street) need the whole plot sent; back to 4 at cleanup
                note.accept("DOJO LOOK prep: a Ki Masters dojo for the shots: PASS | " + DojoLayout.get().sx + "x"
                        + DojoLayout.get().sy + "x" + DojoLayout.get().sz + " hall shape " + DojoLayout.get().hallVersion);
            } else if (arg.startsWith("state:")) {
                int t = Integer.parseInt(arg.substring(6));
                V485Design.set(shot, t, t, t, 2 * t);
                V485Design.build(server, shot);
                List<String> bad = V485Design.verify(lvl, DojoWorld.plotCorner(shot.plot), V484Hall.index(), V485Design.levels(shot));
                List<String> bad484 = V484Hall.verify(lvl, DojoWorld.plotCorner(shot.plot), V484Hall.index(), V484Hall.levels(t, t), null);
                String check = DojoWorld.LAST_CHECK.get(shot.masterUuid);
                note.accept("DOJO LOOK state " + t + " (hall tier " + t + ", every part " + t + ", " + 2 * t + " rings) built from "
                        + "the pieces, every index check as the generator says, LM's build check OK: "
                        + pf(bad.isEmpty() && bad484.isEmpty() && DojoWorld.ready(shot) && "OK".equals(check)
                                && shot.builtSignature.contains("|t=" + t + "|"))
                        + " | " + shot.builtSignature + " check=" + check + (bad.isEmpty() && bad484.isEmpty() ? "" : " " + bad + " " + bad484));
                note.accept("DOJO LOOK landing point blocks, tier " + t + ": " + around(lvl, DojoWorld.plotCorner(shot.plot)));
            } else if (arg.equals("walk")) {
                note.accept(walk(lvl));
            } else if (arg.startsWith("cam:")) {
                String[] p = arg.substring(4).split(",");
                double[] e = new double[6];
                for (int i = 0; i < 6; i++) {
                    e[i] = Double.parseDouble(p[i]);
                }
                double[] w = DojoWorld.world(shot.plot, e[0], e[1] - 1.62, e[2]);
                double dx = e[3] - e[0], dy = e[4] - e[1], dz = e[5] - e[2];
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
                player.m_8999_(lvl, w[0], w[1], w[2], yaw, pitch);
                note.accept("DOJO LOOK cam " + arg.substring(4) + String.format(java.util.Locale.ROOT, " yaw %.0f pitch %.0f", yaw, pitch));
            } else if (arg.equals("cleanup")) {
                player.m_143403_(net.minecraft.world.level.GameType.CREATIVE);
                server.m_6846_().m_11217_(4);
                if (shot != null) {
                    DojoStore.get().dojos.remove(shot.masterUuid);
                    DojoStore.get().markDirty();
                }
            }
        } catch (Throwable t) {
            note.accept("DOJO LOOK " + arg + " ERROR: FAIL | " + t);
        }
    }

    /** Doors and gates count as open: a player opens them. */
    static boolean open(ServerLevel lvl, BlockPos p) {
        BlockState st = lvl.m_8055_(p);
        if (st.m_60795_() || st.m_60812_(lvl, p).m_83281_()) {
            return true;
        }
        String id = V484Hall.blockId(st);
        return id.endsWith("_door") || id.endsWith("_fence_gate");
    }

    /** The blocks under, at and over the Visit landing point (and what stands in the 5 x 5 round it at feet height). */
    static String around(ServerLevel lvl, BlockPos c) {
        DojoLayout l = DojoLayout.get();
        int x = (int) Math.floor(l.spawn[0]), y = (int) l.spawn[1], z = (int) Math.floor(l.spawn[2]);
        StringBuilder b = new StringBuilder();
        for (int dy = -1; dy <= 1; dy++) {
            b.append(dy == -1 ? "below=" : dy == 0 ? " feet=" : " head=").append(V484Hall.blockId(lvl.m_8055_(c.m_7918_(x, y + dy, z))));
        }
        b.append(" | not air at feet height nearby:");
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                BlockState st = lvl.m_8055_(c.m_7918_(x + dx, y, z + dz));
                if (!st.m_60795_()) {
                    b.append(' ').append(dx).append(',').append(dz).append('=').append(V484Hall.blockId(st));
                }
            }
        }
        return b.toString();
    }

    static boolean perch(ServerLevel lvl, BlockPos p) {
        String id = V484Hall.blockId(lvl.m_8055_(p));
        return id.contains("fence") || id.endsWith("_wall") || id.contains("pane") || id.contains("bars");
    }

    /** The on-foot walk from the Visit landing point over the placed plot: which places it reaches. */
    static String walk(ServerLevel lvl) {
        DojoLayout l = DojoLayout.get();
        BlockPos c = DojoWorld.plotCorner(shot.plot);
        int sx = l.sx, sy = l.sy, sz = l.sz;
        boolean[] seen = new boolean[sx * sy * sz];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        int x0 = (int) Math.floor(l.spawn[0]), y0 = (int) Math.floor(l.spawn[1]), z0 = (int) Math.floor(l.spawn[2]);
        q.add(new int[] {x0, y0, z0});
        seen[(y0 * sz + z0) * sx + x0] = true;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int n = 0;
        while (!q.isEmpty()) {
            int[] p = q.poll();
            n++;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int dy = 1; dy >= -3; dy--) {
                    int x = p[0] + d[0], y = p[1] + dy, z = p[2] + d[1];
                    if (x < 0 || z < 0 || y < 1 || x >= sx || z >= sz || y >= sy - 1) {
                        continue;
                    }
                    int i = (y * sz + z) * sx + x;
                    if (seen[i]) {
                        continue;
                    }
                    if (!open(lvl, m.m_122178_(c.m_123341_() + x, c.m_123342_() + y, c.m_123343_() + z))
                            || !open(lvl, m.m_122178_(c.m_123341_() + x, c.m_123342_() + y + 1, c.m_123343_() + z))) {
                        continue;
                    }
                    BlockPos below = new BlockPos(c.m_123341_() + x, c.m_123342_() + y - 1, c.m_123343_() + z);
                    if (open(lvl, below) || perch(lvl, below)) {
                        continue;
                    }
                    // going up a block needs headroom over where you stand; going down, the cells you drop through
                    if (dy == 1 && !open(lvl, new BlockPos(c.m_123341_() + p[0], c.m_123342_() + p[1] + 2, c.m_123343_() + p[2]))) {
                        continue;
                    }
                    seen[i] = true;
                    q.add(new int[] {x, y, z});
                    break;
                }
            }
        }
        Map<String, Boolean> got = new LinkedHashMap<>();
        for (int k = 0; k < Math.min(2 * Integer.parseInt(shot.builtSignature.replaceAll(".*\\|t=(\\d)\\|.*", "$1")), l.rings.size()); k++) {
            int[] r = l.rings.get(k);
            got.put("ring " + (k + 1), any(seen, l, r[0] - 3, l.floorY, r[1] - 3, r[0] + 3, l.floorY, r[1] + 3));
        }
        for (String part : new String[] {"training_hall", "meditation", "trophy_hall", "quarters"}) {
            int[] b = l.boxes.get(part).get(0);
            got.put(part, any(seen, l, b[0], l.floorY, b[2], b[3], l.floorY, b[5]));
        }
        for (String up : new String[] {"meditation_upper", "quarters_upper", "training_hall_upper"}) {
            int[] b = l.boxes.get(up).get(0);
            got.put(up.replace("_upper", up.startsWith("training") ? " gallery" : " loft"), any(seen, l, b[0], b[1], b[2], b[3], b[1] + 1, b[5]));
        }
        got.put("balcony (the spectate point)", any(seen, l, (int) Math.floor(l.spectate[0]) - 1, (int) Math.floor(l.spectate[1]),
                (int) Math.floor(l.spectate[2]) - 1, (int) Math.floor(l.spectate[0]) + 1, (int) Math.floor(l.spectate[1]), (int) Math.floor(l.spectate[2]) + 1));
        boolean all = !got.containsValue(false);
        List<String> miss = new ArrayList<>();
        got.forEach((k, v) -> {
            if (!v) {
                miss.add(k);
            }
        });
        return "DOJO LOOK walk from the Visit landing point (on foot, the placed blocks): every ring, room, loft, the "
                + "training gallery and the balcony reached: " + pf(all) + " | " + n + " standing cells, " + got.size()
                + " places" + (miss.isEmpty() ? "" : ", not reached: " + miss);
    }

    static boolean any(boolean[] seen, DojoLayout l, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    if (x >= 0 && z >= 0 && y >= 0 && x < l.sx && z < l.sz && y < l.sy && seen[(y * l.sz + z) * l.sx + x]) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
