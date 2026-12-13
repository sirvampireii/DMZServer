import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * LM dojo look rework, Phase 1 interior mockups (2026-12-13 amendment). PC-side only: nothing here ships, make.sh does
 * not call it, and DojoKit's own output is unchanged. It builds DojoKit's showcase plot (the same code the shipped
 * structures come from) and then re-furnishes the rooms per docs/dojo-visuals/STYLE_SPEC.md "Interiors" - the prototype
 * Phase 2 would port into DojoKit's room code.
 * <pre>
 *   InteriorMock make &lt;today halls t1,t2,t3&gt; &lt;pagoda halls t1,t2,t3&gt; &lt;layout recipe.json&gt; &lt;outDir&gt; [tiers e.g. 3,1]
 *       per hall tier (showcase state: tier t, every room at level t, Ki style): today's plot and the mockup plot,
 *       both saved (outDir/today_ki_tN.nbt, new_ki_tN.nbt), the same cameras on both (outDir/{today,new}_VIEW_ki_tN.png),
 *       and outDir/stats_ki_tN.txt: lights below 8 and light-0 floor cells per room, block entities per room,
 *       balcony sightlines to the rings
 *   InteriorMock carpet &lt;out.txt&gt;
 *       the offline light check of a light block under a carpet (BlockRender's light engine, as BuildLint uses)
 * </pre>
 */
public final class InteriorMock {
    private InteriorMock() {}

    public static void main(String[] a) throws Exception {
        if (a.length >= 2 && a[0].equals("carpet")) { carpet(a[1]); return; }
        if (a.length >= 5 && a[0].equals("te")) { teTable(a); return; }
        if (a.length < 5 || !a[0].equals("make")) {
            System.out.println("usage: InteriorMock make <today halls> <pagoda halls> <layout.json> <outDir> [3,1] | carpet <out.txt>");
            return;
        }
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[3]).toPath())).read());
        DojoKit.Layout L = DojoKit.Layout.of(recipe);
        BuildStyle.lib();
        DojoKit.LIB = new BlockLib(BlockLib.mods());
        Structure[] old = halls(a[1]), neu = halls(a[2]);
        File out = new File(a[4]);
        out.mkdirs();
        String[] tiers = (a.length > 5 ? a[5] : "3,1").split(",");
        for (String ts : tiers) {
            int t = Integer.parseInt(ts.trim());
            DojoKit.frame(old, L.margin);
            DojoKit ko = new DojoKit(old[t - 1], L, DojoKit.State.showcase("ki", t));
            ko.build();
            DojoKit.frame(neu, L.margin);
            DojoKit kn = new DojoKit(neu[t - 1], L, DojoKit.State.showcase("ki", t));
            buildNew(kn);
            ko.s.save(new File(out, "today_ki_t" + t + ".nbt"), true);
            kn.s.save(new File(out, "new_ki_t" + t + ".nbt"), true);
            if (System.getenv("NO_RENDER") == null) for (Map.Entry<String, double[]> v : cameras(kn).entrySet()) {
                for (DojoKit k : new DojoKit[]{ko, kn}) {
                    String who = k == ko ? "today" : "new";
                    BlockRender.Options o = new BlockRender.Options();
                    o.width = 1100; o.height = 640;
                    BlockRender r = new BlockRender(k.s, DojoKit.LIB, o);
                    double[] e = v.getValue();
                    BufferedImage img = k.view(r, k.eye(e[0], e[1], e[2], e[3], e[4], e[5], e[6]),
                            TITLES.get(v.getKey()) + " - " + (k == ko ? "today" : "mockup") + ", Ki, hall tier " + t + ", rooms level " + t);
                    ImageIO.write(img, "png", new File(out, who + "_" + v.getKey() + "_ki_t" + t + ".png"));
                }
            }
            String stats = stats(ko, kn, t);
            Files.writeString(new File(out, "stats_ki_t" + t + ".txt").toPath(), stats);
            System.out.println(stats);
        }
    }

    static Structure[] halls(String list) throws Exception {
        String[] f = list.split(",");
        Structure[] h = new Structure[3];
        for (int t = 1; t <= 3; t++) {
            h[t - 1] = Structure.load(new File(f[t - 1]));
            DetailKit.weather(h[t - 1], 0.25, 68 + t);
        }
        return h;
    }

    static final Map<String, String> TITLES = new LinkedHashMap<>();
    static {
        TITLES.put("training", "The training hall from its door");
        TITLES.put("meditation", "The meditation room at eye level");
        TITLES.put("trophy", "The trophy hall from its door");
        TITLES.put("quarters", "The master quarters at eye level");
        TITLES.put("hall", "The rings hall's kamiza (west end wall)");
        TITLES.put("rings", "The rings from the spectator balcony");
        TITLES.put("balcony", "The spectator balcony at eye level");
        TITLES.put("garden", "The engawa and the garden, south side");
        TITLES.put("tealoft", "The tea room and library loft");
        TITLES.put("meditation_focal", "The meditation room's altar wall");
        TITLES.put("quarters_focal", "The master quarters' tokonoma wall");
        TITLES.put("trophy_focal", "The trophy hall's far wall (the plinths are LM's, placed by code)");
        TITLES.put("training_focal", "The training hall's weapon wall");
    }

    /** Cameras in foundation coordinates (x, plot y, z, look-at x, y, z, fov). The room views are DojoKit's own
     *  d485 / mezz viewpoints (the ones the shipped pictures and the rig use); hall, rings and garden are new. */
    static Map<String, double[]> cameras(DojoKit k) {
        Map<String, double[]> v = k.views(), m = new LinkedHashMap<>();
        java.util.function.BiConsumer<String, String> from = (name, key) -> {
            double[] e = v.get(key);
            m.put(name, new double[]{e[0] - k.fx, e[1], e[2] - k.fz, e[3] - k.fx, e[4], e[5] - k.fz, 84});
        };
        from.accept("training", "training_eye");
        from.accept("meditation", "med_eye");
        from.accept("trophy", "trophy_far");
        from.accept("quarters", "quarters_eye");
        int y = k.floorY;
        DojoKit.Layout L = k.L;
        int aisle = (L.rings.get(0)[1] + L.rings.get(3)[1] + 1) / 2;
        m.put("hall", new double[]{L.hall[0] + 17.5, y + 2.6, aisle + 0.5, L.hall[0] + 1, y + 3.2, aisle + 0.5, 70});
        int midX = (L.hall[0] + L.hall[2]) / 2;
        double eyeB = y + L.balconyUp + 1.62;
        m.put("rings", new double[]{midX + 3.5, eyeB + 1.3, L.balconyZ[1] + 0.4, midX + 3.5, y, (L.balconyZ[1] + L.wingZ) / 2.0 + 4, 84});
        from.accept("balcony", "balcony_eye");
        int[] med = L.rooms.get("meditation");
        m.put("garden", new double[]{med[0] - 6.5, y + 2.2, L.hall[3] + 13.5, med[1] + 2, y + 2.5, L.hall[3], 70});
        from.accept("tealoft", "tea");
        // the focal (kamiza) walls, closer
        int z1 = L.hall[3] - 1;
        for (String[] rm : new String[][]{{"meditation_focal", "meditation"}, {"quarters_focal", "quarters"}, {"trophy_focal", "trophy_hall"}}) {
            int[] r = L.rooms.get(rm[1]);
            double cx = (r[0] + r[1]) / 2.0 + .5;
            boolean tall = rm[1].equals("trophy_hall");
            m.put(rm[0], new double[]{cx, y + 1.62, z1 - (tall ? 9 : 8), cx, y + (tall ? 4.5 : 1.8), z1 + 1, tall ? 80 : 75});
        }
        int[] tr = L.rooms.get("training_hall");
        m.put("training_focal", new double[]{tr[0] + 6.5, y + 2.2, (L.wingZ + z1) / 2.0 + .5, tr[1] + 1, y + 2, (L.wingZ + z1) / 2.0 + .5, 80});
        return m;
    }

    // ================================================================== the mockup build
    static void buildNew(DojoKit k) {
        k.interior();
        k.hallFloor(k.st.arenas);
        k.mezzanine();
        k.wing();
        if (k.st.level("spectator") > 0) k.balcony(k.st.level("spectator"));
        k.doors();
        k.outside();
        k.grounds(k.st.level("garden"));
        // the rework (STYLE_SPEC "Interiors")
        new Rooms(k).all();
        k.roofHollow();
        k.groundAir();
        k.s.connect(BuildStyle::joins);
    }

    /** The re-furnishing, room by room (foundation coordinates, plot y). */
    static final class Rooms {
        final DojoKit k;
        final DojoKit.Layout L;
        final int t, y, z0, z1, my;
        Rooms(DojoKit k) {
            this.k = k; this.L = k.L; this.t = k.tier; this.y = k.floorY;
            this.z0 = L.wingZ + 1; this.z1 = L.hall[3] - 1; this.my = k.mezzY();
        }

        void put(int x, int yy, int z, String s) { k.put(x, yy, z, s); }
        void fill(int x0, int y0, int zz0, int x1, int y1, int zz1, String s) { k.fill(x0, y0, zz0, x1, y1, zz1, s); }
        String get(int x, int yy, int z) { return k.s.get(k.fx + x, yy, k.fz + z); }
        boolean air(int x, int yy, int z) { return k.s.isAirOrVoid(k.fx + x, yy, k.fz + z); }

        // ---------------------------------------------------------------- the grammar's pieces
        String mat(boolean alongX) {
            return t == 1 ? "minecraft:oak_planks" : "minecraft:stripped_bamboo_block[axis=" + (alongX ? "x" : "z") + "]";
        }
        /** The tatami heri: brown on basic, gray on refined and masterwork (blue - indigo - read far too loud at block
         *  scale; docs/dojo-visuals/pagoda_int_heri_test.jpg; indigo stays for the trophy runner and the zafu).
         *  HERI_COLOUR (environment) overrides it for the comparison picture. */
        String heri() {
            String env = System.getenv("HERI_COLOUR");
            if (env != null && t > 1) return env;
            return t == 1 ? "minecraft:brown_carpet" : "minecraft:gray_carpet";
        }
        String indigo() { return t == 1 ? "minecraft:brown_carpet" : "minecraft:blue_carpet"; }
        String warm(boolean hanging) { return "minecraft:lantern[hanging=" + hanging + ",waterlogged=false]"; }
        String soul(boolean hanging) { return "minecraft:soul_lantern[hanging=" + hanging + ",waterlogged=false]"; }
        static final String HIDDEN = "minecraft:ochre_froglight[axis=y]";
        static final String POST = "minecraft:dark_oak_log[axis=y]";
        String beamX() { return "minecraft:dark_oak_log[axis=x]"; }
        String beamZ() { return "minecraft:dark_oak_log[axis=z]"; }
        String paper() { return t == 1 ? "minecraft:birch_planks" : "minecraft:white_concrete"; }
        String stairs(String wood, String facing, String half) {
            return "minecraft:" + wood + "_stairs[facing=" + facing + ",half=" + half + ",shape=straight,waterlogged=false]";
        }
        String slab(String wood, String type) { return "minecraft:" + wood + "_slab[type=" + type + ",waterlogged=false]"; }
        String trapdoor(String wood, String facing, String half, boolean open) {
            return "minecraft:" + wood + "_trapdoor[facing=" + facing + ",half=" + half + ",open=" + open + ",powered=false,waterlogged=false]";
        }
        String seat() { return "minecraft:" + k.accent.get("M").replace("minecraft:", ""); }

        /**
         * Tatami: 2:1 mats (3 x 7 inside a 1-block heri) in bands, never four corners meeting (T junctions only):
         * a band of mats along x (4 rows) then a band along z (8 rows), the x-band's joints offset so no joint lines
         * up with the z-band's. The mats' grain follows their long side. {@code carpet}: the heri is carpet on the mat
         * (rooms; a light block may sit under it, see {@code lights}), else a flush floor block (the rings).
         * Returns the heri cells (foundation x, z).
         */
        List<int[]> tatami(int x0, int zz0, int x1, int zz1, int floorBlockY, boolean carpet, String flushHeri) {
            List<int[]> heriCells = new ArrayList<>();
            int W = x1 - x0 + 1, H = zz1 - zz0 + 1;
            for (int v = 0; v < H; v++)
                for (int u = 0; u < W; u++) {
                    int band = v / 12, r = v % 12;
                    boolean xBand = r < 4;
                    boolean line;
                    if (xBand) line = r == 0 || (u + 2 + (band % 2) * 4) % 8 == 0;
                    else line = r == 4 || u % 4 == 0;
                    if (u == 0 || v == 0 || u == W - 1 || v == H - 1) line = true;
                    int x = x0 + u, z = zz0 + v;
                    if (line) {
                        heriCells.add(new int[]{x, z});
                        if (carpet) { put(x, floorBlockY, z, mat(xBand)); if (air(x, floorBlockY + 1, z)) put(x, floorBlockY + 1, z, heri()); }
                        else put(x, floorBlockY, z, flushHeri);
                    } else put(x, floorBlockY, z, mat(xBand));
                }
            return heriCells;
        }

        /** Light blocks hidden under the heri carpet, one near each point of a {@code step} grid (STYLE_SPEC: dim rooms
         *  lit from under the borders; the offline light engine and the game both pass light through carpet). */
        int hiddenLights(List<int[]> heriCells, int x0, int zz0, int x1, int zz1, int step, int floorBlockY) {
            int n = 0;
            java.util.Set<Long> used = new java.util.HashSet<>();
            for (int gz = zz0 + step / 2; gz <= zz1; gz += step)
                for (int gx = x0 + step / 2; gx <= x1; gx += step) {
                    int[] best = null;
                    int bd = 99;
                    for (int[] c : heriCells) {
                        int d = Math.abs(c[0] - gx) + Math.abs(c[1] - gz);
                        if (d < bd && get(c[0], floorBlockY + 1, c[1]).contains("carpet")) { bd = d; best = c; }
                    }
                    if (best != null && bd <= 3 && used.add(((long) best[0] << 32) | (best[1] & 0xffffffffL))) {
                        put(best[0], floorBlockY, best[1], HIDDEN);
                        n++;
                    }
                }
            return n;
        }

        /**
         * A shoji lining on a garden-facing wall: panes (or, basic, opaque paper with a trapdoor lattice) on row
         * {@code zp}, the 1-block cavity behind on row {@code zc} filled solid (paper-white blocks, one light block per
         * bay when backlit: no air, so nothing to walk into or count as a room), dark-oak posts every 3 through both
         * rows, a sill and a lintel. {@code solidBays}: bay start x that stay solid paper (a scroll hangs there).
         */
        void lining(int xa, int xb, int zp, int zc, int y0, int y1, boolean backlit, java.util.Set<Integer> solidBays) {
            for (int x = xa; x <= xb; x++) {
                boolean post = (x - xa) % 3 == 0 || x == xb;
                for (int yy = y0; yy <= y1; yy++) {
                    if (post) { put(x, yy, zp, POST); put(x, yy, zc, POST); continue; }
                    int bay = xa + ((x - xa) / 3) * 3;
                    boolean solid = solidBays.contains(bay);
                    boolean mid = (x - bay) == 1 && yy == (y0 + y1) / 2;
                    if (solid) { put(x, yy, zp, paper()); put(x, yy, zc, paper()); continue; }
                    if (backlit) {
                        put(x, yy, zp, "minecraft:white_stained_glass_pane");
                        put(x, yy, zc, mid ? HIDDEN : "minecraft:white_concrete");
                    } else {
                        put(x, yy, zc, paper());
                        put(x, yy, zp, trapdoor(t == 1 ? "spruce" : "dark_oak", zp < zc ? "north" : "south", "bottom", true));
                    }
                }
            }
            fill(xa, y0 - 1, Math.min(zp, zc), xb, y0 - 1, Math.max(zp, zc), beamX());
            fill(xa, y1 + 1, Math.min(zp, zc), xb, y1 + 1, Math.max(zp, zc), beamX());
        }

        /** A wall scroll: the style's colour on refined and up, white on basic (a plain banner, no pattern NBT). */
        String scroll(String facing) {
            String c = t == 1 || k.style == null ? "white" : k.accent.get("colour");
            return "minecraft:" + c + "_wall_banner[facing=" + facing + "]";
        }

        // ---------------------------------------------------------------- the rooms
        void all() {
            ringsHall();
            for (Map.Entry<String, int[]> e : L.rooms.entrySet()) {
                int lv = k.st.level(e.getKey()), a = e.getValue()[0], b = e.getValue()[1];
                if (lv <= 0) continue;
                switch (e.getKey()) {
                    case "training_hall" -> training(a, b, lv);
                    case "meditation" -> meditation(a, b, lv);
                    case "trophy_hall" -> trophy(a, b, lv);
                    case "quarters" -> quarters(a, b, lv);
                    default -> { }
                }
                if (!DojoKit.tall(e.getKey())) loftFloor(a, b);
            }
            if (k.st.level("spectator") > 0) balcony(k.st.level("spectator"));
            if (k.st.level("garden") > 0) engawa(k.st.level("garden"));
        }

        /** Empty a room's box below its ceiling (the tall rooms: below the roof, the training gallery kept). */
        void clear(int a, int b, String name) {
            if (name.equals("training_hall")) {
                fill(a, y, z0, b, my - 2, z0 + 1, Structure.AIR);
                fill(a, y, z0 + 2, b, k.ceilY - 1, z1, Structure.AIR);
            } else if (name.equals("trophy_hall")) fill(a, y, z0, b, k.ceilY - 1, z1, Structure.AIR);
            else fill(a, y, z0, b, k.roomTop(), z1, Structure.AIR);
        }

        /** The entrance strip: deepslate genkan at the door, spruce walkway along the front. */
        void genkan(int a, int b, int rows) {
            int door = (a + b) / 2;
            fill(a, y - 1, z0, b, y - 1, z0 + rows - 1, "minecraft:spruce_planks");
            fill(door - 1, y - 1, z0, door + 1, y - 1, z0, t == 1 ? "minecraft:polished_andesite" : "minecraft:polished_deepslate");
        }

        // ------------------------------------------------ training hall
        void training(int a, int b, int lv) {
            clear(a, b, "training_hall");
            int door = (a + b) / 2;
            genkan(a, b, 2);
            // perimeter walkway (west, east, south) in spruce, tatami in the middle
            fill(a, y - 1, z0 + 2, a, y - 1, z1, "minecraft:spruce_planks");
            fill(b - 1, y - 1, z0 + 2, b, y - 1, z1, "minecraft:spruce_planks");
            fill(a, y - 1, z1 - 2, b, y - 1, z1, "minecraft:spruce_planks");
            List<int[]> heri = tatami(a + 1, z0 + 2, b - 2, z1 - 3, y - 1, true, null);
            // the dummies keep their positions and counts (DojoKit), the mats round them go: the tatami is the mat
            int rows = lv >= 2 ? 3 : 2;
            for (int row = 0; row < rows; row++)
                for (int x = a + 2; x <= b - 2; x += 4) {
                    int z = z0 + 4 + row * 4;
                    put(x, y, z, Structure.AIR);
                    k.dummy(x, y, z, lv);
                }
            if (lv >= 2) for (int x = a + 1; x <= b - 1; x += 3) put(x, y, z1, k.b("E"));       // drill pieces, as before
            k.targetWall(a, y, z0 + 5);                                                          // the target wall, as before
            // makiwara posts down the west walkway (deepslate base, post, straw pad)
            for (int z : new int[]{z1 - 5, z1 - 3}) {
                put(a, y - 1, z, "minecraft:polished_deepslate");
                put(a, y, z, "minecraft:stripped_spruce_log[axis=y]");
                put(a, y + 1, z, "minecraft:hay_block[axis=y]");
                put(a, y + 2, z, "minecraft:spruce_fence");
            }
            // the weapon wall (east): a trapdoor back panel, fence ends, staves; masterwork runs the whole wall and adds
            // the master's red rack in the middle
            int r0 = t >= 3 ? z0 + 2 : z0 + 4, r1 = t >= 3 ? z1 - 3 : z0 + 10;
            for (int z = r0; z <= r1; z++) {
                for (int yy = y; yy <= y + 3; yy++) put(b, yy, z, trapdoor("spruce", "west", "bottom", true));
                boolean end = z == r0 || z == r1;
                boolean red = t >= 3 && Math.abs(z - (r0 + r1) / 2) <= 1;
                if (end) { fill(b - 1, y, z, b - 1, y + 2, z, "minecraft:dark_oak_fence"); continue; }
                if (red) for (int yy = y + 1; yy <= y + 2; yy++) put(b, yy, z, "minecraft:red_wool");
                if ((z - r0) % 2 == 1) {
                    String staff = red ? "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"
                            : (z - r0) % 4 == 1 ? "minecraft:end_rod[facing=up]" : "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]";
                    put(b - 1, y, z, slab("spruce", "bottom"));
                    put(b - 1, y + 1, z, staff);
                    put(b - 1, y + 2, z, staff);
                }
            }
            put(b - 1, y + 3, (r0 + r1) / 2, trapdoor("dark_oak", "west", "top", false));
            // the katana stand at the kamiza (south) end: two uprights, blades laid across
            int kx = door;
            put(kx - 2, y, z1 - 1, "minecraft:dark_oak_fence");
            put(kx + 2, y, z1 - 1, "minecraft:dark_oak_fence");
            for (int x = kx - 1; x <= kx + 1; x++) {
                put(x, y, z1 - 1, slab("dark_oak", "bottom"));
                put(x, y + 1, z1 - 1, "minecraft:lightning_rod[facing=east,powered=false,waterlogged=false]");
            }
            // the heavy bag on a chain over the south walkway
            fill(b - 3, y + 3, z1 - 2, b - 3, k.ceilY - 1, z1 - 2, "minecraft:chain[axis=y,waterlogged=false]");
            put(b - 3, y + 1, z1 - 2, "minecraft:brown_wool");
            put(b - 3, y + 2, z1 - 2, "minecraft:brown_wool");
            // tansu by the door: stepped (kaidan) from level 2, button handles on drawer bands
            if (lv >= 2) {
                for (int i = 0; i < 3; i++) {
                    int x = b - i, h = 3 - i;
                    for (int yy = 0; yy < h; yy++)
                        for (int z = z0; z <= z0 + 1; z++) put(x, y + yy, z, yy % 2 == 0 ? "minecraft:spruce_planks" : "minecraft:stripped_spruce_wood[axis=x]");
                    for (int yy = 0; yy < h; yy++) put(x, y + yy, z0 + 2, "minecraft:stone_button[face=wall,facing=south,powered=false]");
                }
            }
            // level 3: the noren storage alcove in the north-west corner (a curtained nook) and a second rack bay
            if (lv >= 3) {
                fill(a, y, z0, a + 2, y, z0, "minecraft:spruce_planks");
                fill(a, y + 1, z0, a + 2, y + 1, z0, slab("spruce", "bottom"));
                put(a + 3, y, z0, POST); put(a + 3, y + 1, z0, POST); put(a + 3, y + 2, z0, POST);
                fill(a, y + 3, z0, a + 3, y + 3, z0, beamX());
                put(a, y + 2, z0 + 1, banner("south"));
                put(a + 2, y + 2, z0 + 1, banner("south"));
            }
            // the volume: banner beams stay (DojoKit), a clerestory row high on the south wall from level 2
            k.bannerBeam(a, b, z1 - 4, true);
            if (lv >= 2) k.bannerBeam(a, b, z0 + 7, true);
            if (lv >= 3) for (int x = a + 2; x <= b - 2; x += 4) put(x, y + 3, z1, k.banner("north"));
            if (lv >= 2) {
                lining(a, b, z1 - 1, z1, y + 7, y + 10, t >= 2, java.util.Set.of());
                for (int x = a + 2; x <= b - 1; x += 4) put(x, y + 12, z1, warm(false));         // lanterns on the ledge
            }
            put(a, y + 5, z0 + 7, warm(false));                                                   // on the target wall
            put(a + 1, my + 1, z0, warm(false));
            put(b - 1, my + 1, z0, warm(false));
            // light: chochin at the door under the gallery beam, lanterns on chains near the walls, andon at corners,
            // the rest from under the heri
            for (int x : new int[]{a + 2, b - 4}) k.hangLantern(x, y + 5, (z0 + z1) / 2 + 2);
            put(a, y, z0 + 2, warm(false));
            put(b - 1, y, z1, warm(false));
            hiddenLights(heri, a + 1, z0 + 2, b - 2, z1 - 3, 4, y - 1);
            for (int z = z0 + 4; z <= z1 - 4; z += 6) { put(a, y - 1, z, HIDDEN); put(a, y, z, "minecraft:white_carpet"); }
        }

        String banner(String facing) {
            String c = k.style == null ? "white" : k.accent.get("colour");
            return "minecraft:" + c + "_wall_banner[facing=" + facing + "]";
        }

        // ------------------------------------------------ meditation (zendo)
        void meditation(int a, int b, int lv) {
            clear(a, b, "meditation");
            int cx = (a + b) / 2, bz = (z0 + z1 - 4) / 2;
            genkan(a, b, 1);
            List<int[]> heri = tatami(a, z0 + 1, b, z1 - 2, y - 1, true, null);
            // the basin stays (compose round it): its dark frame and the basin itself
            for (int x = cx - 4; x <= cx + 4; x++)
                for (int z = bz - 4; z <= bz + 4; z++)
                    if (Math.abs(x - cx) == 4 || Math.abs(z - bz) == 4) { put(x, y - 1, z, "minecraft:dark_oak_planks"); put(x, y, z, Structure.AIR); }
                    else if (Math.abs(x - cx) <= 3 && Math.abs(z - bz) <= 3) put(x, y, z, Structure.AIR);
            k.basin(cx, y, bz);
            for (int[] d : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) put(cx + d[0], y, bz + d[1], t >= 2 ? soul(false) : warm(false));
            // tan platforms along the two side walls, zabuton (style) with a darker zafu, strict rows facing in
            for (int x : new int[]{a, a + 1, b - 1, b})
                for (int z = z0 + 2; z <= z1 - 4; z++) { put(x, y, z, slab("spruce", "top")); put(x, y + 1, z, Structure.AIR); }
            fill(a + 1, y, z0 + 2, a + 1, y, z1 - 4, stairs("spruce", "east", "top"));
            fill(b - 1, y, z0 + 2, b - 1, y, z1 - 4, stairs("spruce", "west", "top"));
            for (int z = z0 + 3; z <= z1 - 5; z += 2) {
                put(a, y + 1, z, indigo());
                put(a + 1, y + 1, z, seat());
                put(b, y + 1, z, indigo());
                put(b - 1, y + 1, z, seat());
            }
            // the altar axis through the basin: two cushion rows facing the altar either side of the axis
            for (int x : new int[]{cx - 3, cx - 2, cx + 2, cx + 3}) put(x, y, z1 - 5, seat());
            // the far (garden) wall: a shoji lining with the scroll bay in the middle; backlit from refined
            java.util.Set<Integer> solid = new java.util.HashSet<>();
            int xa = a, bayMid = xa + ((cx - xa) / 3) * 3;
            solid.add(bayMid);
            if (lv >= 3) { solid.add(bayMid - 3); solid.add(bayMid + 3); }
            lining(a, b, z1 - 1, z1, y + 1, y + 3, t >= 2 && lv >= 2, solid);
            fill(a, y, z1 - 1, b, y, z1, "minecraft:dark_oak_planks");                       // the sill / skirting
            if (lv >= 3) {
                // tokonoma: the middle three bays recessed, a raised spruce floor, a dark-oak post, a lowered lintel
                int t0 = bayMid - 2, t1 = bayMid + 4;
                fill(t0, y, z1 - 1, t1, y + 3, z1 - 1, Structure.AIR);
                fill(t0, y, z1 - 1, t1, y, z1 - 1, slab("spruce", "top"));
                fill(t0, y + 1, z1, t1, y + 3, z1, paper());
                fill(t0 - 1, y, z1 - 1, t0 - 1, y + 4, z1 - 1, POST);
                fill(t1 + 1, y, z1 - 1, t1 + 1, y + 4, z1 - 1, "minecraft:stripped_dark_oak_log[axis=y]");
                fill(t0, y + 3, z1 - 1, t1, y + 3, z1 - 1, beamX());
                put(cx, y + 2, z1 - 1, scroll("north"));
                put(cx - 2, y + 1, z1 - 1, "minecraft:potted_flowering_azalea_bush");
                put(cx + 2, y + 1, z1 - 1, "minecraft:candle[candles=3,lit=true,waterlogged=false]");
                put(cx + 1, y + 1, z1 - 1, "minecraft:candle[candles=1,lit=true,waterlogged=false]");
                put(cx, y, z1 - 2, slab("dark_oak", "top"));
                put(cx, y + 1, z1 - 2, "minecraft:flower_pot");                                 // the incense bowl
                // the han board by the door
                fill(cx - 3, y + 2, z0, cx - 2, y + 2, z0, "minecraft:stripped_spruce_log[axis=x]");
                fill(cx - 3, y + 3, z0, cx - 3, k.roomTop(), z0, "minecraft:chain[axis=y,waterlogged=false]");
                fill(cx - 2, y + 3, z0, cx - 2, k.roomTop(), z0, "minecraft:chain[axis=y,waterlogged=false]");
            } else {
                // the altar: a low dark-oak table, the scroll centred above, flowers one side, a candle the other,
                // the incense bowl in front
                fill(cx - 1, y, z1 - 2, cx + 1, y, z1 - 2, slab("dark_oak", "top"));
                put(cx - 1, y + 1, z1 - 2, "minecraft:potted_azalea_bush");
                put(cx + 1, y + 1, z1 - 2, "minecraft:candle[candles=2,lit=true,waterlogged=false]");
                put(cx, y + 2, z1 - 2, scroll("north"));
                put(cx, y, z1 - 3, "minecraft:flower_pot");
            }
            // level 2: the gravel garden becomes the altar's backdrop beds, stones and bamboo either side
            if (lv >= 2)
                for (int side : new int[]{-1, 1}) {
                    int xs = side < 0 ? a + 2 : cx + 3, xe = side < 0 ? cx - 3 : b - 2;
                    if (lv >= 3) { if (side < 0) xe = cx - 4; else xs = cx + 4; }
                    for (int x = xs; x <= xe; x++)
                        for (int z = z1 - 3; z <= z1 - 2; z++) { put(x, y - 1, z, "minecraft:gravel"); put(x, y, z, Structure.AIR); }
                    put(side < 0 ? xs + 1 : xe - 1, y, z1 - 2, "minecraft:mossy_cobblestone");
                    put(side < 0 ? xs : xe, y, z1 - 2, "minecraft:bamboo[age=0,leaves=large,stage=0]");
                    put(side < 0 ? xs : xe, y + 1, z1 - 2, "minecraft:bamboo[age=0,leaves=large,stage=0]");
                    put(side < 0 ? xs : xe, y + 2, z1 - 2, "minecraft:bamboo[age=0,leaves=small,stage=0]");
                }
            // incense in the front corners as before; chochin at the door; the rest from under the heri
            for (int[] c : new int[][]{{a, z0}, {b, z0}}) {
                put(c[0], y, c[1], "minecraft:chiseled_stone_bricks");
                put(c[0], y + 1, c[1], "minecraft:candle[candles=3,lit=true,waterlogged=false]");
            }
            for (int x : new int[]{cx - 2, cx + 2}) put(x, k.roomTop(), z0, warm(true));
            hiddenLights(heri, a, z0 + 1, b, z1 - 2, 5, y - 1);
        }

        // ------------------------------------------------ trophy hall
        void trophy(int a, int b, int lv) {
            clear(a, b, "trophy_hall");
            int cx = (a + b) / 2;
            fill(a, y - 1, z0, b, y - 1, z1, t == 1 ? "minecraft:deepslate_bricks" : "minecraft:deepslate_tiles");
            fill(cx - 2, y - 1, z0, cx + 2, y - 1, z0, "minecraft:polished_deepslate");          // the threshold
            // the procession: a pale runner with indigo heri, to the dais; the cross runner along the plinths
            for (int z = z0 + 1; z <= z1 - 3; z++) {
                put(cx - 1, y, z, indigo());
                put(cx, y, z, "minecraft:white_carpet");
                put(cx + 1, y, z, indigo());
            }
            fill(a + 1, y, z1 - 2, b - 1, y, z1 - 2, indigo());
            // pedestals in symmetric pairs along the side walls, heights 1-2-1, crystals / flowers on top
            int i = 0;
            for (int z = z0 + 3; z <= z1 - 5; z += 4, i++) {
                int h = i % 2 == 0 ? 1 : 2;
                for (int x : new int[]{a + 1, b - 1}) {
                    if (h == 2) put(x, y, z, "minecraft:polished_blackstone_wall");
                    put(x, y + h - 1, z, "minecraft:chiseled_polished_blackstone");
                    put(x, y + h, z, t >= 2 ? "minecraft:amethyst_cluster[facing=up,waterlogged=false]" : "minecraft:potted_fern");
                }
            }
            // the honour boards between them (as before: dark-oak plaques on the walls)
            for (int z = z0 + 4; z <= z1 - 5; z += 4)
                for (int dz = 0; dz <= 1; dz++) {
                    put(a, y + 2, z + dz, trapdoor("dark_oak", "east", "top", true));
                    put(b, y + 2, z + dz, trapdoor("dark_oak", "west", "top", true));
                }
            // the dais at the far end on the axis, between plinths: the grandest piece, the scroll over it
            put(cx, y, z1, "minecraft:polished_blackstone_bricks");
            put(cx, y + 1, z1, k.b("I"));
            if (t >= 2) put(cx, y + 2, z1, "minecraft:amethyst_cluster[facing=up,waterlogged=false]");
            put(cx, y + 4, z1, scroll("north"));
            // chigaidana (staggered shelves) in both back corners from level 2
            if (lv >= 2)
                for (int side : new int[]{-1, 1}) {
                    int xo = side < 0 ? a : b, xi = side < 0 ? a + 1 : b - 1;
                    put(xo, y, z1, "minecraft:spruce_planks");
                    put(xo, y, z1 - 1, "minecraft:spruce_planks");
                    put(xo, y + 1, z1 - 1, trapdoor("spruce", side < 0 ? "east" : "west", "bottom", false));
                    put(xi, y, z1, slab("dark_oak", "top"));
                    put(xo, y + 2, z1, slab("dark_oak", "top"));
                    put(xi, y + 1, z1, "minecraft:flower_pot");
                    put(xo, y + 3, z1, "minecraft:candle[candles=2,lit=true,waterlogged=false]");
                    put(xo, y + 1, z1, "minecraft:potted_azalea_bush");
                }
            // war banners from the beams as before (one beam at level 1, three from level 2)
            int mid = (z0 + z1) / 2;
            k.bannerBeam(a, b, mid, false);
            if (lv >= 2) { k.bannerBeam(a, b, z0 + 3, false); k.bannerBeam(a, b, z1 - 4, false); }
            // spotlighting: level 1 lanterns over the plinths as before; from level 2 a dark-oak coffer over the plinth
            // row with a lantern recessed over each plinth; ambient kept low
            List<int[]> pl = k.plinths();
            if (lv >= 2) {
                fill(a, y + 7, z1 - 3, b, y + 7, z1, "minecraft:dark_oak_planks");
                fill(a, y + 6, z1 - 3, b, y + 6, z1 - 3, beamX());
                for (int[] p : pl) put(p[0], y + 6, z1 - 1, warm(true));
            } else for (int[] p : pl) k.hangLantern(p[0], y + 4, p[2]);
            // the high scroll run on the side walls from level 2 (double height)
            if (lv >= 2) for (int z = z0 + 3; z <= z1 - 6; z += 5) { put(a, y + 9, z, scroll("east")); put(b, y + 9, z, scroll("west")); }
            // level 3: the gold frieze (as before), a backlit end wall above the coffer, noren at the door
            if (lv >= 3) {
                fill(a, y + 6, z1, b, y + 6, z1, "minecraft:gold_block");
                fill(a, y + 5, z1, b, y + 5, z1, "minecraft:" + (k.style == null ? "white" : k.accent.get("colour")) + "_wool");
                put(cx, y + 4, z1, scroll("north"));
                lining(a, b, z1 - 1, z1, y + 9, y + 12, t >= 2, java.util.Set.of());
                put(cx - 1, y + 3, z0, banner("south"));
                put(cx + 1, y + 3, z0, banner("south"));
            }
            // ambient: two soul accents by the dais, warm andon at the threshold, the rest from under the heri
            put(cx - 2, y, z1 - 1, t >= 2 ? soul(false) : warm(false));
            put(cx + 2, y, z1 - 1, t >= 2 ? soul(false) : warm(false));
            put(a + 1, y, z0, warm(false));
            put(b - 1, y, z0, warm(false));
            for (int z : new int[]{z0 + 5, z0 + 11}) { put(cx - 1, y - 1, z, HIDDEN); put(cx + 1, y - 1, z, HIDDEN); }
            // LM's spots stay air (the export lint enforces this)
            for (int[] p : pl) {
                fill(p[0], p[1], p[2], p[0], p[1] + 2, p[2], Structure.AIR);
                put(p[0], p[1], p[2] - 1, Structure.AIR);
            }
        }

        // ------------------------------------------------ master quarters
        void quarters(int a, int b, int lv) {
            clear(a, b, "quarters");
            int cx = (a + b) / 2;
            genkan(a, b, 1);
            List<int[]> heri = tatami(a, z0 + 1, b, z1 - 2, y - 1, true, null);
            // the garden (kamiza) wall: a shoji lining, backlit at level 3 on refined and up (the engawa door look), the
            // tokonoma-lite recessed in its middle: a raised spruce floor, a dark-oak post, a lowered lintel, the scroll
            // and an ikebana
            lining(a, b, z1 - 1, z1, y + 1, y + 3, t >= 2 && lv >= 3, java.util.Set.of());
            fill(a, y, z1 - 1, b, y, z1, "minecraft:dark_oak_planks");
            int t0 = cx - 2, t1 = cx + 2;
            fill(t0, y, z1 - 1, t1, y + 3, z1 - 1, Structure.AIR);
            fill(t0, y, z1 - 1, t1, y, z1 - 1, slab("spruce", "top"));
            fill(t0, y + 1, z1, t1, y + 3, z1, paper());
            fill(t0 - 1, y, z1 - 1, t0 - 1, y + 4, z1 - 1, POST);
            fill(t1 + 1, y, z1 - 1, t1 + 1, y + 4, z1 - 1, "minecraft:stripped_dark_oak_log[axis=y]");
            fill(t0, y + 3, z1 - 1, t1, y + 3, z1 - 1, beamX());
            put(cx, y + 2, z1 - 1, scroll("north"));
            put(cx + 1, y + 1, z1 - 1, "minecraft:potted_flowering_azalea_bush");
            put(cx - 1, y + 1, z1 - 1, "minecraft:candle[candles=2,lit=true,waterlogged=false]");
            // the futon (no bed): a white wool mattress two wide, the quilt in the style colour, white pillows at the head
            for (int x = cx - 1; x <= cx; x++) {
                put(x, y, z1 - 6, "minecraft:white_wool");
                put(x, y, z1 - 5, "minecraft:white_wool");
                put(x, y, z1 - 4, "minecraft:white_wool");
                put(x, y + 1, z1 - 6, seat());
                put(x, y + 1, z1 - 5, seat());
                put(x, y + 1, z1 - 4, "minecraft:white_carpet");
            }
            // the low desk with a tea set (west of the futon): a slab desk, a tray, button cups, zabuton both sides
            int dx = a + 4, dz = z1 - 9;
            fill(dx, y, dz, dx + 1, y, dz, slab("dark_oak", "top"));
            put(dx, y + 1, dz, "minecraft:polished_blackstone_pressure_plate[powered=false]");
            put(dx + 1, y + 1, dz, "minecraft:stone_button[face=floor,facing=north,powered=false]");
            fill(dx, y, dz + 1, dx + 1, y, dz + 1, seat());
            fill(dx, y, dz - 1, dx + 1, y, dz - 1, seat());
            put(dx - 1, y, dz, slab("spruce", "top"));
            put(dx - 1, y + 1, dz, warm(false));                                                  // andon
            // the tansu (east wall, by the door): stepped, drawer bands, button handles; the kimono rack beside it
            for (int z = z0 + 1; z <= z0 + 3; z++) {
                int h = 4 - (z - z0);
                for (int yy = 0; yy < h; yy++) put(b, y + yy, z, yy % 2 == 0 ? "minecraft:spruce_planks" : "minecraft:stripped_spruce_wood[axis=z]");
                for (int yy = 0; yy < h; yy++) put(b - 1, y + yy, z, "minecraft:stone_button[face=wall,facing=west,powered=false]");
            }
            int kz = z0 + 6;
            put(b - 1, y, kz, "minecraft:dark_oak_fence"); put(b - 1, y + 1, kz, "minecraft:dark_oak_fence");
            put(b - 1, y, kz + 3, "minecraft:dark_oak_fence"); put(b - 1, y + 1, kz + 3, "minecraft:dark_oak_fence");
            fill(b - 1, y + 2, kz, b - 1, y + 2, kz + 3, "minecraft:dark_oak_fence");
            put(b, y + 2, kz + 1, scroll("west"));                                                // the kimono (one banner)
            // level 2: the byobu screen beside the futon and the oshiire (closet) on the west wall, one panel slid open
            if (lv >= 2) {
                int[][] zig = {{cx - 3, z1 - 7, 0}, {cx - 4, z1 - 6, 1}, {cx - 3, z1 - 5, 0}, {cx - 4, z1 - 4, 1}};
                for (int[] p : zig)
                    for (int yy = y; yy <= y + 1; yy++) put(p[0], yy, p[1], trapdoor("birch", p[2] == 0 ? "east" : "west", "bottom", true));
                int oz = z1 - 9;
                for (int z = oz; z <= oz + 6; z++) {
                    boolean post = z == oz || z == oz + 3 || z == oz + 6;
                    for (int yy = y; yy <= y + 3; yy++) {
                        put(a, yy, z, "minecraft:spruce_planks");
                        put(a + 1, yy, z, post ? POST : paper());
                    }
                }
                fill(a + 1, y + 4, oz, a + 1, y + 4, oz + 6, beamZ());
                // the open bay (shelf, the folded spare futon); its panel slid in front of the other one
                fill(a, y, oz + 4, a + 1, y + 3, oz + 5, Structure.AIR);
                put(a, y, oz + 4, "minecraft:white_wool"); put(a, y, oz + 5, "minecraft:white_wool");
                put(a, y + 1, oz + 4, seat()); put(a, y + 1, oz + 5, "minecraft:white_carpet");
                put(a, y + 2, oz + 4, slab("spruce", "top")); put(a, y + 2, oz + 5, slab("spruce", "top"));
                put(a, y + 3, oz + 4, "minecraft:spruce_planks"); put(a, y + 3, oz + 5, "minecraft:spruce_planks");
                for (int z = oz + 2; z <= oz + 3; z++) for (int yy = y; yy <= y + 3; yy++) put(a + 2, yy, z, paper());
            }
            // level 3: noren at the door (the lining above turns backlit)
            if (lv >= 3) { put(cx - 1, y + 3, z0, banner("south")); put(cx + 1, y + 3, z0, banner("south")); }
            // light: chochin at the door, an andon by the futon, the rest from under the heri
            for (int x : new int[]{cx - 3, cx + 3}) put(x, k.roomTop(), z0, warm(true));
            put(cx + 2, y, z1 - 5, slab("spruce", "top")); put(cx + 2, y + 1, z1 - 5, warm(false));
            hiddenLights(heri, a, z0 + 1, b, z1 - 2, 6, y - 1);
        }

        /** The lofts keep their furniture; their floors become tatami with heri (no hidden lights: the loft floor is
         *  the room's ceiling below). */
        void loftFloor(int a, int b) {
            for (int z = z0; z <= z1; z++)
                for (int x = a; x <= b; x++) {
                    String below = get(x, my, z);
                    if (!below.contains("bamboo") && !below.contains("oak_planks")) continue;
                }
            int W = b - a + 1, H = z1 - z0 + 1;
            for (int v = 0; v < H; v++)
                for (int u = 0; u < W; u++) {
                    int x = a + u, z = z0 + v;
                    String f = get(x, my, z);
                    if (!(f.contains("bamboo") || f.endsWith("oak_planks"))) continue;
                    int band = v / 12, r = v % 12;
                    boolean xBand = r < 4;
                    boolean line = xBand ? r == 0 || (u + 2 + (band % 2) * 4) % 8 == 0 : r == 4 || u % 4 == 0;
                    if (u == 0 || v == 0 || u == W - 1 || v == H - 1) line = true;
                    put(x, my, z, mat(xBand));
                    if (line && air(x, my + 1, z)) put(x, my + 1, z, heri());
                }
            // andon: lanterns on spruce slabs along both side walls (the lofts had dark corners)
            for (int z = z0 + 2; z <= z1 - 2; z += 5)
                for (int x : new int[]{a, b})
                    if (air(x, my + 1, z) || get(x, my + 1, z).contains("carpet")) { put(x, my + 1, z, slab("spruce", "top")); put(x, my + 2, z, warm(false)); }
        }

        // ------------------------------------------------ rings hall
        void ringsHall() {
            int[] h = L.hall;
            int r = L.ringSize / 2;
            for (int i = 0; i < L.rings.size() && i < k.st.arenas; i++) {
                int cx = L.rings.get(i)[0], cz = L.rings.get(i)[1];
                // no lantern over a ring: the chains at cx +- 5 go (the rings keep their flush lights and corner lights)
                for (int dx : new int[]{-5, 5}) fill(cx + dx, y + 5, cz, cx + dx, k.ceilY - 1, cz, Structure.AIR);
                // tatami inside the border, the heri flush (nothing on a fight surface), the inlay ring and the lights kept
                tatami(cx - r + 1, cz - r + 1, cx + r - 1, cz + r - 1, y - 1, false, t == 1 ? "minecraft:spruce_planks" : "minecraft:dark_oak_planks");
                if (t >= 2)
                    for (int x = cx - r; x <= cx + r; x++)
                        for (int z = cz - r; z <= cz + r; z++)
                            if (Math.abs(Math.hypot(x - cx, z - cz) - 4.5) < 0.5) put(x, y - 1, z, k.b("I"));
                put(cx, y - 1, cz, k.b("K"));
                for (int[] sg : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) put(cx + sg[0] * 4, y - 1, cz + sg[1] * 4, k.b("K"));
                // the carpet boundary, inset 1 inside the border
                for (int q = -r + 1; q <= r - 1; q++)
                    for (int[] c : new int[][]{{cx + q, cz - r + 1}, {cx + q, cz + r - 1}, {cx - r + 1, cz + q}, {cx + r - 1, cz + q}})
                        put(c[0], y, c[1], heri());
                // the spruce walkway round the ring (between the border and the ring-out inlay), flush
                for (int x = cx - 11; x <= cx + 11; x++)
                    for (int z = cz - 11; z <= cz + 11; z++) {
                        int d = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                        if (d < r + 1 || x <= h[0] || x >= h[2] || z <= h[1] || z >= L.mezzZ[0]) continue;
                        String f = get(x, y - 1, z);
                        if (f.equals(k.b("F"))) put(x, y - 1, z, t == 2 ? "minecraft:stripped_spruce_wood[axis=y]" : "minecraft:spruce_planks");
                    }
                // dark-oak corner posts (the light on top stays)
                for (int[] c : new int[][]{{-r, -r}, {-r, r}, {r, -r}, {r, r}}) put(cx + c[0], y, cz + c[1], POST);
            }
            // a ring spot not bought yet keeps its five flush lights (the ring's own K blocks), so the empty hall floor is
            // never unlit (today it held light-0 floor there at basic); nothing stands on the future fight surface
            for (int i = k.st.arenas; i < L.rings.size(); i++) {
                int cx = L.rings.get(i)[0], cz = L.rings.get(i)[1];
                put(cx, y - 1, cz, k.b("K"));
                for (int[] sg : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) put(cx + sg[0] * 4, y - 1, cz + sg[1] * 4, k.b("K"));
            }
            // the kamiza: a tokonoma on the west end wall, on the aisle between the ring rows (the north wall is the
            // balcony and every other wall cell in front of it is inside a ring-out square): a paper back, a raised
            // spruce floor, dark-oak cheeks with the tokobashira at the front, a lowered lintel, the scroll lit by an
            // andon beside it, an ikebana off-centre; masterwork adds the kamidana shelf over the lintel
            int az = (L.rings.get(0)[1] + L.rings.get(3)[1] + 1) / 2, x0 = h[0] + 1, x1 = h[0] + 2;
            int za = az - 4, zb = az + 4;
            for (int z = za; z <= zb; z++) for (int yy = y; yy <= y + 9; yy++) for (int x = x0; x <= x1; x++) put(x, yy, z, Structure.AIR);
            fill(x0, y + 1, za, x0, y + 7, zb, paper());
            for (int z : new int[]{za, zb}) { fill(x1, y, z, x1, y + 7, z, POST); put(x0, y, z, POST); }
            fill(x0, y, za + 1, x1, y, zb - 1, slab("spruce", "top"));                           // the raised floor
            fill(x1, y + 4, za + 1, x1, y + 4, zb - 1, beamZ());                                 // the lowered lintel
            fill(x0, y + 8, za, x1, y + 8, zb, beamZ());                                         // the cap
            put(x1, y + 3, az, scroll("east"));                                                   // the hanging scroll
            put(x1, y + 1, az + 2, "minecraft:potted_flowering_azalea_bush");                    // ikebana, off-centre
            put(x1, y + 1, az - 2, warm(false));                                                  // the andon by the scroll
            if (t >= 3) {                                                                         // kamidana
                fill(x1, y + 5, az - 2, x1, y + 5, az + 2, slab("dark_oak", "top"));
                put(x1, y + 6, az, "minecraft:spruce_planks");
                put(x1, y + 7, az, slab("dark_oak", "bottom"));
                put(x1, y + 6, az - 1, "minecraft:candle[candles=1,lit=true,waterlogged=false]");
                put(x1, y + 6, az + 1, "minecraft:candle[candles=1,lit=true,waterlogged=false]");
            }
            // light where no ring's fight space is: lanterns hung under the balcony's front over the north wall strip,
            // and along the wall strips under the galleries
            for (int x = h[0] + 3; x < h[2] - 1; x += 6) put(x, y + L.balconyUp - 2, L.balconyZ[0], warm(true));
            // (the balcony's floor block is at y + up - 1: the lantern hangs from it)
            for (int z = L.balconyZ[1] + 3; z < L.mezzZ[0] - 1; z += 6) put(h[2] - 1, my - 1, z, warm(true));
            // the nafudakake (name board) on the east wall: dark-oak backing, birch slats, a little roof
            int ex = h[2] - 1;
            for (int z = az - 5; z <= az + 5; z++) {
                for (int yy = y + 1; yy <= y + 3; yy++) {
                    put(ex, yy, z, "minecraft:dark_oak_planks");
                    put(ex - 1, yy, z, (z + yy) % 2 == 0 ? trapdoor("birch", "west", "bottom", true) : Structure.AIR);
                }
                put(ex, y + 4, z, slab("dark_oak", "bottom"));
                put(ex - 1, y + 4, z, slab("dark_oak", "bottom"));
            }
            // the corridor through the south wing (main doors to the hall floor) was unlit: chochin under the walkway,
            // and the entrance genkan inside the main doors
            for (int z = L.wingZ + 3; z < h[3] - 1; z += 5)
                for (int x : new int[]{L.corridor[0] + 1, L.corridor[1] - 1}) {
                    if (!air(x, my, z)) put(x, my - 1, z, warm(true));
                    else k.hangLantern(x, y + 4, z);
                }
            fill(L.mainDoor[0], y - 1, h[3] - 2, L.mainDoor[1], y - 1, h[3] - 1, t == 1 ? "minecraft:polished_andesite" : "minecraft:polished_deepslate");
            // noren inside the main doors
            int md = (L.mainDoor[0] + L.mainDoor[1]) / 2;
            put(md - 1, y + 4, h[3] - 1, banner("north"));
            put(md + 1, y + 4, h[3] - 1, banner("north"));
        }

        // ------------------------------------------------ balcony
        void balcony(int lv) {
            int[] h = L.hall;
            int by = y + L.balconyUp - 1, s0 = L.mezzSide[0];
            int zf = L.balconyZ[1], zb = L.balconyZ[0];
            // clear the old dressing above the floor (the stairs at the west end stay)
            fill(h[0] + 4, by + 1, zb, h[2] - 1, by + 4, zf, Structure.AIR);
            // the rail: dark-oak newel posts over the posts below (a lantern on each), spruce fence with a trapdoor
            // handrail (fence posts, not logs: a log at rail height cut the low sightlines to the far rings)
            for (int x = h[0] + 4; x < s0 - 1; x++) {
                boolean newel = (x - (h[0] + 4)) % 8 == 0;
                if (newel) { put(x, by + 1, zf, "minecraft:dark_oak_fence"); put(x, by + 2, zf, warm(false)); }
                else { put(x, by + 1, zf, "minecraft:spruce_fence"); put(x, by + 2, zf, trapdoor("spruce", "south", "bottom", false)); }
            }
            // seating: a bench row (spruce stairs) at the back, zabuton on the floor in front; bays between the newels
            for (int x = h[0] + 5; x < h[2] - 1; x++) {
                int p = (x - (h[0] + 4)) % 8;
                if (p == 0) { put(x, by, zb + 2, HIDDEN); put(x, by + 1, zb + 2, seat()); continue; }  // andon: light under a cushion
                put(x, by + 1, zb + 1, stairs("spruce", "north", "bottom"));
                if (p % 2 == 1) put(x, by + 1, zb + 2, seat());
            }
            // the back wall: a pale shoji band over the aisle (posts on the newel line), one long scroll run; level 3
            // backlit (refined up) with banner bay dividers and the honour scroll in the middle
            int ly0 = by + 5, ly1 = by + 7;
            for (int x = h[0] + 4; x < h[2]; x++) {
                boolean post = (x - (h[0] + 4)) % 8 == 0;
                for (int yy = ly0; yy <= ly1; yy++) {
                    if (post) { put(x, yy, zb, POST); put(x, yy, zb + 1, POST); continue; }
                    if (lv >= 3 && t >= 2) {
                        put(x, yy, zb + 1, "minecraft:white_stained_glass_pane");
                        put(x, yy, zb, (x - (h[0] + 4)) % 8 == 4 && yy == ly0 + 1 ? HIDDEN : "minecraft:white_concrete");
                    } else {
                        put(x, yy, zb, paper());
                        put(x, yy, zb + 1, trapdoor(t == 1 ? "spruce" : "dark_oak", "south", "bottom", true));
                    }
                }
            }
            fill(h[0] + 4, ly0 - 1, zb, h[2] - 1, ly0 - 1, zb + 1, beamX());
            fill(h[0] + 4, ly1 + 1, zb, h[2] - 1, ly1 + 1, zb + 1, beamX());
            int mid = (h[0] + h[2]) / 2;
            // the scroll run: banners under the band; level 3 adds the honour scroll in the middle
            if (lv >= 2) for (int x = h[0] + 12; x < h[2] - 2; x += 16) if (Math.abs(x - mid) > 2) put(x, ly0 - 2, zb, scroll("south"));
            if (lv >= 3) put(mid, ly0 - 2, zb, scroll("south"));
        }

        // ------------------------------------------------ garden: the engawa along the south wing
        void engawa(int lv) {
            int[] h = L.hall;
            int zA = h[3] + 1, zB = L.footD - 1;
            int px0 = L.mainDoor[0] - 6, px1 = L.mainDoor[1] + 6;
            // the engawa: the walk along the south wing (the deck boards) loses its rail in front of the rooms
            for (int x = 0; x < L.footW; x++) {
                if (x >= px0 && x <= px1) continue;
                for (int z = zA; z <= zB; z++) if (get(x, y, z).contains("fence")) put(x, y, z, Structure.AIR);
            }
            // a raked gravel court sunk one block in front of each wing half (pale field, rake lines, boulders in odd
            // clusters), a half-slab step stone from the boards down into it at each room, a tsukubai by the meditation
            // room's step
            int cz0 = zB + 1, cz1 = zB + 8;
            for (int[] span : new int[][]{{h[0] + 1, px0 - 2}, {px1 + 2, h[2] - 1}})
                for (int x = span[0]; x <= span[1]; x++)
                    for (int z = cz0; z <= cz1; z++) {
                        if (!get(x, y - 1, z).contains("grass") || !air(x, y, z)) continue;
                        put(x, y - 1, z, Structure.AIR);
                        put(x, y - 2, z, (z - cz0) % 2 == 0 ? "minecraft:gravel" : "minecraft:light_gray_concrete_powder");
                    }
            // boulders in odd clusters (3 and 5), the biggest two high, set off the rooms' axes
            int[][] stones = {{h[0] + 9, cz0 + 4, 2}, {h[0] + 10, cz0 + 5, 1}, {h[0] + 8, cz0 + 5, 1},
                    {px0 - 9, cz0 + 5, 2}, {px0 - 8, cz0 + 6, 1}, {px0 - 10, cz0 + 4, 1}, {px0 - 7, cz0 + 5, 1}, {px0 - 9, cz0 + 6, 1},
                    {px1 + 9, cz0 + 4, 2}, {px1 + 10, cz0 + 5, 1}, {px1 + 8, cz0 + 5, 1},
                    {h[2] - 9, cz0 + 5, 2}, {h[2] - 8, cz0 + 4, 1}, {h[2] - 10, cz0 + 6, 1}};
            for (int[] st : stones) {
                if (!air(st[0], y - 1, st[1]) || get(st[0], y - 2, st[1]).contains("grass")) continue;
                put(st[0], y - 1, st[1], st[2] == 2 ? "minecraft:mossy_cobblestone" : "minecraft:andesite");
                if (st[2] == 2) put(st[0], y, st[1], "minecraft:mossy_cobblestone_wall");
            }
            for (Map.Entry<String, int[]> e : L.rooms.entrySet()) {
                int cx = (e.getValue()[0] + e.getValue()[1]) / 2;
                if (k.st.level(e.getKey()) <= 0 || !air(cx, y - 1, cz0)) continue;
                put(cx, y - 1, cz0, "minecraft:smooth_stone_slab[type=bottom,waterlogged=false]");
                if (e.getKey().equals("meditation")) {
                    put(cx + 2, y - 1, cz0, "minecraft:mossy_stone_bricks");
                    put(cx + 2, y, cz0, "minecraft:water_cauldron[level=3]");
                    put(cx + 3, y - 1, cz0, "minecraft:mossy_cobblestone");
                    put(cx + 1, y - 1, cz0 + 1, "minecraft:andesite");
                }
            }
            for (int x = 2; x < L.footW - 2; x += 3) {
                if (x >= px0 && x <= px1) continue;
                int z = zA + 1;
                int top = -1;
                for (int yy = y + 3; yy < k.s.sy - 1; yy++) if (!air(x, yy, z)) { top = yy; break; }
                if (top < 0 || top > y + 18) continue;
                put(x, top - 1, z, warm(true));
            }
        }
    }

    // ================================================================== stats
    static String stats(DojoKit ko, DojoKit kn, int t) throws Exception {
        LIBINFO = BlockLib.library();
        StringBuilder b = new StringBuilder();
        b.append(String.format(Locale.ROOT, "Ki showcase, hall tier %d, every room level %d (today vs mockup)%n", t, t));
        Map<String, int[]> regions = regions(kn);
        int[][] dOld = dark(ko, regions), dNew = dark(kn, regions);
        b.append(String.format(Locale.ROOT, "%-14s %22s %22s %16s%n", "region", "floor cells <8 (t/new)", "light-0 cells (t/new)", "block ents (t/new)"));
        int i = 0, sumO = 0, sumN = 0;
        for (String r : regions.keySet()) {
            int teO = te(ko, regions.get(r)), teN = te(kn, regions.get(r));
            b.append(String.format(Locale.ROOT, "%-14s %10d / %-10d %10d / %-10d %7d / %-7d%n", r, dOld[i][0], dNew[i][0], dOld[i][1], dNew[i][1], teO, teN));
            sumO += dOld[i][0]; sumN += dNew[i][0];
            i++;
        }
        int[] wo = wholeDark(ko), wn = wholeDark(kn);
        b.append(String.format(Locale.ROOT, "whole plot (BuildLint DARK, floor below 8 inside): today %d, mockup %d; light-0 floor cells inside: today %d, mockup %d%n",
                wo[0], wn[0], wo[1], wn[1]));
        b.append(String.format(Locale.ROOT, "hall + rooms + lofts + balcony total below 8: today %d, mockup %d%n", sumO, sumN));
        b.append(sightlines(ko, "today")).append(sightlines(kn, "mockup"));
        return b.toString();
    }

    /** Regions {x0, y0, z0, x1, y1, z1} in plot coordinates. */
    static Map<String, int[]> regions(DojoKit k) {
        DojoKit.Layout L = k.L;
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
    static int[][] dark(DojoKit k, Map<String, int[]> regions) throws Exception {
        BuildLint l = new BuildLint(k.s, DojoKit.LIB);
        int[][] out = new int[regions.size()][2];
        int i = 0;
        for (int[] r : regions.values()) {
            for (int yy = r[1]; yy <= r[4]; yy++)
                for (int z = r[2]; z <= r[5]; z++)
                    for (int x = r[0]; x <= r[3]; x++) {
                        if (!k.s.isAirOrVoid(x, yy, z) && !Structure.name(k.s.get(x, yy, z)).endsWith("carpet")) continue;
                        if (!l.floorAt(x, yy, z)) continue;
                        int[] lt = l.light.lightAt(x, yy, z);
                        if (lt[0] >= 12) continue;
                        int lv = Math.max(lt[0], lt[1]);
                        if (lv < 8) { out[i][0]++; if (System.getenv("D8") != null && r[0] - k.fx <= 22 && r[3] - k.fx >= 4 && r[3] - k.fx <= 22) System.err.println("D8 " + (x - k.fx) + " " + yy + " " + (z - k.fz) + " " + lv); }
                        if (lv == 0) { out[i][1]++; if (System.getenv("DARK_DUMP") != null && out[i][1] <= 400) System.err.println("L0 " + (x - k.fx) + " " + yy + " " + (z - k.fz)); }
                    }
            i++;
        }
        return out;
    }

    /** BuildLint's own DARK count over the whole plot (its rule: air standing spots inside), and light-0 spots. */
    static int[] wholeDark(DojoKit k) throws Exception {
        BuildLint l = new BuildLint(k.s, DojoKit.LIB);
        Structure s = k.s;
        int n = 0, z0 = 0;
        for (int y = 1; y < s.sy - 1; y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            if (!s.isAirOrVoid(x, y, z) || s.isVoid(x, y, z) || !l.floorAt(x, y, z)) continue;
            int[] lt = l.light.lightAt(x, y, z);
            if (lt[0] >= 12) continue;
            int lv = Math.max(lt[0], lt[1]);
            if (lv < 8) n++;
            if (lv == 0) { z0++; if (System.getenv("DARK_DUMP") != null) System.err.println("W0 " + (x - k.fx) + " " + y + " " + (z - k.fz)); }
        }
        return new int[]{n, z0};
    }

    static int te(DojoKit k, int[] r) {
        int n = 0;
        for (int yy = r[1]; yy <= r[4]; yy++) for (int z = r[2]; z <= r[5]; z++) for (int x = r[0]; x <= r[3]; x++)
            if (!k.s.isAirOrVoid(x, yy, z) && BuildLint.isBlockEntity(Structure.name(k.s.get(x, yy, z)))) n++;
        return n;
    }

    /** From seated eye height on the balcony (west end, centre, east end of the front row), the share of each bought
     *  ring's floor cells (17 x 17) a straight line reaches without passing through a solid or partial block. */
    static String sightlines(DojoKit k, String who) {
        DojoKit.Layout L = k.L;
        Structure s = k.s;
        int by = k.floorY + L.balconyUp - 1;
        double ey = by + 1 + 1.4, ez = k.fz + L.balconyZ[0] + 1.5;               // the bench row (stairs), seated
        double[] xs = {k.fx + L.hall[0] + 9.5, k.fx + (L.hall[0] + L.hall[2]) / 2.0 + .5, k.fx + L.mezzSide[0] - 3.5};
        StringBuilder b = new StringBuilder("balcony sightlines (" + who + ", seated eye " + String.format(Locale.ROOT, "%.1f", ey - by - 1.5) + " over the bench seat): ");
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
            // a full opaque block stops the line; rails (fence + trapdoor), lanterns and posts' gaps are see-through
            // enough at this scale only when not opaque
            BlockLib.Info in = LIBINFO.get(n2);
            if (in != null && !in.opaque() && !n2.endsWith("_stairs") && !n2.endsWith("_slab")) continue;
            return false;
        }
        return true;
    }

    /** Block entities per room box at hall tier {@code t}, rooms at levels 1, 2 and 3: today vs the mockup. */
    static void teTable(String[] a) throws Exception {
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[3]).toPath())).read());
        DojoKit.Layout L = DojoKit.Layout.of(recipe);
        BuildStyle.lib();
        DojoKit.LIB = new BlockLib(BlockLib.mods());
        Structure[] old = halls(a[1]), neu = halls(a[2]);
        StringBuilder b = new StringBuilder("Block entities per room box (banners, beds, campfires, lecterns, brewing stands...), Ki; today / mockup\n");
        for (int t : new int[]{1, 3}) {
            b.append("hall tier ").append(t).append('\n');
            Map<String, String> rows = new LinkedHashMap<>();
            for (int lv = 1; lv <= 3; lv++) {
                DojoKit.State st = DojoKit.State.showcase("ki", t);
                for (String p : DojoKit.State.PARTS) st.lv.put(p, lv);
                DojoKit.frame(old, L.margin);
                DojoKit ko = new DojoKit(old[t - 1], L, st);
                ko.build();
                DojoKit.frame(neu, L.margin);
                DojoKit kn = new DojoKit(neu[t - 1], L, st);
                buildNew(kn);
                for (Map.Entry<String, int[]> e : regions(kn).entrySet()) {
                    String cell = String.format(Locale.ROOT, "L%d %2d / %-2d", lv, te(ko, e.getValue()), te(kn, e.getValue()));
                    rows.merge(e.getKey(), cell, (x, y) -> x + "   " + y);
                }
            }
            for (Map.Entry<String, String> e : rows.entrySet()) b.append(String.format(Locale.ROOT, "  %-16s %s%n", e.getKey(), e.getValue()));
        }
        Files.writeString(new File(a[4]).toPath(), b.toString());
        System.out.print(b);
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
