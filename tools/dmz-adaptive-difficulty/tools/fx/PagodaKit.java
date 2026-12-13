import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * LM dojo look rework (2026-12-13): builds the dojo's pagoda hall shells. Phase 1 made the mockups in
 * docs/dojo-visuals/pagoda_* with it (as PagodaMock); from Phase 2 make.sh builds tools/dojo/hall_t&lt;n&gt;.json with it,
 * and DojoKit dresses and exports those shells. It is PC-side (only the .nbt it makes ships). It lives in the project,
 * not in mod-toolkit, because the toolkit folder is not under version control.
 *
 *   PagodaKit build &lt;recipe.json&gt; &lt;out.nbt&gt; [-preview out.png]
 *   PagodaKit corner &lt;hall_t1.nbt,hall_t2.nbt,hall_t3.nbt&gt; &lt;layout recipe.json&gt; &lt;style&gt; &lt;tier&gt; &lt;out.png&gt;
 *       a close look at the hall's south-east eave corner of the showcase dojo DojoKit builds (the same plot as
 *       DojoKit make's pictures): upturn, hips, tile rows and a hanging lantern
 *
 * It is BuildKit's own build (same steps, same styles, same seed), with the three things the STYLE_SPEC asks for that
 * BuildKit cannot express:
 * <ol>
 *   <li><b>Stacked roof tiers.</b> A part with {@code "tier": n} (n &gt; 0) is a roof tier standing on the one below.
 *       BuildKit merges every roof into one height field (the highest surface wins), so an upper tier's eaves erased the
 *       lower roof under them and left holes. Here each tier's roofs are rasterised on their own, lowest first: the
 *       lower roof runs on under the upper eaves, and the upper tier's walls (solid) stop it.</li>
 *   <li><b>Pagoda roof dressing</b> ({@code "pagoda"} block in the recipe): a lighter ridge and hips ({@code ridge}: a
 *       block family with stairs and slabs), stronger upturned eave corners ({@code upturn} half-blocks at the corner,
 *       one less per cell along the edge), finials at the top tier's ridge ends, and lanterns hanging under every tier's
 *       eaves at the corners and every {@code lanternEvery} blocks along the walls.</li>
 *   <li><b>Veranda deck</b>: the foundation terrace's walk round the hall in {@code deck} planks with a {@code rail}
 *       fence on its outer edge, open in the middle of each side and where the porch terrace meets it; with
 *       {@code "railSouth": false} the south edge has none (the engawa: the rooms open onto the gravel court).</li>
 * </ol>
 */
public final class PagodaKit {
    private PagodaKit() {}

