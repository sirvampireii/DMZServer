import java.io.File;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 2026-12-13 dojo look rework, Phase 2: the light and block-entity numbers of the dojo DojoKit ships, against the plots
 * of before the rework (Phase 1's InteriorMock retired into this; its mockup pictures stay in docs/dojo-visuals).
 * <pre>
 *   DojoStats compare &lt;halls t1,t2,t3&gt; &lt;layout.json&gt; &lt;before dir&gt; &lt;out.txt&gt; [-legacy a.nbt,...]
 *       per hall tier, the Ki showcase (tier t, every room at level t) built now against &lt;before dir&gt;/today_ki_tN.nbt
 *       (the plot origin/main's DojoKit built) and, when there, &lt;before dir&gt;/new_ki_tN.nbt (the Phase 1 mockup the
 *       owner approved): floor cells lit below 8 and lit 0 per room, block entities per room, BuildLint's whole-plot
 *       DARK, the balcony's sightlines to the rings, and how many cells differ from the mockup
 *   DojoStats dark &lt;halls&gt; &lt;layout.json&gt; &lt;out.txt&gt; [-legacy ...]
 *       every style at every hall tier, rooms at levels 1-3 and a new dojo: inside floor cells at light 0 (must be none)
 *   DojoStats carpet &lt;out.txt&gt;
 *       the offline light check of a light block under a carpet (BlockRender's light engine, as BuildLint uses)
 * </pre>
 */
public final class DojoStats {
    private DojoStats() {}

    static Structure[] HALLS;
    static DojoKit.Layout L;

    public static void main(String[] a) throws Exception {
        if (a[0].equals("cell")) {                      // debug: cell <piece dir> x y0 y1 z: each shipped piece's blocks there
            File[] fs = new File(a[1]).listFiles((d, n) -> n.endsWith(".nbt"));
            java.util.Arrays.sort(fs);
            int x = Integer.parseInt(a[2]), y0 = Integer.parseInt(a[3]), y1 = Integer.parseInt(a[4]), z = Integer.parseInt(a[5]);
            String idx = a.length > 6 ? Files.readString(new File(a[6]).toPath()) : "";   // index.json: piece offsets
            for (File f : fs) {
                Structure s = Structure.load(f);
                String key = "\"" + new File(a[1]).getName() + "/" + f.getName().replace(".nbt", "") + "\"";
                int ox = 0, oy = 0, oz = 0, at = idx.indexOf(key);
                if (at >= 0) {
                    String[] o = idx.substring(idx.indexOf('[', at) + 1, idx.indexOf(']', at)).split(",");
                    ox = Integer.parseInt(o[0].trim()); oy = Integer.parseInt(o[1].trim()); oz = Integer.parseInt(o[2].trim());
                }
                StringBuilder b = new StringBuilder(f.getName());
                for (int y = y0; y <= y1; y++) {
                    int lx = x - ox, ly = y - oy, lz = z - oz;
                    boolean in = lx >= 0 && ly >= 0 && lz >= 0 && lx < s.sx && ly < s.sy && lz < s.sz;
                    b.append("  y").append(y).append('=').append(!in ? "-" : s.isVoid(lx, ly, lz) ? "VOID" : s.get(lx, ly, lz));
                }
                System.out.println(b);
            }
            return;
        }
        if (a.length >= 2 && a[0].equals("carpet")) { carpet(a[1]); return; }
        if (a.length < 4) { System.out.println("usage: DojoStats compare <halls> <layout.json> <before dir> <out.txt> | dark <halls> <layout.json> <out.txt> | carpet <out.txt>"); System.exit(2); }
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[2]).toPath())).read());
        L = DojoKit.Layout.of(recipe);
        BuildStyle.lib();
        DojoKit.LIB = new BlockLib(BlockLib.mods());
        LIBINFO = BlockLib.library();
        HALLS = new Structure[3];
        String[] hf = a[1].split(",");
        for (int t = 1; t <= 3; t++) {
            HALLS[t - 1] = Structure.load(new File(hf[t - 1]));
            DetailKit.weather(HALLS[t - 1], 0.25, 68 + t);
        }
        for (int i = 3; i < a.length - 1; i++)
            if (a[i].equals("-legacy")) {
                String[] lf = a[i + 1].split(",");
                DojoKit.LEGACY = new Structure[lf.length];
                for (int j = 0; j < lf.length; j++) DojoKit.LEGACY[j] = Structure.load(new File(lf[j]));
            }
        DojoKit.frame(HALLS, L.margin);
        if (a[0].equals("dark")) { darkAll(a[3]); return; }
        if (a[0].equals("where")) {                     // debug: the light-0 floor cells of one state, foundation x / z
            DojoKit k = DojoKit.built(HALLS, L, DojoKit.State.parse(a[3]));
            BuildLint l = new BuildLint(k.s, DojoKit.LIB);
            Map<String, Integer> rows = new TreeMap<>();
            for (int y = 1; y < k.s.sy - 1; y++) for (int z = 0; z < k.s.sz; z++) for (int x = 0; x < k.s.sx; x++) {
                if (!k.s.isAirOrVoid(x, y, z) || k.s.isVoid(x, y, z) || !l.floorAt(x, y, z)) continue;
                int[] lt = l.light.lightAt(x, y, z);
                if (lt[0] < 12 && Math.max(lt[0], lt[1]) == 0) rows.merge(String.format(Locale.ROOT, "y %2d z %3d", y, z - k.fz), 1, Integer::sum);
                if (lt[0] < 12 && Math.max(lt[0], lt[1]) == 0) System.out.println("L0 " + (x - k.fx) + " " + y + " " + (z - k.fz));
            }
            return;
        }
        File before = new File(a[3]);
        StringBuilder b = new StringBuilder();
        for (int t = 1; t <= 3; t++) {
            DojoKit k = DojoKit.built(HALLS, L, DojoKit.State.showcase("ki", t));
            Structure old = load(before, "today_ki_t" + t + ".nbt"), mock = load(before, "new_ki_t" + t + ".nbt");
            b.append(stats(old, mock, k, t)).append('\n');
        }
        Files.writeString(new File(a[4]).toPath(), b.toString());
        System.out.print(b);
    }

    static Structure load(File dir, String name) throws Exception {
        for (File f : new File[]{new File(dir, name), new File(new File(dir, "t2"), name)})
            if (f.isFile()) return Structure.load(f);
        return null;
    }

    static String stats(Structure old, Structure mock, DojoKit kn, int t) throws Exception {
        StringBuilder b = new StringBuilder();
        b.append(String.format(Locale.ROOT, "Ki showcase, hall tier %d, every room level %d (before the rework vs shipped now)%n", t, t));
        Map<String, int[]> regions = regions(kn);
        int[][] dOld = old == null ? null : dark(old, regions), dNew = dark(kn.s, regions);
        b.append(String.format(Locale.ROOT, "%-14s %22s %22s %16s%n", "region", "floor cells <8 (b/now)", "light-0 cells (b/now)", "block ents (b/now)"));
        int i = 0, sumO = 0, sumN = 0;
        for (String r : regions.keySet()) {
            int teO = old == null ? -1 : te(old, regions.get(r)), teN = te(kn.s, regions.get(r));
            int o0 = dOld == null ? -1 : dOld[i][0], o1 = dOld == null ? -1 : dOld[i][1];
            b.append(String.format(Locale.ROOT, "%-14s %10d / %-10d %10d / %-10d %7d / %-7d%n", r, o0, dNew[i][0], o1, dNew[i][1], teO, teN));
            sumO += Math.max(0, o0); sumN += dNew[i][0];
            i++;
        }
        int[] wo = old == null ? new int[]{-1, -1} : wholeDark(old), wn = wholeDark(kn.s);
        b.append(String.format(Locale.ROOT, "whole plot (BuildLint DARK, floor below 8 inside): before %d, now %d; light-0 floor cells inside: before %d, now %d%n",
                wo[0], wn[0], wo[1], wn[1]));
        b.append(String.format(Locale.ROOT, "hall + rooms + lofts + balcony total below 8: before %d, now %d%n", sumO, sumN));
        if (old != null) b.append(sightlines(old, kn, "before"));
        b.append(sightlines(kn.s, kn, "now"));
        if (mock != null) b.append(mockDiff(mock, kn));
        return b.toString();
    }

    /** Cells where the shipped plot differs from the approved Phase 1 mockup, by what each holds (air and structure
     *  void count as one). */
    static String mockDiff(Structure mock, DojoKit k) {
        Structure s = k.s;
        if (mock.sx != s.sx || mock.sz != s.sz) return "mockup: a different plot size\n";
        Map<String, Integer> kinds = new TreeMap<>();
        int n = 0, in = 0;
        for (int y = 0; y < Math.max(mock.sy, s.sy); y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            boolean ma = y >= mock.sy || mock.isAirOrVoid(x, y, z), sa = y >= s.sy || s.isAirOrVoid(x, y, z);
            if (ma && sa) continue;
            String m = y >= mock.sy ? "air" : Structure.name(mock.get(x, y, z)), v = y >= s.sy ? "air" : Structure.name(s.get(x, y, z));
            if (!ma && !sa && mock.get(x, y, z).equals(s.get(x, y, z))) continue;
            n++;
            if (y <= k.ceilY && x > k.fx + L.hall[0] && x < k.fx + L.hall[2] && z > k.fz + L.hall[1] && z < k.fz + L.hall[3]) in++;
            kinds.merge(m.replace("minecraft:", "") + " -> " + v.replace("minecraft:", ""), 1, Integer::sum);
        }
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "against the approved mockup: %d cells differ (plot height %d -> %d), %d of them inside the hall below its ceiling%n", n, mock.sy, s.sy, in));
        kinds.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(14)
                .forEach(e -> b.append(String.format(Locale.ROOT, "    %6d  %s%n", e.getValue(), e.getKey())));
        return b.toString();
    }

    /** Every style at every hall tier, rooms at 1-3 (and the garden, the balcony), and a new dojo: light-0 inside. */
    static void darkAll(String outFile) throws Exception {
        StringBuilder b = new StringBuilder("Inside floor cells at light 0 (BuildLint's floor rule, no sky), every state DojoKit exports whole:\n");
        int worst = 0;
        Map<String, DojoKit.State> states = new LinkedHashMap<>();
        states.put("new dojo", DojoKit.State.start());
        for (int t = 1; t <= 3; t++)
            for (String style : new String[]{"none", "ki", "melee", "strike", "evasion"})
                for (int lv = 0; lv <= 3; lv++) {
                    DojoKit.State st = DojoKit.bare(style, t);
                    st.arenas = 2 * t;
                    for (String p : DojoKit.State.PARTS) st.lv.put(p, lv);
                    states.put(String.format(Locale.ROOT, "t%d %-8s all %d", t, style, lv), st);
                }
        for (Map.Entry<String, DojoKit.State> e : states.entrySet()) {
            DojoKit k = DojoKit.built(HALLS, L, e.getValue());
            int[] w = wholeDark(k.s);
            worst = Math.max(worst, w[1]);
            b.append(String.format(Locale.ROOT, "  %-22s below 8: %5d   light 0: %d%s%n", e.getKey(), w[0], w[1], w[1] > 0 ? "  e.g. " + LAST0 : ""));
        }
        b.append(worst == 0 ? "RESULT: every inside floor is lit (light 1 or more)\n" : "RESULT: light-0 floor cells remain\n");
        Files.writeString(new File(outFile).toPath(), b.toString());
        System.out.print(b);
    }

    /** Regions {x0, y0, z0, x1, y1, z1} in plot coordinates. */
    static Map<String, int[]> regions(DojoKit k) {
        Map<String, int[]> m = new LinkedHashMap<>();
        int fx = k.fx, fz = k.fz, y = k.floorY, my = k.mezzY();
        m.put("rings hall", new int[]{fx + L.hall[0] + 1, y, fz + L.hall[1] + 1, fx + L.hall[2] - 1, my - 1, fz + L.wingZ - 1});
        for (Map.Entry<String, int[]> e : L.rooms.entrySet()) {
            int[] r = e.getValue();
            boolean tall = DojoKit.tall(e.getKey());
            m.put(e.getKey(), new int[]{fx + r[0], y, fz + L.wingZ + 1, fx + r[1], tall ? k.ceilY - 1 : my - 1, fz + L.hall[3] - 1});
            if (!tall) m.put(e.getKey() + " loft", new int[]{fx + r[0], my + 1, fz + L.wingZ + 1, fx + r[1], my + 4, fz + L.hall[3] - 1});
        }
        m.put("balcony", new int[]{fx + L.hall[0] + 1, my + 1, fz + L.balconyZ[0], fx + L.hall[2] - 1, my + 4, fz + L.balconyZ[1]});
        return m;
    }

    /** Per region: floor cells (a standing spot with 2 free cells over solid ground, no sky) lit below 8, and lit 0. */
    static int[][] dark(Structure s, Map<String, int[]> regions) throws Exception {
        BuildLint l = new BuildLint(s, DojoKit.LIB);
        int[][] out = new int[regions.size()][2];
        int i = 0;
        for (int[] r : regions.values()) {
            for (int yy = r[1]; yy <= r[4]; yy++)
                for (int z = r[2]; z <= r[5]; z++)
                    for (int x = r[0]; x <= r[3]; x++) {
                        if (!s.isAirOrVoid(x, yy, z) && !Structure.name(s.get(x, yy, z)).endsWith("carpet")) continue;
                        if (!l.floorAt(x, yy, z)) continue;
                        int[] lt = l.light.lightAt(x, yy, z);
                        if (lt[0] >= 12) continue;
                        int lv = Math.max(lt[0], lt[1]);
                        if (lv < 8) out[i][0]++;
                        if (lv == 0) out[i][1]++;
                    }
            i++;
        }
        return out;
    }

    static String LAST0 = "";

    /** BuildLint's own DARK count over the whole plot (its rule: air standing spots inside), and light-0 spots. */
    static int[] wholeDark(Structure s) throws Exception {
        BuildLint l = new BuildLint(s, DojoKit.LIB);
        int n = 0, z0 = 0;
        for (int y = 1; y < s.sy - 1; y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            if (!s.isAirOrVoid(x, y, z) || s.isVoid(x, y, z) || !l.floorAt(x, y, z)) continue;
            int[] lt = l.light.lightAt(x, y, z);
            if (lt[0] >= 12) continue;
            int lv = Math.max(lt[0], lt[1]);
            if (lv < 8) n++;
            if (lv == 0) { z0++; LAST0 = x + " " + y + " " + z; }
        }
        return new int[]{n, z0};
    }

    static int te(Structure s, int[] r) {
        int n = 0;
        for (int yy = r[1]; yy <= r[4]; yy++) for (int z = r[2]; z <= r[5]; z++) for (int x = r[0]; x <= r[3]; x++)
            if (!s.isAirOrVoid(x, yy, z) && BuildLint.isBlockEntity(Structure.name(s.get(x, yy, z)))) n++;
        return n;
    }

    /** From seated eye height on the balcony (west end, centre, east end of the front row), the share of each bought
     *  ring's floor cells (17 x 17) a straight line reaches without passing through a solid or partial block. */
    static String sightlines(Structure s, DojoKit k, String who) {
        int by = k.floorY + L.balconyUp - 1;
        double ey = by + 1 + 1.4, ez = k.fz + L.balconyZ[0] + 1.5;
        double[] xs = {k.fx + L.hall[0] + 9.5, k.fx + (L.hall[0] + L.hall[2]) / 2.0 + .5, k.fx + L.mezzSide[0] - 3.5};
        StringBuilder b = new StringBuilder("balcony sightlines (" + who + ", seated eye over the bench seat), % of each ring's floor seen: ");
        if (k.st.level("spectator") <= 0) return b.append("no balcony\n").toString();
        for (double ex : xs) {
            b.append(String.format(Locale.ROOT, "x%.0f [", ex - k.fx));
            for (int i = 0; i < Math.min(k.st.arenas, L.rings.size()); i++) {
                int cx = k.fx + L.rings.get(i)[0], cz = k.fz + L.rings.get(i)[1], r = L.ringSize / 2, seen = 0, all = 0;
                for (int x = cx - r; x <= cx + r; x++)
                    for (int z = cz - r; z <= cz + r; z++) {
                        all++;
                        if (clear(s, ex, ey, ez, x + .5, k.floorY + .1, z + .5)) seen++;
                    }
                b.append(String.format(Locale.ROOT, "%s%d%%", i == 0 ? "" : " ", Math.round(100.0 * seen / all)));
            }
            b.append("] ");
        }
        return b.append('\n').toString();
    }

    static Map<String, BlockLib.Info> LIBINFO;

    static boolean clear(Structure s, double x0, double y0, double z0, double x1, double y1, double z1) {
        double d = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
        int n = (int) (d * 8);
        int lx = Integer.MIN_VALUE, ly = 0, lz = 0;
        for (int i = 1; i < n - 2; i++) {
            double f = i / (double) n;
            int x = (int) Math.floor(x0 + (x1 - x0) * f), y = (int) Math.floor(y0 + (y1 - y0) * f), z = (int) Math.floor(z0 + (z1 - z0) * f);
            if (x == lx && y == ly && z == lz) continue;
            lx = x; ly = y; lz = z;
            if (s.isAirOrVoid(x, y, z)) continue;
            String n2 = Structure.name(s.get(x, y, z));
            if (n2.endsWith("carpet") || n2.endsWith("_banner") || n2.endsWith("chain") || n2.endsWith("water")) continue;
            BlockLib.Info in = LIBINFO.get(n2);
            if (in != null && !in.opaque() && !n2.endsWith("_stairs") && !n2.endsWith("_slab")) continue;
            return false;
        }
        return true;
    }

    // ================================================================== the carpet light check (offline engine)
    static void carpet(String outFile) throws Exception {
        BuildStyle.lib();
        BlockLib lib = new BlockLib(BlockLib.mods());
        StringBuilder b = new StringBuilder("Offline light engine (BlockRender, as BuildLint uses): a light block under a carpet in a closed stone room\n");
        for (String emitter : new String[]{"minecraft:ochre_froglight[axis=y]", "minecraft:glowstone", "minecraft:sea_lantern"}) {
            for (String cover : new String[]{"minecraft:air", "minecraft:white_carpet", "minecraft:blue_carpet"}) {
                Structure s = new Structure(11, 6, 11);
                s.fill(0, 0, 0, 10, 5, 10, "minecraft:stone");
                s.fill(1, 1, 1, 9, 4, 9, "minecraft:air");
                s.set(5, 0, 5, emitter);
                if (!cover.endsWith("air")) s.set(5, 1, 5, cover);
                BlockRender r = new BlockRender(s, lib, new BlockRender.Options());
                b.append(String.format(Locale.ROOT, "  %-34s under %-22s standing cell over it: %2d, 2 away: %2d, 4 away: %2d, 6 away: %2d%n",
                        emitter.replace("minecraft:", ""), cover.replace("minecraft:", ""),
                        r.lightAt(5, 1, 5)[1], r.lightAt(7, 1, 5)[1], r.lightAt(9, 1, 5)[1], r.lightAt(9, 1, 7)[1]));
            }
        }
        Files.writeString(new File(outFile).toPath(), b.toString());
        System.out.print(b);
    }
}