    public static void main(String[] a) throws Exception {
        if (a.length >= 6 && a[0].equals("corner")) { corner(a); return; }
        if (a.length >= 3 && a[0].equals("find")) { find(a[1], a[2]); return; }
        if (a.length < 3 || !a[0].equals("build")) {
            System.out.println("usage: PagodaKit build <recipe.json> <out.nbt> [-preview out.png]");
            return;
        }
        String preview = null;
        for (int i = 3; i < a.length; i++) if (a[i].equals("-preview")) preview = a[++i];
        File in = new File(a[1]);
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(in.toPath())).read());
        BuildStyle.lib();
        Map<String, BuildStyle.Style> styles = BuildStyle.load(new ArrayList<>(List.of(BuildStyle.stylesFile())));
        if (recipe.get("styles") instanceof Map<?, ?> m) { styles = new LinkedHashMap<>(styles); BuildStyle.add(styles, ModelPreview.obj(m)); }
        long seed = (long) BuildKit.num(recipe, "seed", 1);
        BuildKit k = new BuildKit(recipe, styles, seed);
        Structure s = build(k, recipe);
        File out = new File(a[2]);
        s.save(out, true);
        String name = String.valueOf(recipe.getOrDefault("name", in.getName().replace(".json", "")));
        Files.writeString(new File(out.getPath().replaceAll("\\.nbt$", "") + ".txt").toPath(), BuildKitCli.materials(s, name));
        System.out.println(name + ": Structure " + s.sx + "x" + s.sy + "x" + s.sz + " -> " + out);
        if (preview != null) {
            GeoPreview.safeWrite(BuildKitCli.preview(s, k.doors, new BlockLib(BlockLib.mods()), name), new File(preview));
            System.out.println("  preview -> " + preview);
        }
    }

    /** Debug: where a block (name substring) sits in a structure, by layer (count, x and z range). */
    static void find(String file, String what) throws Exception {
        Structure s = Structure.load(new File(file));
        System.out.println(file + ": " + s.sx + "x" + s.sy + "x" + s.sz);
        for (int y = 0; y < s.sy; y++) {
            int n = 0, x0 = 1 << 20, x1 = -1, z0 = 1 << 20, z1 = -1;
            for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++)
                if (s.get(x, y, z).contains(what)) { n++; x0 = Math.min(x0, x); x1 = Math.max(x1, x); z0 = Math.min(z0, z); z1 = Math.max(z1, z); }
            if (n > 0) System.out.println("  y " + y + ": " + n + "  x " + x0 + ".." + x1 + "  z " + z0 + ".." + z1);
        }
    }

    /** The corner close-up (see the usage): DojoKit's showcase plot, a perspective camera under the eave corner. */
    static void corner(String[] a) throws Exception {
        String[] hallFiles = a[1].split(",");
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[2]).toPath())).read());
        DojoKit.Layout L = DojoKit.Layout.of(recipe);
        BuildStyle.lib();
        DojoKit.LIB = new BlockLib(BlockLib.mods());
        Structure[] halls = new Structure[3];
        for (int t = 1; t <= 3; t++) {
            halls[t - 1] = Structure.load(new File(hallFiles[t - 1]));
            DetailKit.weather(halls[t - 1], 0.25, 68 + t);
        }
        DojoKit.frame(halls, L.margin);
        int tier = Integer.parseInt(a[4]);
        DojoKit.State st = DojoKit.State.showcase(a[3], tier);
        DojoKit k = new DojoKit(halls[st.hallTier() - 1], L, st);
        k.build();
        BlockRender.Options o = new BlockRender.Options();
        o.width = 1100; o.height = 640;
        BlockRender r = new BlockRender(k.s, DojoKit.LIB, o);
        // the middle tier's south-east corner (inset 9 from the hall walls; its eaves at the ceiling + 11), from outside
        // the corner a little under the eave line, above the garden trees
        int inset = Integer.parseInt(a.length > 6 ? a[6] : "9"), bx = L.hall[2] - inset, bz = L.hall[3] - inset, by = k.ceilY + 11;
        BlockRender.Camera c = k.eye(bx + 13.5, by - 4.5, bz + 11.5, bx + 3.5, by - 0.5, bz + 3.5, 60);
        javax.imageio.ImageIO.write(k.view(r, c, "Pagoda eave corner, middle tier (mockup) - hall tier " + tier + ", " + a[3]), "png", new File(a[5]));
        System.out.println("corner -> " + a[5]);
    }

    // ------------------------------------------------------------------ the build (BuildKit.build with tiered roofs)
    static Structure build(BuildKit k, Map<String, Object> recipe) throws Exception {
        Map<String, Object> pg = recipe.get("pagoda") instanceof Map<?, ?> m ? ModelPreview.obj(m) : Map.of();
        BuildStyle.lib();
        k.parse();
        k.alloc();
        k.massAndRoles();
        for (BuildPart p : k.parts) k.door(p);
        for (BuildPart p : k.parts) k.windows(p);
        for (BuildPart p : k.parts) k.walls(p);
        for (BuildPart p : k.parts) k.pilasters(p);
        for (BuildPart p : k.parts) k.skirts(p);
        TreeMap<Integer, List<BuildPart>> tiers = new TreeMap<>();
        for (BuildPart p : k.parts) tiers.computeIfAbsent(p.inum("tier", 0), t -> new ArrayList<>()).add(p);
        List<int[]> ridge = new ArrayList<>();
        int upturn = (int) num(pg, "upturn", 0);
        for (List<BuildPart> group : tiers.values()) {
            Arrays.fill(k.rTop2, 0);
            Arrays.fill(k.rEave, 0);
            Arrays.fill(k.rPart, (short) 0);
            for (BuildPart p : group) k.roof(p);
            for (BuildPart p : group) k.chimney(p);
            if (upturn > 0) for (BuildPart p : group) upturn(k, p, upturn);
            k.rasterRoofs();
            k.gableFill();
            for (BuildPart p : group) ridgeCells(k, p, ridge, upturn);
            int tierNow = group.get(0).inum("tier", 0);
            // a hip in the ridge material stops one cell short of a higher tier's eaves (it ran on under them and
            // ended in a chunky light block below the upper eave corner)
            ridge.removeIf(c -> c.length == 3 && above(k, tierNow, c[0], c[2]));
            for (int i = 0; i < ridge.size(); i++) if (ridge.get(i).length == 3) ridge.set(i, new int[]{ridge.get(i)[0], ridge.get(i)[1], ridge.get(i)[2], tierNow});
        }
        for (BuildPart p : k.parts) { k.gableWindows(p); k.finial(p); }
        for (BuildPart p : k.parts) { k.dressWindows(p); k.dressDoor(p); k.vigas(p); }
        for (BuildPart p : k.parts) k.interior(p);
        k.paint();
        for (BuildPart p : k.parts) k.smooth(p);
        String ridgeFam = str(pg, "ridge", null);
        if (ridgeFam != null) for (int[] c : ridge) recolour(k, c[0], c[1], c[2], ridgeFam);
        topFinials(k, tiers.lastEntry().getValue(), pg);
        lanterns(k, pg);
        deck(k, pg);
        k.s.connect(BuildStyle::joins);
        int[] b = k.s.bounds();
        Structure out = k.s.trimmed();
        k.doors.clear();
        for (BuildPart p : k.parts) if (p.doorAt != null) k.doors.add(new int[]{p.doorAt[0] - b[0], p.y0 - b[1], p.doorAt[1] - b[2], p.doorAt[2]});
        return out;
    }

    /** The hip rectangle heightRoof uses: {X0, Z0, X1, Z1}, or null for a part with no hip / pyramid roof. */
    static int[] hipRect(BuildPart p) {
        if (!p.type.equals("block") || !(p.roof.equals("hip") || p.roof.equals("pyramid"))) return null;
        int in = p.inset(p.height), e = p.eaves;
        return new int[]{p.x0() + in - e, p.z0() + in - e, p.x1() - in + e, p.z1() - in + e};
    }

    /** True when (x, z) is under a higher tier or its eaves, or next to them. */
    static boolean above(BuildKit k, int tier, int x, int z) {
        for (BuildPart p : k.parts)
            if (p.inum("tier", 0) > tier) {
                int m = p.eaves + 1;
                if (x >= p.x0() - m && x <= p.x1() + m && z >= p.z0() - m && z <= p.z1() + m) return true;
            }
        return false;
    }

    /** Stronger upturned corners: {@code n} half blocks at each eave corner, one less per cell along the edges. */
    static void upturn(BuildKit k, BuildPart p, int n) {
        int[] r = hipRect(p);
        if (r == null || !p.flare) return;
        for (int z = r[1]; z <= r[3]; z++) for (int x = r[0]; x <= r[2]; x++) {
            boolean ex = x == r[0] || x == r[2], ez = z == r[1] || z == r[3];
            if (!ex && !ez) continue;
            int along = ex && ez ? 0 : ex ? Math.min(z - r[1], r[3] - z) : Math.min(x - r[0], r[2] - x);
            int add = n - along;
            if (add <= 0) continue;
            int c = z * k.SX + x;
            if (c < 0 || c >= k.rTop2.length || k.rTop2[c] <= 0 || k.rPart[c] != p.idx) continue;
            k.rTop2[c] += add;
        }
    }

    /** The top roof cell of every ridge and hip column of a part's hip roof (after it is rasterised). */
    static void ridgeCells(BuildKit k, BuildPart p, List<int[]> out, int upturn) {
        int[] r = hipRect(p);
        if (r == null) return;
        boolean alongX = (r[2] - r[0]) >= (r[3] - r[1]);
        int maxD = alongX ? (r[3] - r[1]) / 2 : (r[2] - r[0]) / 2;
        for (int z = r[1]; z <= r[3]; z++) for (int x = r[0]; x <= r[2]; x++) {
            int c = z * k.SX + x;
            if (c < 0 || c >= k.rTop2.length || k.rTop2[c] <= 0 || k.rPart[c] != p.idx) continue;
            int dx = Math.min(x - r[0], r[2] - x), dz = Math.min(z - r[1], r[3] - z);
            // the hip starts past the upturned corner cells (there the lift makes a step, and a light block there read
            // as a chunky cube under the eave corner)
            boolean hip = dx == dz && dx > (p.flare ? upturn : 0);
            boolean top = alongX ? (dz >= maxD && dx >= dz) : (dx >= maxD && dz >= dx);
            if (!hip && !top) continue;
            int t2 = k.rTop2[c], y = (t2 & 1) == 1 ? t2 / 2 : t2 / 2 - 1;
            if (k.roleAt(x, y, z) == BuildKit.ROOF) out.add(new int[]{x, y, z});
        }
    }

    /** A roof block in the ridge family, keeping its shape (full / stairs / slab) and properties. */
    static void recolour(BuildKit k, int x, int y, int z, String fam) {
        String st = k.s.get(x, y, z), nm = Structure.name(st), props = st.length() > nm.length() ? st.substring(nm.length()) : "";
        String full = "minecraft:" + fam + (fam.endsWith("brick") || fam.endsWith("tile") ? "s" : "");
        String stem = "minecraft:" + (fam.endsWith("_planks") ? fam.substring(0, fam.length() - 7) : fam);
        String to;
        if (nm.endsWith("_stairs")) to = stem + "_stairs";
        else if (nm.endsWith("_slab")) to = stem + "_slab";
        else to = fam.endsWith("_planks") ? "minecraft:" + fam : full;
        k.s.set(x, y, z, to + props);
    }

    /** Finials at both ends of the top tier's ridge (the style's finial blocks, stacked). */
    static void topFinials(BuildKit k, List<BuildPart> top, Map<String, Object> pg) {
        if (!truthy(pg.get("finials"))) return;
        for (BuildPart p : top) {
            int[] r = hipRect(p);
            if (r == null || p.st.finial.isEmpty()) continue;
            boolean alongX = (r[2] - r[0]) >= (r[3] - r[1]);
            int half = alongX ? (r[3] - r[1]) / 2 : (r[2] - r[0]) / 2;
            int[][] ends = alongX ? new int[][]{{r[0] + half, (r[1] + r[3]) / 2}, {r[2] - half, (r[1] + r[3]) / 2}}
                    : new int[][]{{(r[0] + r[2]) / 2, r[1] + half}, {(r[0] + r[2]) / 2, r[3] - half}};
            for (int[] e : ends) {
                int y = k.SY - 1;
                while (y > 0 && !k.massAt(e[0], y, e[1]) && k.roleAt(e[0], y, e[1]) != BuildKit.ROOF) y--;
                y++;
                for (String f : p.st.finial) { if (!k.free(e[0], y, e[1])) break; k.put(e[0], y, e[1], f, BuildKit.DETAIL, p); y++; }
            }
        }
    }

    /** Lanterns hanging under each tier's eaves: at the corners and every n blocks along the walls. */
    static void lanterns(BuildKit k, Map<String, Object> pg) {
        int every = (int) num(pg, "lanternEvery", 0);
        if (every <= 0) return;
        String lamp = str(pg, "lantern", "minecraft:lantern") + "[hanging=true,waterlogged=false]";
        for (BuildPart p : k.parts) {
            if (!p.type.equals("block") || p.eaves < 2 || !p.heightRoof()) continue;
            int ring = Math.max(1, p.eaves - 2), in = p.inset(p.height);
            int X0 = p.x0() + in - ring, X1 = p.x1() - in + ring, Z0 = p.z0() + in - ring, Z1 = p.z1() - in + ring;
            List<int[]> spots = new ArrayList<>();
            spots.add(new int[]{X0, Z0}); spots.add(new int[]{X1, Z0}); spots.add(new int[]{X0, Z1}); spots.add(new int[]{X1, Z1});
            int cx = (X0 + X1) / 2, cz = (Z0 + Z1) / 2;
            for (int x = cx % every; x <= X1; x += every) if (x > X0 + 2 && x < X1 - 2) { spots.add(new int[]{x, Z0}); spots.add(new int[]{x, Z1}); }
            for (int z = cz % every; z <= Z1; z += every) if (z > Z0 + 2 && z < Z1 - 2) { spots.add(new int[]{X0, z}); spots.add(new int[]{X1, z}); }
            for (int[] sp : spots) hang(k, p, sp[0], sp[1], p.topY() - 4, lamp);
        }
    }

    /** One lantern under the first roof block above {@code fromY} at a column, with air under it to hang in. */
    static void hang(BuildKit k, BuildPart p, int x, int z, int fromY, String lamp) {
        for (int y = fromY; y < k.SY - 1; y++) {
            if (!k.in(x, y, z)) return;
            if (k.roleAt(x, y + 1, z) == BuildKit.ROOF && k.free(x, y, z) && k.free(x, y - 1, z)) {
                k.put(x, y, z, lamp, BuildKit.DETAIL, p);
                return;
            }
            if (k.massAt(x, y, z)) return;
        }
    }

    /** The veranda: the foundation terrace's walk in deck planks, a rail on its outer edge with gaps. */
    static void deck(BuildKit k, Map<String, Object> pg) {
        String plank = str(pg, "deck", null), rail = str(pg, "rail", null);
        if (plank == null) return;
        BuildPart main = null, porch = null;
        for (BuildPart p : k.parts) if (p.type.equals("terrace")) { if (main == null) main = p; else if (porch == null) porch = p; }
        if (main == null) return;
        BuildPart hall = null;
        for (BuildPart p : k.parts) if (p.type.equals("block") && p.inum("tier", 0) == 0) { hall = p; break; }
        for (BuildPart t : new BuildPart[]{main, porch}) {
            if (t == null) continue;
            int y = t.y0 + t.height;
            for (int z = t.z0(); z <= t.z1(); z++) for (int x = t.x0(); x <= t.x1(); x++) {
                if (!k.massAt(x, y, z) || k.roleAt(x, y, z) == BuildKit.FLOOR) continue;
                if (k.free(x, y + 1, z) || k.roleAt(x, y + 1, z) == BuildKit.ROOF) k.s.set(x, y, z, "minecraft:" + plank);
            }
        }
        if (rail == null) return;
        int y = main.y0 + main.height + 1, gap = (int) num(pg, "railGap", 3);
        int mx = (main.x0() + main.x1()) / 2, mz = (main.z0() + main.z1()) / 2;
        boolean south = !pg.containsKey("railSouth") || truthy(pg.get("railSouth"));
        for (int z = main.z0(); z <= main.z1(); z++) for (int x = main.x0(); x <= main.x1(); x++) {
            boolean edge = x == main.x0() || x == main.x1() || z == main.z0() || z == main.z1();
            if (!edge || !k.free(x, y, z)) continue;
            if (!south && z == main.z1()) continue;
            boolean onX = z == main.z0() || z == main.z1();
            if (onX ? Math.abs(x - mx) <= gap : Math.abs(z - mz) <= gap) continue;
            if (porch != null && z == main.z1() && x >= porch.x0() - 1 && x <= porch.x1() + 1) continue;
            k.put(x, y, z, "minecraft:" + rail, BuildKit.DETAIL, hall);
        }
    }

    static double num(Map<String, Object> m, String key, double def) { Object o = m.get(key); return o instanceof Number n ? n.doubleValue() : def; }
    static String str(Map<String, Object> m, String key, String def) { Object o = m.get(key); return o == null ? def : String.valueOf(o); }
    static boolean truthy(Object o) { return o instanceof Boolean b ? b : o instanceof Number n ? n.doubleValue() != 0 : o != null && !"false".equals(String.valueOf(o)); }
}
