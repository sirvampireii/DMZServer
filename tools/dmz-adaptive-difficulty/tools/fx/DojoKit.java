import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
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
 * DojoKit - the LM dojo's interior and grounds on top of a BuildKit hall (LegacyMechanics 4.7.68).
 * <p>
 * The toolkit builds the hall's shell from a recipe (tools/dojo/hall_t1..3.json: BuildKit, japanese style). This fills
 * the gap BuildKit has no part for: the rooms inside one hall. Every position comes from the recipe's "dojo" section
 * (foundation coordinates: x / z from the north-west corner of parts[0], the foundation terrace):
 * <pre>
 *   hall      the hall walls [x0, z0, x1, z1]            rings / ringSize   ring centres on the hall floor (up to 6)
 *   wingZ     the partition between the hall floor and the south wing; rooms {name: [xFrom, xTo]}; corridor [x0, x1]
 *   balcony   {"z": [z0, z1], "up": 5}: the spectator mezzanine on the north wall, "up" layers above the floor
 *   doors     main [x0, x1] in the south wall, porch [z0, z1] (the entrance porch BuildKit builds)
 *   spawn / spectate   [x, z] landing points (outside the porch / on the balcony)
 *   mezzanine {"z": [z0, z1], "side": [x0, x1]} (4.8.4): the walkway along the front of the south wing at the balcony's
 *             level (its rail on row z0, stairs up from the hall floor at the west wall) and the gallery up the east
 *             wall that joins the balcony
 * </pre>
 * 4.8.4: the hall is two 8-layer storeys high. The rooms stay one storey; above them the mezzanine: a tea room and
 * library loft over the meditation room, the elite desks over the master quarters, a gallery over the training hall
 * (open to the roof, style banners hanging from its beams), and the trophy hall open to the roof (double height, war
 * banners hanging from its beams, six plinth spots kept clear for LM's trophies). The garden is a designed outdoor
 * space: level 1 a walking path round the hall with stone lanterns and trees, 2 adds a pond and seating, 3 adds a
 * sparring yard, banners and full planting.
 * A dojo is built from its STATE, the same one LM keeps (DojoCatalog): the number of rings (a new dojo has one, the
 * free sparring mat), the level of each room (training hall, meditation, spectator balcony, trophy hall, master
 * quarters, garden; 0 = not bought: the space stays empty), and the style (none until the master picks one). The hall's
 * look follows the rings like LM's look tier (1-2 rings basic, 3-4 refined, 5-6 masterwork). Tiers set the materials
 * (BuildKit's style per recipe + the interior palettes below); styles set only the accents (banners, ring inlays,
 * cushions, room dressing).
 * <pre>
 *   DojoKit make &lt;hall_t1.nbt,hall_t2.nbt,hall_t3.nbt&gt; &lt;recipe.json&gt; &lt;outNbtDir&gt; &lt;outPictureDir&gt; [-only name] [-noviews]
 *      dojo_start.nbt (a new dojo) and dojo_&lt;style&gt;_t&lt;tier&gt;.nbt (everything at one tier), their pictures, and the
 *      upgrade previews below for the menus (-only start | style_tN | upgrades)
 *   DojoKit upgrade &lt;halls&gt; &lt;recipe.json&gt; &lt;state&gt; &lt;upgrade id&gt; &lt;out prefix&gt;
 *      what one upgrade adds: &lt;prefix&gt;_now.png and _after.png (a close-up of that part of the dojo before and after,
 *      roof off) and _map.png (the floor plan with the new blocks green). A state is "start" or
 *      "[style:]arenas=4,training_hall=1,..." ("all=1" sets every room).
 * </pre>
 */
public final class DojoKit {
    static final String[] STYLES = {"ki", "melee", "strike", "evasion"};
    static final Map<String, String> STYLE_NAMES = Map.of("ki", "Ki Masters", "melee", "Melee", "strike", "Strike Moves",
            "evasion", "Evasion");
    static final String[] TIER_NAMES = {"", "Basic", "Refined", "Masterwork"};

    /** Interior palettes per tier (the shell's own materials come from the BuildKit recipe). */
    static final List<Map<String, String>> BONES = List.of(Map.of(),
            Map.ofEntries(Map.entry("F", "oak_planks"), Map.entry("Y", "oak_planks"), Map.entry("P", "spruce_log[axis=y]"),
                    Map.entry("J", "spruce_planks"), Map.entry("W", "birch_planks"), Map.entry("Q", "spruce_planks"),
                    Map.entry("S", "spruce_stairs"), Map.entry("H", "spruce_fence"), Map.entry("O", "dirt_path"),
                    Map.entry("C", "spruce_planks"), Map.entry("G", "red_concrete")),
            Map.ofEntries(Map.entry("F", "spruce_planks"), Map.entry("Y", "stripped_bamboo_block[axis=x]"),
                    Map.entry("P", "dark_oak_log[axis=y]"), Map.entry("J", "dark_oak_planks"), Map.entry("W", "white_concrete"),
                    Map.entry("Q", "dark_oak_planks"), Map.entry("S", "dark_oak_stairs"), Map.entry("H", "dark_oak_fence"),
                    Map.entry("O", "gravel"), Map.entry("C", "spruce_planks"), Map.entry("G", "red_concrete")),
            Map.ofEntries(Map.entry("F", "dark_oak_planks"), Map.entry("Y", "stripped_bamboo_block[axis=x]"),
                    Map.entry("P", "stripped_dark_oak_log[axis=y]"), Map.entry("J", "dark_oak_planks"),
                    Map.entry("W", "white_concrete"), Map.entry("Q", "stripped_dark_oak_wood[axis=y]"),
                    Map.entry("S", "dark_oak_stairs"), Map.entry("H", "dark_oak_fence"), Map.entry("O", "polished_andesite"),
                    Map.entry("C", "dark_oak_planks"), Map.entry("G", "red_concrete")));

    /** Style accents per tier: A banner / cloth colour, B ring border, I inlay, L light, M cushions, D and E the
     *  training area's dummies and drill pieces, V leaves. */
    static final Map<String, List<Map<String, String>>> ACCENTS = new LinkedHashMap<>();
    static {
        ACCENTS.put("ki", List.of(Map.of(),
                acc("light_blue", "light_blue_concrete", "calcite", "lantern[hanging=false]", "light_blue_carpet", "white_wool", "light_blue_wool", "azalea_leaves"),
                acc("light_blue", "light_blue_concrete", "light_blue_glazed_terracotta", "soul_lantern[hanging=false]", "light_blue_carpet", "calcite", "light_blue_stained_glass", "azalea_leaves"),
                acc("cyan", "cyan_concrete", "diamond_block", "soul_lantern[hanging=false]", "cyan_carpet", "beacon", "sea_lantern", "flowering_azalea_leaves")));
        ACCENTS.put("melee", List.of(Map.of(),
                acc("red", "red_wool", "hay_block[axis=y]", "lantern[hanging=false]", "red_carpet", "hay_block[axis=y]", "target", "oak_leaves"),
                acc("red", "red_concrete", "hay_block[axis=y]", "lantern[hanging=false]", "red_carpet", "hay_block[axis=y]", "target", "oak_leaves"),
                acc("red", "red_concrete", "gold_block", "lantern[hanging=false]", "red_carpet", "hay_block[axis=y]", "target", "cherry_leaves")));
        ACCENTS.put("strike", List.of(Map.of(),
                acc("orange", "andesite", "smooth_stone", "lantern[hanging=false]", "gray_carpet", "anvil[facing=north]", "smooth_stone", "oak_leaves"),
                acc("orange", "orange_terracotta", "polished_andesite", "lantern[hanging=false]", "orange_carpet", "anvil[facing=north]", "iron_block", "oak_leaves"),
                acc("orange", "orange_concrete", "copper_block", "lantern[hanging=false]", "orange_carpet", "anvil[facing=north]", "iron_block", "oak_leaves")));
        ACCENTS.put("evasion", List.of(Map.of(),
                acc("green", "bamboo_block[axis=y]", "moss_block", "lantern[hanging=false]", "green_carpet", "bamboo_block[axis=y]", "moss_block", "oak_leaves"),
                acc("green", "stripped_bamboo_block[axis=y]", "moss_block", "lantern[hanging=false]", "lime_carpet", "bamboo_block[axis=y]", "azalea", "azalea_leaves"),
                acc("lime", "emerald_block", "moss_block", "lantern[hanging=false]", "lime_carpet", "bamboo_block[axis=y]", "flowering_azalea", "cherry_leaves")));
    }

    /** A new dojo has no style yet: plain accents, no banners. */
    static final List<Map<String, String>> NEUTRAL = List.of(Map.of(),
            acc("white", "light_gray_concrete", "smooth_stone", "lantern[hanging=false]", "white_carpet", "hay_block[axis=y]", "target", "oak_leaves"),
            acc("white", "light_gray_concrete", "polished_andesite", "lantern[hanging=false]", "white_carpet", "hay_block[axis=y]", "target", "oak_leaves"),
            acc("white", "gray_concrete", "polished_andesite", "lantern[hanging=false]", "white_carpet", "hay_block[axis=y]", "target", "cherry_leaves"));

    static Map<String, String> acc(String colour, String b, String i, String l, String m, String d, String e, String v) {
        String k = switch (colour) {                    // K: the light set flush into a ring floor, in the style's colour
            case "light_blue", "cyan" -> "sea_lantern";
            case "red", "white" -> "ochre_froglight[axis=y]";
            case "orange" -> "shroomlight";
            default -> "verdant_froglight[axis=y]";
        };
        return Map.of("A", colour + "_wool", "colour", colour, "B", b, "I", i, "L", l, "M", m, "D", d, "E", e,
                "V", v + "[distance=7,persistent=true,waterlogged=false]", "K", k);
    }

    // ------------------------------------------------------------------ state (what LM keeps per dojo)
    static final class State {
        static final List<String> PARTS = List.of("training_hall", "meditation", "spectator", "trophy_hall", "quarters", "garden");
        String style;                                   // null: not picked yet
        int arenas = 1;                                 // a new dojo has one ring, the free sparring mat
        final Map<String, Integer> lv = new LinkedHashMap<>();

        State() { for (String p : PARTS) lv.put(p, 0); }

        static State start() { return new State(); }

        static State showcase(String style, int tier) {
            State s = new State();
            s.style = style;
            s.arenas = 2 * tier;
            for (String p : PARTS) s.lv.put(p, tier);
            return s;
        }

        /** "start", or "[style:]arenas=4,training_hall=1,..." ("all=n" sets every room). */
        static State parse(String spec) {
            State s = new State();
            if (spec.equals("start")) return s;
            int c = spec.indexOf(':');
            if (c > 0) { s.style = spec.substring(0, c); spec = spec.substring(c + 1); }
            for (String kv : spec.split(",")) {
                if (kv.isBlank()) continue;
                String[] p = kv.split("=");
                int n = Integer.parseInt(p[1].trim());
                String k = p[0].trim();
                if (k.equals("arenas")) s.arenas = n;
                else if (k.equals("all")) for (String q : PARTS) s.lv.put(q, n);
                else if (s.lv.containsKey(k)) s.lv.put(k, n);
                else throw new IllegalArgumentException("unknown part " + k + " (arenas, all, " + PARTS + ")");
            }
            return s;
        }

        int level(String id) { return id.equals("arena") ? arenas : lv.getOrDefault(id, 0); }
        /** LM's look tier for the rings, which the whole hall follows. */
        int forceTier;                                  // export: a hall tier with no rings yet (0: from the rings)
        int hallTier() { return forceTier > 0 ? forceTier : 1 + (Math.min(Math.max(arenas, 1), 6) - 1) / 2; }

        State with(String id) {
            State s = new State();
            s.style = style; s.arenas = arenas; s.lv.putAll(lv); s.forceTier = forceTier;
            if (id.equals("arena")) s.arenas = Math.min(6, arenas + 1);
            else s.lv.put(id, Math.min(3, lv.get(id) + 1));
            return s;
        }
    }

    // ------------------------------------------------------------------ layout (the recipe's "dojo" section)
    static final class Layout {
        int[] hall, corridor, mainDoor, porch, spawn, spectate, balconyZ, mezzZ, mezzSide;
        int ringSize, wingZ, balconyUp, margin;
        List<int[]> rings = new ArrayList<>();
        Map<String, int[]> rooms = new LinkedHashMap<>();
        int footW, footD, footX0, footZ0;   // parts[0] in recipe coordinates
        int hallH;                          // parts[1]: floors x floorH, the hall body's height in layers

        static int[] ints(Object o) {
            List<?> l = (List<?>) o;
            int[] r = new int[l.size()];
            for (int i = 0; i < r.length; i++) r[i] = ((Number) l.get(i)).intValue();
            return r;
        }

        static Layout of(Map<String, Object> recipe) {
            Layout L = new Layout();
            Map<String, Object> d = ModelPreview.obj(recipe.get("dojo"));
            if (d == null) throw new IllegalArgumentException("the recipe has no \"dojo\" section");
            L.hall = ints(d.get("hall"));
            L.ringSize = ((Number) d.get("ringSize")).intValue();
            for (Object o : (List<?>) d.get("rings")) L.rings.add(ints(o));
            L.wingZ = ((Number) d.get("wingZ")).intValue();
            L.corridor = ints(d.get("corridor"));
            for (Map.Entry<String, Object> e : ModelPreview.obj(d.get("rooms")).entrySet()) L.rooms.put(e.getKey(), ints(e.getValue()));
            Map<String, Object> b = ModelPreview.obj(d.get("balcony"));
            L.balconyZ = ints(b.get("z"));
            L.balconyUp = ((Number) b.get("up")).intValue();
            Map<String, Object> doors = ModelPreview.obj(d.get("doors"));
            L.mainDoor = ints(doors.get("main"));
            L.porch = ints(doors.get("porch"));
            L.spawn = ints(d.get("spawn"));
            L.spectate = ints(d.get("spectate"));
            L.margin = ((Number) d.getOrDefault("margin", 14)).intValue();
            Map<String, Object> mz = ModelPreview.obj(d.get("mezzanine"));
            if (mz == null) throw new IllegalArgumentException("the recipe's dojo section has no \"mezzanine\" (LM 4.8.4)");
            L.mezzZ = ints(mz.get("z"));
            L.mezzSide = ints(mz.get("side"));
            Map<String, Object> p0 = ModelPreview.obj(((List<?>) recipe.get("parts")).get(0));
            int[] size = ints(p0.get("size")), at = ints(p0.get("at"));
            L.footW = size[0]; L.footD = size[1];
            L.footX0 = at[0] - size[0] / 2; L.footZ0 = at[1] - size[1] / 2;
            Map<String, Object> p1 = ModelPreview.obj(((List<?>) recipe.get("parts")).get(1));
            L.hallH = ((Number) p1.get("floors")).intValue() * ((Number) p1.get("floorH")).intValue();
            return L;
        }
    }

    // ------------------------------------------------------------------ one dojo
    final Structure s;          // the whole plot
    final Layout L;
    final Map<String, String> bone, accent;
    final State st;
    final int tier;
    final String style;         // null: not picked yet
    int fx, fz, floorY, ceilY;  // the foundation's north-west corner in plot coordinates; the floor (standing level)

    /** {@code hall}: the BuildKit shell of the state's hall tier. */
    DojoKit(Structure hall, Layout L, State st) {
        this.L = L; this.st = st; this.tier = st.hallTier(); this.style = st.style;
        this.bone = BONES.get(tier);
        this.accent = style == null ? NEUTRAL.get(tier) : ACCENTS.get(style).get(tier);
        int m = L.margin;
        // where the foundation sits inside the hall structure: the extent of its lowest layer
        int[] f = foot(hall);
        int bx = f[0], bz = f[1], by = f[2];
        // 4.8.5 D7: every tier is placed in one frame (the largest shell's extent round the foundation), so the tiers
        // can differ in shape (eaves, roof pitch, porch) while the foundation, and every index position, stay put
        int[] fr = FRAME != null ? FRAME : new int[]{bx, bz, hall.sx, hall.sy, hall.sz};
        // 2026-12-13 (pagoda): the plot keeps LM's height whatever the roofs reach (the shells stand from plot y 1)
        if (fr[3] + 1 > PLOT_H - 2) throw new IllegalStateException("the hall shells are " + fr[3] + " tall: they need a plot over "
                + PLOT_H + " high (LM's dojo plot height); lower the roofs");
        s = new Structure(fr[2] + 2 * m, PLOT_H, fr[4] + 2 * m);
        fx = m + fr[0]; fz = m + fr[1];
        s.fill(0, 0, 0, s.sx - 1, 0, s.sz - 1, "minecraft:grass_block[snowy=false]");
        s.paste(hall, fx - bx, 1 - by, fz - bz, true);
        // the floor: the first air above a block in the middle of the hall floor
        int cx = fx + (L.hall[0] + L.hall[2]) / 2, cz = fz + (L.hall[1] + L.wingZ) / 2;
        floorY = -1;
        for (int y = 1; y < s.sy && floorY < 0; y++) if (s.isAirOrVoid(cx, y, cz) && s.isBlock(cx, y - 1, cz)) floorY = y;
        if (floorY < 0) throw new IllegalStateException("no hall floor found");
        ceilY = floorY - 1 + L.hallH;                   // the top of the hall's walls: DojoKit lays the ceiling there
        // The ground comes up to the hall's floor: the grounds, the path and the porch are one level, so nobody has to
        // climb the foundation to get in (dirt under, grass on top, round whatever the hall already fills).
        for (int z = 0; z < s.sz; z++)
            for (int x = 0; x < s.sx; x++)
                for (int y = 0; y < floorY; y++)
                    if (s.isAirOrVoid(x, y, z))
                        s.set(x, y, z, y == floorY - 1 ? "minecraft:grass_block[snowy=false]" : "minecraft:dirt");
    }

    /** The foundation's place in a hall structure: {x, z} of its lowest layer's north-west corner, and that layer. */
    static int[] foot(Structure hall) {
        int bx = Integer.MAX_VALUE, bz = Integer.MAX_VALUE, by = -1;
        for (int y = 0; y < hall.sy && by < 0; y++)
            for (int z = 0; z < hall.sz; z++) for (int x = 0; x < hall.sx; x++)
                if (hall.isBlock(x, y, z)) { by = y; bx = Math.min(bx, x); bz = Math.min(bz, z); }
        return new int[]{bx, bz, by};
    }

    /** 4.8.5 D7: the frame every tier's shell is placed in {foundation x, foundation z, width, height, depth}: the
     *  largest reach of the three shells on each side of the foundation (null: each shell its own size). */
    static int[] FRAME;

    /** The plot's height in blocks: LM's dojo plots are 58 high (before the pagoda roofs it was the tallest shell + 14,
     *  which came to 58; stacked roofs would have made it 66). */
    static final int PLOT_H = 58;

    /** 4.8.5 D7: every plot cell (Structure.pack) any tier's shell fills: placing a hall clears those of them it leaves
     *  empty (another tier's roof, eaves or porch), and only those, so the base files stay small. */
    static java.util.Set<Integer> SHELLS;

    static void frame(Structure[] halls, int margin) { frame(halls, margin, LEGACY); }

    /** 2026-12-13 (pagoda): the shells of earlier hall shapes (tools/dojo/legacy: hall version 2 from 4.8.4, versions 3
     *  and 4 from 4.8.5 to 4.8.15). LM places a new hall shape's base over the old build without clearing it, so the
     *  base must clear every cell an older shell could have left (their steeper roofs stand above the pagoda's hall
     *  roof); they join {@link #SHELLS} and never the frame. Set by the -legacy option. */
    static Structure[] LEGACY = new Structure[0];

    static void frame(Structure[] halls, int margin, Structure[] legacy) {
        int l = 0, r = 0, n = 0, so = 0, up = 0, below = 0;
        for (Structure h : halls) {
            int[] f = foot(h);
            l = Math.max(l, f[0]); r = Math.max(r, h.sx - f[0]);
            n = Math.max(n, f[1]); so = Math.max(so, h.sz - f[1]);
            up = Math.max(up, h.sy - f[2]); below = Math.max(below, f[2]);
        }
        FRAME = new int[]{l, n, l + r, up + below, n + so};
        SHELLS = new java.util.HashSet<>();
        List<Structure> all = new ArrayList<>(List.of(halls));
        all.addAll(List.of(legacy));
        for (Structure h : all) {
            int[] f = foot(h);
            int ox = margin + l - f[0], oy = 1 - f[2], oz = margin + n - f[1];
            for (int y = 0; y < h.sy; y++) for (int z = 0; z < h.sz; z++) for (int x = 0; x < h.sx; x++)
                if (h.isBlock(x, y, z)) SHELLS.add(Structure.pack(ox + x, oy + y, oz + z));
        }
    }

    /** True when another tier's shell may have a block at plot (x, y, z) (every cell when no frame is set). */
    static boolean shell(int x, int y, int z) { return SHELLS == null || SHELLS.contains(Structure.pack(x, y, z)); }

    String b(String k) {
        String v = accent.containsKey(k) ? accent.get(k) : bone.get(k);
        if (v == null) throw new IllegalArgumentException("no block for " + k);
        return v.contains(":") ? v : "minecraft:" + v;
    }
    void put(int x, int y, int z, String state) { if (state == null) return; s.set(fx + x, y, fz + z, state.contains(":") ? state : "minecraft:" + state); }
    void fill(int x0, int y0, int z0, int x1, int y1, int z1, String state) {
        s.fill(fx + Math.min(x0, x1), Math.min(y0, y1), fz + Math.min(z0, z1), fx + Math.max(x0, x1), Math.max(y0, y1), fz + Math.max(z0, z1),
                state.contains(":") ? state : "minecraft:" + state);
    }
    String air() { return Structure.AIR; }
    /** The style's banner; null (nothing placed) until a style is picked. */
    String banner(String facing) {
        return style == null ? null : "minecraft:" + accent.get("colour") + "_wall_banner[facing=" + facing + "]";
    }

    // ------------------------------------------------------------------ the build
    void build() {
        interior();
        hallFloor(st.arenas);
        mezzanine();
        wing();
        if (st.level("spectator") > 0) balcony(st.level("spectator"));
        doors();
        outside();
        grounds(st.level("garden"));
        if (st.level("garden") > 0) canopyPockets();
        new DojoRooms(this).all();                     // 2026-12-13: the rooms in the STYLE_SPEC "Interiors" grammar
        roofHollow();
        groundAir();
        s.connect(BuildStyle::joins);                   // rails, garden walls and stairs as the game shapes them
    }

    /** 4.8.4: named spots (plot x, y, z) the build records as it places them; the export writes them into the index's
     *  "checks" (see {@link #CHECKS}), which the test rig reads back from the placed blocks in game. */
    final Map<String, int[]> marks = new LinkedHashMap<>();
    void mark(String n, int x, int y, int z) { marks.putIfAbsent(n, new int[]{x, y, z}); }
    void markF(String n, int x, int y, int z) { mark(n, fx + x, y, fz + z); }
    /** 2026-12-13: a check's spot moved by DojoRooms (the furnishing that replaced the one first marked). */
    void remarkF(String n, int x, int y, int z) { marks.put(n, new int[]{fx + x, y, fz + z}); }

    /** id, the part that builds it ("hall": every hall), from which level, what the block's id contains ("air",
     *  "solid": any block, "!x": anything but x), what it shows. Below that level the block must not match (except
     *  "hall" and level 0 checks, which hold at every level). */
    static final String[][] CHECKS = {
        {"walkway_floor", "hall", "0", "solid", "the mezzanine walkway's floor"},
        {"walkway_air", "hall", "0", "air", "headroom on the walkway"},
        {"walkway_rail", "hall", "0", "fence", "the walkway's rail over the hall floor"},
        {"walkway_stairs", "hall", "0", "stairs", "the stairs up from the hall floor"},
        {"walkway_top_step", "hall", "0", "stairs", "the top step, level with the walkway"},
        {"link_floor", "hall", "0", "solid", "the east gallery joining the balcony"},
        {"link_rail", "hall", "0", "fence", "the east gallery's rail"},
        {"door_training_hall", "hall", "0", "air", "the training hall's door stays open under the walkway"},
        {"door_meditation", "hall", "0", "air", "the meditation room's door stays open"},
        {"door_trophy_hall", "hall", "0", "air", "the trophy hall's door stays open"},
        {"door_quarters", "hall", "0", "air", "the master quarters' door stays open"},
        {"gallery_floor", "training_hall", "1", "solid", "the gallery over the training floor"},
        {"gallery_rail", "training_hall", "1", "fence", "the gallery's rail overlooking the training floor"},
        {"training_open", "training_hall", "0", "air", "the training hall open to the roof"},
        {"training_banner", "training_hall", "1", "banner", "a style banner hanging over the training floor"},
        {"tea_shelves", "meditation", "1", "bookshelf", "the library shelves in the tea room loft"},
        {"tea_table", "meditation", "1", "trapdoor", "the tea table in the loft"},
        {"tea_door", "meditation", "0", "air", "the loft's door from the walkway"},
        {"desk_1", "quarters", "1", "trapdoor", "the first elite desk"},
        {"desk_2", "quarters", "1", "trapdoor", "the second elite desk"},
        {"desk_chair", "quarters", "1", "stairs", "an elite desk's chair"},
        {"trophy_banner", "trophy_hall", "1", "banner", "a war banner hanging in the trophy hall"},
        {"trophy_open", "trophy_hall", "0", "air", "no ceiling: the trophy hall is double height"},
        {"trophy_open_high", "trophy_hall", "0", "air", "the trophy hall's upper half"},
        {"garden_lantern", "garden", "1", "lantern", "a stone lantern by the walk"},
        {"garden_walk", "garden", "1", "!grass_block", "the walk round the hall"},
        {"garden_pond", "garden", "1", "water", "the pond (4.8.5: a small one from level 1, the full pond from 2)"},
        {"garden_bench", "garden", "2", "stairs", "a bench by the pond"},
        {"garden_pavilion", "garden", "2", "slab", "the pavilion's roof"},
        {"garden_post", "garden", "3", "stripped_spruce_log", "a sparring post"},
        {"garden_banner", "garden", "3", "banner", "a banner by the main path"},
        {"garden_torii", "garden", "3", "concrete", "the torii over the main path"},
    };

    /** 4.8.5 (Part D): the room design's named spots, foundation coordinates; the export writes them into the index's
     *  "checks485" (see {@link #CHECKS485}), which the V485Design probe reads back from the placed blocks. */
    void mark485(String n, int x, int y, int z) { markF(n, x, y, z); }

    /**
     * 4.8.5: like {@link #CHECKS}: id, part ("arena": the rings, level = how many), from which level, what the block's
     * id contains, what it shows. A level below 0 means "until": present while the part is below -level (the
     * unbuilt-room markers, which go when the room is bought), gone from then on.
     */
    static final String[][] CHECKS485 = {
        {"med_basin", "meditation", "1", "water", "D1 the stone water basin at the meditation room's centre"},
        {"med_cushion_ring", "meditation", "1", "carpet", "D1 a zabuton on a side platform"},
        {"med_lantern", "meditation", "1", "lantern", "D1 a floor lantern at the basin's corner"},
        {"med_scroll", "meditation", "1", "banner", "D1 the altar scroll (2026-12-13, was on the side wall)"},
        {"med_bamboo", "meditation", "2", "bamboo", "D1 bamboo along the back (refined, was masterwork)"},
        {"quarters_rug", "quarters", "1", "carpet", "D2 the rug at the bed's foot (basic, was masterwork)"},
        {"quarters_plant", "quarters", "1", "potted", "D2 a potted plant (basic, was masterwork)"},
        {"quarters_nook", "quarters", "1", "slab", "D2 the low tea desk (2026-12-13: the seating nook became the tea desk)"},
        {"balcony_lantern", "spectator", "1", "lantern", "D3 a lantern on the balcony rail (basic, was refined)"},
        {"balcony_banner", "spectator", "2", "banner", "D3 the banner row on the balcony's back wall (refined, was masterwork)"},
        {"training_targets", "training_hall", "1", "target", "D4 the target wall on the west wall"},
        {"training_mat", "training_hall", "1", "carpet", "D4 the heri on the tatami by the door (2026-12-13: the tatami is the mat)"},
        {"training_mat2", "training_hall", "2", "spruce_planks", "D4 the stepped tansu by the door (refined; 2026-12-13, was the second mat row)"},
        {"trophy_pole", "trophy_hall", "1", "banner", "D5 the scroll over the dais (2026-12-13, was a banner pole on the side wall)"},
        {"trophy_plaque", "trophy_hall", "1", "trapdoor", "D5 a Hall of Fame plaque between the poles (4.8.11: basic)"},
        {"tea_rug", "meditation", "1", "carpet", "D6 the rug in the tea loft"},
        {"desk_plant", "quarters", "1", "potted", "D6 a plant on the elite desks"},
        {"gallery_opening", "training_hall", "0", "air", "D6 the opening in the gallery floor over the training floor (always open)"},
        {"gallery_opening_rail", "training_hall", "1", "fence", "D6 the opening's rail on the walkway's side"},
        {"unbuilt_training_hall", "training_hall", "-1", "chain", "D8 the rope across an unbuilt training hall"},
        {"unbuilt_meditation", "meditation", "-1", "chain", "D8 the rope across an unbuilt meditation room"},
        {"unbuilt_trophy_hall", "trophy_hall", "-1", "chain", "D8 the rope across an unbuilt trophy hall"},
        {"unbuilt_quarters", "quarters", "-1", "chain", "D8 the rope across unbuilt master quarters"},
        {"unbuilt_outline", "meditation", "-1", "smooth_stone", "D8 the floor outline of an unbuilt room"},
        {"ring_corner_post", "arena", "1", "solid", "D9 a corner post outside ring 1's ring-out square"},
        {"garden_pond_small", "garden", "1", "water", "D10 the small pond (basic)"},
        {"garden_pond_full", "garden", "2", "water", "D10 the full pond (refined)"},
        {"garden_bench_path", "garden", "1", "stairs", "D10 a bench by the main path (basic, was refined)"},
        // 4.8.11 (addendum 3): every structure dressed from basic
        {"x11_hall_inlay", "hall", "0", "dark_oak", "4.8.11 the inlay round a ring's ring-out square (flush)"},
        {"x11_hall_planter", "hall", "0", "potted", "4.8.11 a planter along the west wall"},
        {"x11_ring_brazier", "arena", "1", "campfire", "4.8.11 a ring-side brazier on the column line"},
        {"x11_training_rack", "training_hall", "1", "rod", "4.8.11 the weapon rack on the east wall (2026-12-13: a staff on the weapon wall)"},
        {"x11_training_dummy_mat", "training_hall", "1", "carpet", "4.8.11 the runner on the west walkway (2026-12-13, was the mat round a dummy)"},
        {"x11_med_cushions", "meditation", "1", "carpet", "4.8.11 a cushion in the rows facing the altar (2026-12-13, was the ring round the basin)"},
        {"x11_med_incense", "meditation", "1", "candle", "4.8.11 an incense burner in a corner"},
        {"x11_med_back_scroll", "meditation", "1", "banner", "4.8.11 a scroll on the back wall"},
        {"x11_trophy_light", "trophy_hall", "1", "lantern", "4.8.11 the andon at the threshold (2026-12-13; the plinth lights change with the level)"},
        {"x11_trophy_runner", "trophy_hall", "1", "carpet", "4.8.11 the runner along the plinths"},
        {"x11_quarters_tea", "quarters", "1", "pressure_plate", "4.8.11 the tray on the low tea desk"},
        {"x11_quarters_shelf", "quarters", "1", "stripped_spruce", "4.8.11 the stepped tansu on the east wall (2026-12-13, were shelves)"},
        {"x11_quarters_rack", "quarters", "1", "fence", "4.8.11 the kimono rack on the east wall (2026-12-13, was a weapon stand)"},
        {"x11_quarters_scroll", "quarters", "1", "banner", "4.8.11 the scroll in the tokonoma"},
        {"x11_balcony_cushion", "spectator", "1", "carpet", "4.8.11 a viewing cushion in front of a bench"},
        {"x11_balcony_scroll", "spectator", "2", "banner", "4.8.11 a scroll under the back wall's shoji band (refined; 2026-12-13, was basic)"},
        {"x11_balcony_plant", "spectator", "1", "stairs", "4.8.11 the bench row at the back (2026-12-13, was a plant between the benches)"},
        {"x11_garden_stones", "garden", "1", "andesite", "4.8.11 a stepping stone into the pond"},
    };

    /** 2026-12-13: air the garden's tree canopies close in on every side (no way in or out, BuildLint's sealed-room
     *  error on the masterwork garden: 22 cells inside a cherry crown) becomes that canopy's leaves. Only the garden
     *  strips round the foundation are searched, from their own edges and the sky. */
    void canopyPockets() {
        int fx1 = fx + L.footW - 1, fz1 = fz + L.porch[1] + 2;
        java.util.function.BiPredicate<Integer, Integer> garden = (x, z) -> x < fx || x > fx1 || z < fz || z > fz1;
        int W = s.sx, D = s.sz, H = s.sy;
        boolean[] seen = new boolean[W * D * H];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int y = 1; y < H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            if (!garden.test(x, z) || !s.isAirOrVoid(x, y, z)) continue;
            boolean edge = y == H - 1 || x == 0 || z == 0 || x == W - 1 || z == D - 1;
            for (int[] d : dirs) if (!edge && d[1] == 0 && !garden.test(x + d[0], z + d[2])) edge = true;
            if (edge) { seen[(y * D + z) * W + x] = true; q.add(new int[]{x, y, z}); }
        }
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : dirs) {
                int x = c[0] + d[0], y = c[1] + d[1], z = c[2] + d[2];
                if (x < 0 || y < 1 || z < 0 || x >= W || y >= H || z >= D || !garden.test(x, z)) continue;
                int i = (y * D + z) * W + x;
                if (seen[i] || !s.isAirOrVoid(x, y, z)) continue;
                seen[i] = true;
                q.add(new int[]{x, y, z});
            }
        }
        // each closed pocket: filled with the leaves next to it (left as it is when no leaves border it)
        for (int y = 1; y < H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            if (!garden.test(x, z) || seen[(y * D + z) * W + x] || !s.isAirOrVoid(x, y, z)) continue;
            List<int[]> pocket = new ArrayList<>();
            String leaves = null;
            seen[(y * D + z) * W + x] = true;
            q.add(new int[]{x, y, z});
            while (!q.isEmpty()) {
                int[] c = q.poll();
                pocket.add(c);
                for (int[] d : dirs) {
                    int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                    if (nx < 0 || ny < 1 || nz < 0 || nx >= W || ny >= H || nz >= D || !garden.test(nx, nz)) continue;
                    String n = s.get(nx, ny, nz);
                    if (leaves == null && Structure.name(n).endsWith("_leaves")) leaves = n;
                    int i = (ny * D + nz) * W + nx;
                    if (seen[i] || !s.isAirOrVoid(nx, ny, nz)) continue;
                    seen[i] = true;
                    q.add(new int[]{nx, ny, nz});
                }
            }
            if (leaves != null) for (int[] c : pocket) s.set(c[0], c[1], c[2], leaves);
        }
    }

    /** 4.8.4: the garden strips above the ground are air, not structure void, so placing the base clears whatever a
     *  garden level put there (a garden taken down a level or to none; before 4.8.4 its trees stayed). */
    void groundAir() {
        for (int z = 0; z < s.sz; z++)
            for (int x = 0; x < s.sx; x++) {
                if (x >= fx && x <= fx + L.footW - 1 && z >= fz && z <= fz + L.porch[1] + 2) {
                    // 4.8.5 D7: on the foundation too, so a hall rebuilt at another tier (a lower roof, shorter eaves,
                    // another porch) leaves none of the old shell standing: the sky above the roof is air, and outside
                    // the hall's walls (under the eaves, the porch) too, wherever any tier's shell has a block; the
                    // hollow under the hall's roof stays structure void
                    boolean inWalls = x >= fx + L.hall[0] && x <= fx + L.hall[2] && z >= fz + L.hall[1] && z <= fz + L.hall[3];
                    if (inWalls) {
                        for (int y = s.sy - 1; y >= 0 && s.isAirOrVoid(x, y, z); y--) if (shell(x, y, z)) s.set(x, y, z, Structure.AIR);
                    } else for (int y = 0; y < s.sy; y++) if (s.isVoid(x, y, z) && shell(x, y, z)) s.set(x, y, z, Structure.AIR);
                    continue;
                }
                for (int y = 0; y < s.sy; y++) if (s.isVoid(x, y, z)) s.set(x, y, z, Structure.AIR);
            }
    }

    /** The mezzanine's floor block (the balcony's level; the rooms' ceilings); people stand one above. */
    int mezzY() { return floorY + L.balconyUp - 1; }
    /** The rooms' top wall layer (one storey). */
    int roomTop() { return floorY + L.balconyUp - 2; }
    /** Rooms open to the hall's roof (no ceiling over them): 4.8.4. */
    static boolean tall(String room) { return room.equals("trophy_hall") || room.equals("training_hall"); }
    /** War banners: the style's colour; white without a style (LM recolours every banner to a picked one). */
    String warBanner(String facing) {
        return "minecraft:" + (style == null ? "white" : accent.get("colour")) + "_wall_banner[facing=" + facing + "]";
    }

    /**
     * 4.8.4: the mezzanine every hall has, whatever is bought: a walkway along the front of the south wing at the
     * balcony's level (rail on its north edge, posts only at the room partitions so no door is blocked), stairs up from
     * the hall floor at the west wall, and a gallery up the east wall that joins the spectator balcony. Rooms add their
     * upper floor over it (tea room, elite desks, the training gallery).
     */
    void mezzanine() {
        int[] h = L.hall;
        int y = mezzY(), z0 = L.mezzZ[0], z1 = L.mezzZ[1], s0 = L.mezzSide[0], s1 = L.mezzSide[1], r = s0 - 1;
        fill(h[0] + 1, y, z0, h[2] - 1, y, z1, b("Q"));
        fill(r, y, L.balconyZ[1] + 1, s1, y, z0 - 1, b("Q"));
        fill(h[0] + 1, y - 1, z0, r, y - 1, z0, "minecraft:dark_oak_log[axis=x]");               // the edge beams
        fill(r, y - 1, L.balconyZ[1] + 1, r, y - 1, z0 - 1, "minecraft:dark_oak_log[axis=z]");
        // rails: along the walkway's edge (open at the west stairs and where the east gallery joins) and the gallery's
        for (int x = h[0] + 3; x <= r; x++) put(x, y + 1, z0, b("H"));
        for (int z = L.balconyZ[1] + 1; z <= z0; z++) put(r, y + 1, z, b("H"));
        // posts down to the hall floor: at the room partitions only (never in front of a door), and along the gallery
        for (int[] rm : L.rooms.values())
            for (int x : new int[]{rm[0] - 1, rm[1] + 1})
                if (x > h[0] + 2 && x < r) fill(x, floorY, z0, x, y - 2, z0, b("P"));
        for (int z = L.balconyZ[1] + 5; z < z0 - 2; z += 8) fill(r, floorY, z, r, y - 2, z, b("P"));
        // lanterns on the rails
        for (int x = h[0] + 7; x < r - 2; x += 8) put(x, y + 2, z0, b("L"));
        for (int z = L.balconyZ[1] + 6; z < z0 - 2; z += 8) put(r, y + 2, z, b("L"));
        // stairs at the west wall, climbing south from the hall floor onto the walkway
        int steps = y - floorY + 1;
        for (int i = 0; i < steps; i++) {
            int z = z0 - steps + i, yy = floorY + i;
            fill(h[0] + 1, yy, z, h[0] + 2, yy, z, b("S") + "[facing=south,half=bottom,shape=straight,waterlogged=false]");
            if (i > 0) fill(h[0] + 1, floorY, z, h[0] + 2, yy - 1, z, b("J"));
        }
        // the style's banners hang from the walkway's edge over the hall floor
        for (int x = h[0] + 11; x < r - 3; x += 8) put(x, y, z0 - 1, banner("north"));
        markF("walkway_floor", h[0] + 10, y, z0 + 1);
        markF("walkway_air", h[0] + 10, y + 1, z0 + 1);
        markF("walkway_rail", h[0] + 10, y + 1, z0);
        markF("walkway_stairs", h[0] + 1, floorY, z0 - steps);
        markF("walkway_top_step", h[0] + 1, y, z0 - 1);
        markF("link_floor", s1, y, L.balconyZ[1] + 3);
        markF("link_rail", r, y + 1, L.balconyZ[1] + 3);
        for (Map.Entry<String, int[]> e : L.rooms.entrySet())
            markF("door_" + e.getKey(), (e.getValue()[0] + e.getValue()[1]) / 2, floorY + 1, L.wingZ);
    }

    /** The space between the hall's ceiling and its roof is no room: structure void, so placing the dojo leaves it
     *  as it is (air in the dojo world) and nothing counts it as a sealed room. */
    void roofHollow() {
        int[] h = L.hall;
        // 2026-12-13 (pagoda): the stacked roof tiers' wall bands are closed boxes over the hall roof; every air cell
        // above the ceiling that no outside air reaches becomes structure void too (no sealed room, nothing to light)
        int X0 = fx + h[0] - 1, X1 = fx + h[2] + 1, Z0 = fz + h[1] - 1, Z1 = fz + h[3] + 1, Y0 = ceilY + 1, Y1 = s.sy - 1;
        int W = X1 - X0 + 1, D = Z1 - Z0 + 1, H = Y1 - Y0 + 1;
        boolean[] out = new boolean[W * D * H];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int y = Y0; y <= Y1; y++) for (int z = Z0; z <= Z1; z++) for (int x = X0; x <= X1; x++) {
            boolean edge = x == X0 || x == X1 || z == Z0 || z == Z1 || y == Y1;
            if (edge && s.isAirOrVoid(x, y, z)) { out[((y - Y0) * D + (z - Z0)) * W + (x - X0)] = true; q.add(new int[]{x, y, z}); }
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : dirs) {
                int x = c[0] + d[0], y = c[1] + d[1], z = c[2] + d[2];
                if (x < X0 || x > X1 || y < Y0 || y > Y1 || z < Z0 || z > Z1) continue;
                int i = ((y - Y0) * D + (z - Z0)) * W + (x - X0);
                if (out[i] || !s.isAirOrVoid(x, y, z)) continue;
                out[i] = true;
                q.add(new int[]{x, y, z});
            }
        }
        for (int y = Y0; y <= Y1; y++) for (int z = fz + h[1] + 1; z < fz + h[3]; z++) for (int x = fx + h[0] + 1; x < fx + h[2]; x++)
            if (!out[((y - Y0) * D + (z - Z0)) * W + (x - X0)] && s.isAirOrVoid(x, y, z)) s.set(x, y, z, Structure.VOID);
        for (int x = h[0] + 1; x < h[2]; x++)
            for (int z = h[1] + 1; z < h[3]; z++)
                for (int y = ceilY + 1; y < s.sy; y++) {
                    if (!s.isAirOrVoid(fx + x, y, fz + z)) break;
                    s.set(fx + x, y, fz + z, Structure.VOID);
                }
    }

    /** Empty the hall below its ceiling (BuildKit made two storeys; the hall floor runs full height). */
    void interior() {
        int[] h = L.hall;
        fill(h[0] + 1, floorY, h[1] + 1, h[2] - 1, ceilY - 1, h[3] - 1, air());
        fill(h[0] + 1, floorY - 1, h[1] + 1, h[2] - 1, floorY - 1, h[3] - 1, b("F"));
        fill(h[0] + 1, ceilY, h[1] + 1, h[2] - 1, ceilY, h[3] - 1, b("C"));
        // ceiling beams across the hall, a lantern on a chain between each pair
        for (int z = h[1] + 4; z < L.wingZ; z += 8) {
            fill(h[0] + 1, ceilY - 1, z, h[2] - 1, ceilY - 1, z, "minecraft:dark_oak_log[axis=x]");
        }
        // paper-lantern panels set into the ceiling between the beams
        for (int z = h[1] + 8; z < L.wingZ - 1; z += 8)
            for (int x = h[0] + 4; x < h[2] - 2; x += 6) put(x, ceilY, z, "minecraft:ochre_froglight[axis=y]");
    }

    void hallFloor(int rings) {
        int r = L.ringSize / 2, up = floorY;
        for (int k = 0; k < L.rings.size(); k++) {
            int cx = L.rings.get(k)[0], cz = L.rings.get(k)[1];
            if (k >= rings) continue;                   // not bought: the floor stays empty
            ring(cx, cz);
            ringCorners(cx, cz);
            ringSide(cx, cz);
            // a lantern on a chain over each ring
            for (int dx : new int[]{-5, 5}) {
                fill(cx + dx, up + 6, cz, cx + dx, ceilY - 1, cz, "minecraft:chain[axis=y,waterlogged=false]");
                put(cx + dx, up + 5, cz, b("L").replace("hanging=false", "hanging=true"));
            }
        }
        // two rows of columns between the rings, a lantern on each at head height
        int[] cols = {(L.rings.get(0)[0] + L.rings.get(1)[0]) / 2, (L.rings.get(1)[0] + L.rings.get(2)[0]) / 2};
        for (int x : cols)
            for (int z = L.balconyZ[1] + 2; z < L.wingZ; z += 7) {
                fill(x, up, z, x, ceilY - 1, z, b("P"));
                for (String f : new String[]{"east", "west"}) {
                    int ox = f.equals("east") ? 1 : -1;
                    put(x + ox, up + 2, z, "minecraft:" + (b("L").contains("soul") ? "soul_" : "") + "wall_torch[facing=" + f + "]");
                }
            }
        // andon floor lanterns down the aisle between the two rows of rings
        int aisle = (L.rings.get(0)[1] + L.rings.get(3)[1] + 1) / 2;
        for (int x = L.hall[0] + 4; x < L.hall[2] - 2; x += 6) {
            put(x, up, aisle, "minecraft:spruce_fence[east=false,north=false,south=false,waterlogged=false,west=false]");
            put(x, up + 1, aisle, b("L"));
        }
        // style banners high on the side walls of the hall floor (4.8.4: above the east gallery and the west stairs).
        // 4.8.11 (addendum 3): war banners, so they fly from basic (LM recolours them to a picked banner)
        for (int z = L.balconyZ[1] + 4; z < L.wingZ - 2; z += 8) {
            put(L.hall[0] + 1, mezzY() + 4, z, warBanner("east"));
            put(L.hall[2] - 1, mezzY() + 4, z, warBanner("west"));
        }
        hallDressing();
    }

    /**
     * 4.8.11 (addendum 3): the hall floor dressed from basic, never in a fight's way: a flush inlay round every ring's
     * ring-out square (bought or not), lanterns hung high on the column lines between the rings, and planters along the
     * west wall between the two stairs.
     */
    void hallDressing() {
        int[] h = L.hall;
        int y = floorY;
        String inlay = tier >= 3 ? "minecraft:dark_oak_log[axis=x]" : "minecraft:dark_oak_planks";
        String floor = b("F");
        int r = RING_OUT_HALF;
        for (int[] c : L.rings)
            for (int i = -r; i <= r; i++)
                for (int[] q : new int[][]{{c[0] + i, c[1] - r}, {c[0] + i, c[1] + r}, {c[0] - r, c[1] + i}, {c[0] + r, c[1] + i}})
                    if (q[0] > h[0] && q[0] < h[2] && q[1] > h[1] && q[1] < L.mezzZ[0]
                            && s.get(fx + q[0], y - 1, fz + q[1]).equals(floor)) put(q[0], y - 1, q[1], inlay);
        mark485("x11_hall_inlay", L.rings.get(0)[0] - r, y - 1, L.rings.get(0)[1]);
        int[] cols = {(L.rings.get(0)[0] + L.rings.get(1)[0]) / 2, (L.rings.get(1)[0] + L.rings.get(2)[0]) / 2};
        for (int x : cols)
            for (int z = L.balconyZ[1] + 5; z < L.mezzZ[0] - 1; z += 7) hangLantern(x, y + 6, z);
        int steps = mezzY() - floorY + 1;
        int first = L.balconyZ[1] + steps + 3;
        for (int z = first; z < L.mezzZ[0] - steps - 2; z += 4)
            put(h[0] + 1, y, z, ((z - first) / 4) % 2 == 0 ? "minecraft:potted_bamboo" : "minecraft:potted_azalea_bush");
        mark485("x11_hall_planter", h[0] + 1, y, first);
    }

    /**
     * 4.8.11 (addendum 3): a bought ring's side dressing outside every ring-out half: braziers on the column lines between
     * the rings (a lit campfire on a blackstone post), and low seats facing the ring along a side wall.
     */
    void ringSide(int cx, int cz) {
        int[] cols = {(L.rings.get(0)[0] + L.rings.get(1)[0]) / 2, (L.rings.get(1)[0] + L.rings.get(2)[0]) / 2};
        int y = floorY;
        for (int x : new int[]{cx - (RING_OUT_HALF + 1), cx + (RING_OUT_HALF + 1)}) {
            boolean colLine = x == cols[0] || x == cols[1];
            if (colLine) {
                for (int dz : new int[]{-4, 3}) {
                    int z = cz + dz;
                    boolean column = z >= L.balconyZ[1] + 2 && (z - L.balconyZ[1] - 2) % 7 == 0;
                    if (column || inRingOut(x, z)) continue;
                    put(x, y, z, "minecraft:polished_blackstone_wall");
                    put(x, y + 1, z, "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
                    if (cx == L.rings.get(0)[0] && cz == L.rings.get(0)[1]) mark485("x11_ring_brazier", x, y + 1, z);
                }
            } else if (x > L.hall[0] + 1 && x < L.hall[2] - 1) {
                String face = x < cx ? "west" : "east";          // the seat's back to the wall, its sitter facing the ring
                for (int z = cz - 2; z <= cz + 2; z++)
                    if (!inRingOut(x, z)) put(x, y, z, b("S") + "[facing=" + face + ",half=bottom,shape=straight,waterlogged=false]");
            }
        }
    }

    /** LM's ring-out half (DojoWorld.RING_OUT_HALF): a fighter past it from the ring's centre is out. */
    static final int RING_OUT_HALF = 12;

    /** True when foundation cell (x, z) is inside any ring's ring-out square (bought or not). */
    boolean inRingOut(int x, int z) {
        for (int[] c : L.rings) if (Math.abs(x - c[0]) <= RING_OUT_HALF && Math.abs(z - c[1]) <= RING_OUT_HALF) return true;
        return false;
    }

    /**
     * 4.8.5 D9: the style's corner dressing, one block outside the ring-out square (13 from the centre, in the columns
     * between the rings and along the side walls, which no ring's square reaches) on the ring's corner lines: a post in
     * the ring's border block with a cap of its inlay and the style's lantern on top, the style's banners on its north
     * and south faces. Where a hall column already stands there, the banners hang on the column. Never on a fight
     * surface or inside any ring's ring-out half; never on the balcony or walkway stairs.
     */
    void ringCorners(int cx, int cz) {
        int[] h = L.hall;
        int y = floorY, steps = mezzY() - floorY + 1;
        int[] cols = {(L.rings.get(0)[0] + L.rings.get(1)[0]) / 2, (L.rings.get(1)[0] + L.rings.get(2)[0]) / 2};
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) {
                int x = cx + sx * (RING_OUT_HALF + 1), z = cz + sz * (L.ringSize / 2);
                if (x <= h[0] || x >= h[2] || z <= h[1] + 1 || z >= L.mezzZ[0]) continue;
                if (inRingOut(x, z) || inRingOut(x, z - 1) || inRingOut(x, z + 1)) continue;
                boolean nearStairs = x <= h[0] + 3 && (z <= L.balconyZ[1] + steps + 1 || z >= L.mezzZ[0] - steps - 1);
                if (nearStairs) continue;
                boolean column = (x == cols[0] || x == cols[1]) && z >= L.balconyZ[1] + 2 && (z - L.balconyZ[1] - 2) % 7 == 0;
                if (!column) {
                    put(x, y, z, b("B"));
                    put(x, y + 1, z, b("P"));
                    put(x, y + 2, z, b("P"));
                    put(x, y + 3, z, b("I"));
                    put(x, y + 4, z, b("L"));
                }
                put(x, y + 2, z - 1, banner("north"));
                put(x, y + 2, z + 1, banner("south"));
                if (cx == L.rings.get(0)[0] && cz == L.rings.get(0)[1] && !column) mark485("ring_corner_post", x, y + 1, z);
            }
    }

    void ring(int cx, int cz) {
        int r = L.ringSize / 2, y = floorY - 1;
        fill(cx - r, y, cz - r, cx + r, y, cz + r, tier < 3 ? b("F") : b("Y"));
        for (int i = -r; i <= r; i++) {
            put(cx + i, y, cz - r, b("B")); put(cx + i, y, cz + r, b("B"));
            put(cx - r, y, cz + i, b("B")); put(cx + r, y, cz + i, b("B"));
        }
        put(cx, y, cz, b("I"));
        if (tier >= 2) {
            for (int x = cx - r; x <= cx + r; x++)
                for (int z = cz - r; z <= cz + r; z++)
                    if (Math.abs(Math.hypot(x - cx, z - cz) - 4.5) < 0.5) put(x, y, z, b("I"));
            for (int dz = -1; dz <= 1; dz++) { put(cx - 4, y, cz + dz, b("A")); put(cx + 4, y, cz + dz, b("A")); }
        }
        if (tier >= 3)
            for (int k = 2; k < r; k++)
                for (int[] sg : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) put(cx + sg[0] * k, y, cz + sg[1] * k, b("I"));
        // lights set flush into the floor: the centre and four points round it
        put(cx, y, cz, b("K"));
        for (int[] sg : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) put(cx + sg[0] * 4, y, cz + sg[1] * 4, b("K"));
        // corner posts with a light
        for (int[] c : new int[][]{{-r, -r}, {-r, r}, {r, -r}, {r, r}}) {
            put(cx + c[0], floorY, cz + c[1], b("P"));
            put(cx + c[0], floorY + 1, cz + c[1], b("L"));
        }
    }

    /** The south wing. A room the dojo has bought is walled off with shoji (a sliding-door gap from the hall floor) and
     *  dressed; a room it hasn't is open, empty floor. 4.8.4: the meditation room and the master quarters keep a
     *  ceiling and have a loft over it (the tea room and library, the elite desks); the training hall and the trophy
     *  hall are open to the roof, their side partitions full height (the training hall has a gallery along its front
     *  at the walkway's level, the trophy hall is double height). */
    void wing() {
        int[] h = L.hall;
        int top = roomTop(), my = mezzY();
        for (Map.Entry<String, int[]> e : L.rooms.entrySet()) {
            String name = e.getKey();
            int level = st.level(name), a = e.getValue()[0], b2 = e.getValue()[1];
            mark485("unbuilt_" + name, (a + b2) / 2 + 2, floorY + 1, L.wingZ + 1);
            if (name.equals("meditation")) mark485("unbuilt_outline", a, floorY - 1, h[3] - 1);
            if (level <= 0) { unbuilt(a, b2); continue; }
            int door = (a + b2) / 2;
            boolean tall = tall(name), gallery = name.equals("training_hall");
            // the front partition: one storey with the door gap; the trophy hall's runs to the roof
            int front = name.equals("trophy_hall") ? ceilY - 1 : top;
            for (int x = a - 1; x <= b2 + 1; x++)
                for (int y = floorY; y <= front; y++)
                    if (!(Math.abs(x - door) <= 1 && y < floorY + 3)) put(x, y, L.wingZ, shoji(x, y));
            // the side partitions: full height beside a room open to the roof, else one storey (the loft adds its own)
            for (int xx : new int[]{a - 1, b2 + 1})
                if (xx > h[0] && xx < h[2])
                    for (int z = L.wingZ + 1; z < h[3]; z++)
                        for (int y = floorY; y <= (tall ? ceilY - 1 : top); y++) put(xx, y, z, shoji(z, y));
            if (!tall) fill(a - 1, my, L.wingZ, b2 + 1, my, h[3] - 1, b("C"));
            if (gallery) {
                // the gallery: the walkway carries on over the front of the training floor, a rail on its edge
                fill(a, my, L.wingZ, b2, my, L.wingZ + 2, b("Q"));
                fill(a, my - 1, L.wingZ + 2, b2, my - 1, L.wingZ + 2, "minecraft:dark_oak_log[axis=x]");
                for (int x = a; x <= b2; x++) put(x, my + 1, L.wingZ + 2, b("H"));
                markF("gallery_floor", a + 3, my, L.wingZ + 1);
                markF("gallery_rail", a + 3, my + 1, L.wingZ + 2);
                // 4.8.5 D6: an opening in the middle of the gallery floor, railed on its walkway side and its ends, so the
                // walkway itself overlooks the training floor (before, the gallery's floor hid it from the walkway)
                int ox0 = (a + b2) / 2 - 4, ox1 = (a + b2) / 2 + 4;
                fill(ox0, my, L.wingZ + 1, ox1, my, L.wingZ + 2, air());
                fill(ox0, my - 1, L.wingZ + 2, ox1, my - 1, L.wingZ + 2, air());
                fill(ox0, my + 1, L.wingZ + 2, ox1, my + 1, L.wingZ + 2, air());
                for (int x = ox0; x <= ox1; x++) put(x, my + 1, L.wingZ, b("H"));
                for (int z = L.wingZ; z <= L.wingZ + 2; z++) { put(ox0 - 1, my + 1, z, b("H")); put(ox1 + 1, my + 1, z, b("H")); }
                put(ox0 - 1, my + 2, L.wingZ, b("L"));
                put(ox1 + 1, my + 2, L.wingZ, b("L"));
                mark485("gallery_opening", (a + b2) / 2, my, L.wingZ + 1);
                mark485("gallery_opening_rail", (a + b2) / 2, my + 1, L.wingZ);
            }
            room(name, a, b2, level);
            if (!tall) loft(name, a, b2, level);
        }
    }

    /**
     * 4.8.5 D8: a room not bought yet reads "not yet built": a smooth stone outline set flush in the floor round its
     * space and a rope (a chain between two posts) across its front, inside the room's box, so the door gap under the
     * walkway stays open. The room's piece replaces both when it is bought; its box goes back to this on a downgrade.
     */
    void unbuilt(int a, int b2) {
        int z0 = L.wingZ + 1, z1 = L.hall[3] - 1, y = floorY;
        for (int x = a; x <= b2; x++)
            for (int z = z0; z <= z1; z++)
                if (x == a || x == b2 || z == z0 || z == z1) put(x, y - 1, z, "minecraft:smooth_stone");
        for (int x : new int[]{a + 1, b2 - 1}) {
            put(x, y, z0, b("H"));
            put(x, y + 1, z0, b("H"));
            put(x, y + 2, z0, b("L"));
        }
        fill(a + 2, y + 1, z0, b2 - 2, y + 1, z0, "minecraft:chain[axis=x,waterlogged=false]");
        // 2026-12-13: two lights flush in the floor behind the rope (the unbuilt room's front half was unlit, light 0);
        // the room's own floor replaces them when it is bought
        put(a + 4, y - 1, z0 + 4, "minecraft:ochre_froglight[axis=y]");
        put(b2 - 4, y - 1, z0 + 4, "minecraft:ochre_froglight[axis=y]");
    }

    String shoji(int along, int y) {
        int k = y - floorY;
        if (along % 4 == 0) return b("P");
        return k == 0 || k % 4 == 3 ? b("J") : b("W");
    }

    /** A lantern hanging on a chain from the hall's ceiling down to {@code y}. */
    void hangLantern(int x, int y, int z) {
        fill(x, y + 1, z, x, ceilY - 1, z, "minecraft:chain[axis=y,waterlogged=false]");
        put(x, y, z, b("L").replace("hanging=false", "hanging=true"));
    }

    /** A beam across a room open to the roof, banners hanging from both faces every 3 blocks (the style's, or war
     *  banners that fly even without a style). */
    void bannerBeam(int a, int b2, int z, boolean styleOnly) {
        int y = ceilY - 2;
        fill(a, y, z, b2, y, z, "minecraft:dark_oak_log[axis=x]");
        for (int x = a + 1; x <= b2 - 1; x += 3) {
            put(x, y, z - 1, styleOnly ? banner("north") : warBanner("north"));
            put(x, y, z + 1, styleOnly ? banner("south") : warBanner("south"));
        }
    }

    /** 4.8.4: the trophy hall's six plinth spots (foundation x, y, z), against the back wall, plaques on their north
     *  (room-facing) side. LM places the plinths, the trophies and the plaques by code; every structure keeps these
     *  cells, the two above each and the plaque cell air. */
    List<int[]> plinths() {
        int[] rm = L.rooms.get("trophy_hall");
        int cx = (rm[0] + rm[1]) / 2, z = L.hall[3] - 1;
        List<int[]> out = new ArrayList<>();
        for (int k = -5; k <= 5; k += 2) out.add(new int[]{cx + k, floorY, z});
        return out;
    }

    void room(String name, int a, int b2, int level) {
        int z0 = L.wingZ + 1, z1 = L.hall[3] - 1, y = floorY;
        if (level <= 0) return;
        if (!tall(name)) {
            // a hanging lantern every 6 blocks under the room ceiling
            for (int x = a + 3; x <= b2 - 2; x += 6)
                for (int z = z0 + 3; z <= z1 - 2; z += 6) put(x, roomTop(), z, b("L").replace("hanging=false", "hanging=true"));
        }
        switch (name) {
            case "training_hall" -> {
                fill(a, y - 1, z0, b2, y - 1, z1, b("Y"));
                int rows = level >= 2 ? 3 : 2;
                for (int row = 0; row < rows; row++)
                    for (int x = a + 2; x <= b2 - 2; x += 4) dummy(x, y, z0 + 4 + row * 4, level);
                if (level >= 2) for (int x = a + 1; x <= b2 - 1; x += 3) put(x, y, z1, b("E"));
                // 4.8.5 D4: a mat row by the door from basic (it was masterwork's), a second one in front of the drill
                // pieces from refined, and a target wall on the west wall from basic; the dummy rows are as they were
                fill(a + 1, y, z0 + 1, b2 - 1, y, z0 + 1, b("M"));
                if (level >= 2) fill(a + 1, y, z1 - 1, b2 - 1, y, z1 - 1, b("M"));
                targetWall(a, y, z0 + 5);
                mark485("training_targets", a, y + 2, z0 + 7);
                mark485("training_mat", a + 3, y, z0 + 1);
                mark485("training_mat2", a + 3, y, z1 - 1);
                // 4.8.11 (addendum 3): a style mat round every dummy, and a weapon rack on the east wall
                for (int row = 0; row < rows; row++)
                    for (int x = a + 2; x <= b2 - 2; x += 4)
                        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) put(x + d[0], y, z0 + 4 + row * 4 + d[1], b("M"));
                mark485("x11_training_dummy_mat", a + 3, y, z0 + 4);
                weaponRack(b2, y, z0 + 5, "west");
                mark485("x11_training_rack", b2, y + 1, z0 + 5);
                if (level >= 3) for (int x = a + 2; x <= b2 - 2; x += 4) put(x, y + 3, z1, banner("north"));
                // open to the roof: lanterns on chains, the style's banners hanging from beams (two beams from refined)
                for (int x = a + 4; x <= b2 - 3; x += 8) hangLantern(x, y + 5, (z0 + z1) / 2 + 2);
                bannerBeam(a, b2, z1 - 4, true);
                if (level >= 2) bannerBeam(a, b2, z0 + 7, true);
                markF("training_banner", a + 1, ceilY - 2, z1 - 5);
                markF("training_open", a + 3, mezzY() + 2, z1 - 2);
            }
            case "meditation" -> {
                // 4.8.5 D1: the room is built round a stone water basin set flush in the floor (lily pads, a stone rim,
                // a floor lantern at each corner), a ring of cushions facing it and the cushion grid round that; wall
                // scrolls on the side walls. Refined: the raked gravel garden with stones along the back, lanterns,
                // and the bamboo (it was masterwork's); masterwork: the water basin (cauldron) and the style's banner
                fill(a, y - 1, z0, b2, y - 1, z1, b("Y"));
                int back = level >= 2 ? z1 - 4 : z1 - 1;
                int cx = (a + b2) / 2, bz = (z0 + z1 - 4) / 2;
                basin(cx, y, bz);
                for (int[] d : new int[][]{{0, -3}, {0, 3}, {-3, 0}, {3, 0}}) put(cx + d[0], y, bz + d[1], b("M"));
                for (int x = a + 2; x <= b2 - 2; x += 3)
                    for (int z = z0 + 3; z <= back - 2; z += 4)
                        if (Math.abs(x - cx) > 3 || Math.abs(z - bz) > 3) put(x, y, z, b("M"));
                for (int z : new int[]{z0 + 4, z1 - 5}) {
                    put(a, y + 3, z, warBanner("east"));
                    put(b2, y + 3, z, warBanner("west"));
                }
                // 4.8.11 (addendum 3): a full ring of cushions, a floor border under the basin, incense in the corners,
                // scrolls on the back and front walls too
                for (int[] d : new int[][]{{-1, -3}, {1, -3}, {-1, 3}, {1, 3}, {-3, -1}, {-3, 1}, {3, -1}, {3, 1}})
                    put(cx + d[0], y, bz + d[1], b("M"));
                for (int x = cx - 4; x <= cx + 4; x++)
                    for (int z = bz - 4; z <= bz + 4; z++)
                        if (Math.abs(x - cx) == 4 || Math.abs(z - bz) == 4) put(x, y - 1, z, b("J"));
                for (int[] c : new int[][]{{a + 1, z0 + 1}, {b2 - 1, z0 + 1}}) {
                    put(c[0], y, c[1], "minecraft:chiseled_stone_bricks");
                    put(c[0], y + 1, c[1], "minecraft:candle[candles=3,lit=true,waterlogged=false]");
                }
                for (int x : new int[]{a + 3, b2 - 3}) {
                    put(x, y + 3, z1, warBanner("north"));
                    put(x, y + 3, z0, warBanner("south"));
                }
                mark485("x11_med_cushions", cx - 1, y, bz - 3);
                mark485("x11_med_incense", a + 1, y + 1, z0 + 1);
                mark485("x11_med_back_scroll", a + 3, y + 3, z1);
                mark485("med_basin", cx, y - 1, bz);
                mark485("med_cushion_ring", cx, y, bz - 3);
                mark485("med_lantern", cx - 3, y, bz - 3);
                mark485("med_scroll", a, y + 3, z0 + 4);
                mark485("med_bamboo", a, y, z1);
                if (level >= 2) {
                    fill(a, y - 1, z1 - 3, b2, y - 1, z1, "minecraft:gravel");
                    put(a + 2, y, z1 - 2, "minecraft:mossy_cobblestone");
                    put(cx + 1, y, z1 - 1, "minecraft:cobblestone");
                    put(b2 - 2, y, z1 - 2, "minecraft:mossy_cobblestone");
                    for (int x = a + 1; x <= b2 - 1; x += 4) put(x, y, z1 - 4, b("L"));
                    for (int x = a; x <= b2; x += 3) { put(x, y, z1, "minecraft:bamboo[age=0,leaves=large,stage=0]"); put(x, y + 1, z1, "minecraft:bamboo[age=0,leaves=large,stage=0]"); }
                } else put(cx, y, z1 - 1, "minecraft:potted_azalea_bush");
                if (level >= 3) {
                    put(cx - 2, y, z1 - 2, "minecraft:water_cauldron[level=3]");
                    put(cx, y + 3, z1, banner("north"));
                }
            }
            case "trophy_hall" -> {
                // double height, open to the roof: the plinth row along the back wall is LM's (kept clear here); a
                // runner from the door to it, lanterns on long chains, war banners hanging from the beams (one beam at
                // basic, three from refined; masterwork adds a gold frieze over the plinths and banners on the walls)
                fill(a, y - 1, z0, b2, y - 1, z1, b("F"));
                int cx = (a + b2) / 2;
                // 4.8.11 (addendum 3): the runner reaches the plinths and runs along them
                fill(cx - 1, y, z0, cx + 1, y, z1 - 2, b("M"));
                fill(a + 1, y, z1 - 2, b2 - 1, y, z1 - 2, b("M"));
                mark485("x11_trophy_runner", a + 2, y, z1 - 2);
                for (int x = a + 1; x <= b2 - 1; x++) put(x, y - 1, z1, b("I"));          // the plinths stand on an inlay
                int mid = (z0 + z1) / 2;
                bannerBeam(a, b2, mid, false);
                markF("trophy_banner", a + 1, ceilY - 2, mid - 1);
                markF("trophy_open", cx + 4, mezzY(), mid + 2);
                markF("trophy_open_high", cx + 4, mezzY() + 4, mid + 2);
                if (level >= 2) { bannerBeam(a, b2, z0 + 3, false); bannerBeam(a, b2, z1 - 4, false); }
                for (int x : new int[]{a + 2, b2 - 2})
                    for (int z = z0 + 5; z <= z1 - 4; z += 6) hangLantern(x, y + 6, z);
                // 4.8.5 D5: banner poles down both side walls from basic (the war banners' colour, facing the room),
                // and from refined the Hall of Fame plaques on the walls between them
                for (int z = z0 + 3; z <= z1 - 4; z += 5) {
                    fill(a + 1, y, z, a + 1, y + 2, z, "minecraft:dark_oak_fence");
                    fill(b2 - 1, y, z, b2 - 1, y + 2, z, "minecraft:dark_oak_fence");
                    put(a + 1, y + 3, z, standingWarBanner(12));
                    put(b2 - 1, y + 3, z, standingWarBanner(4));
                    if (z + 3 < z1 - 3)                          // 4.8.11 (addendum 3): plaques from basic
                        for (int dz = 2; dz <= 3; dz++) {
                            put(a, y + 2, z + dz, "minecraft:dark_oak_trapdoor[facing=east,half=top,open=true,powered=false,waterlogged=false]");
                            put(b2, y + 2, z + dz, "minecraft:dark_oak_trapdoor[facing=west,half=top,open=true,powered=false,waterlogged=false]");
                        }
                }
                mark485("trophy_pole", a + 1, y + 3, z0 + 3);
                mark485("trophy_plaque", a, y + 2, z0 + 5);
                if (level >= 3) {
                    fill(a, y + 6, z1, b2, y + 6, z1, "minecraft:gold_block");
                    fill(a, y + 5, z1, b2, y + 5, z1, "minecraft:" + (style == null ? "white" : accent.get("colour")) + "_wool");
                    for (int z = z0 + 3; z <= z1 - 4; z += 4) {
                        put(a, y + 4, z, warBanner("east"));
                        put(b2, y + 4, z, warBanner("west"));
                    }
                }
                // 4.8.11 (addendum 3): a light over each plinth (hung from the frieze at masterwork, from the roof below it)
                for (int[] p : plinths()) {
                    if (level >= 3) put(p[0], y + 4, p[2], b("L").replace("hanging=false", "hanging=true"));
                    else hangLantern(p[0], y + 4, p[2]);
                }
                mark485("x11_trophy_light", plinths().get(0)[0], y + 4, plinths().get(0)[2]);
                for (int[] p : plinths()) {                                               // LM's spots stay air
                    fill(p[0], p[1], p[2], p[0], p[1] + 2, p[2], air());
                    put(p[0], p[1], p[2] - 1, air());
                }
            }
            case "quarters" -> {
                fill(a, y - 1, z0, b2, y - 1, z1, b("Y"));
                int cx = (a + b2) / 2;
                put(cx, y, z1 - 1, "minecraft:" + accent.get("colour") + "_bed[facing=south,occupied=false,part=head]");
                put(cx, y, z1 - 2, "minecraft:" + accent.get("colour") + "_bed[facing=south,occupied=false,part=foot]");
                fill(a + 1, y, z1, a + 4, y + (level >= 2 ? 2 : 1), z1, "minecraft:bookshelf");
                put(b2 - 2, y, z1 - 1, "minecraft:dark_oak_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]");
                put(b2 - 2, y, z1 - 2, "minecraft:dark_oak_slab[type=top,waterlogged=false]");
                put(b2 - 2, y + 1, z1 - 2, b("L"));
                // 4.8.5 D2: the rug at the bed's foot and one potted plant from basic (they were masterwork's);
                // refined adds a seating nook by the west wall (a low table, two chairs each side, a lantern)
                fill(cx - 3, y, z1 - 5, cx + 3, y, z1 - 3, b("M"));
                put(a + 1, y, z0 + 1, "minecraft:potted_azalea_bush");
                mark485("quarters_rug", cx, y, z1 - 4);
                mark485("quarters_plant", a + 1, y, z0 + 1);
                mark485("quarters_nook", a + 1, y, z0 + 6);
                // 4.8.11 (addendum 3): the seating nook from basic (it was refined's), a second rug with a low tea table
                // and cups, shelves on the west wall, a weapon stand on the east wall, scrolls, plants at every tier
                quartersDressing(a, b2, z0, z1, y, cx);
                {
                    String table = "minecraft:dark_oak_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]";
                    put(a + 2, y, z0 + 6, table);
                    put(a + 2, y, z0 + 7, table);
                    put(a + 2, y + 1, z0 + 6, b("L"));
                    put(a + 2, y + 1, z0 + 7, "minecraft:candle[candles=2,lit=true,waterlogged=false]");
                    for (int z : new int[]{z0 + 6, z0 + 7}) {
                        put(a + 1, y, z, "minecraft:dark_oak_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]");
                        put(a + 3, y, z, "minecraft:dark_oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]");
                    }
                    fill(a + 1, y, z0 + 4, a + 3, y, z0 + 4, b("M"));
                }
                if (level >= 3) put(cx, y + 3, z1, banner("north"));
            }
            default -> { }
        }
    }

    /** 4.8.11 (addendum 3): a weapon rack against a wall at column x, five long from z: a plank base, spears (lightning
     *  rods) and iron bars, a trapdoor rail on top. {@code face}: the side the rack faces. */
    void weaponRack(int x, int y, int z, String face) {
        for (int k = 0; k < 5; k++) {
            put(x, y, z + k, b("J"));
            put(x, y + 1, z + k, k % 2 == 0 ? "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"
                    : "minecraft:iron_bars[east=false,north=true,south=true,waterlogged=false,west=false]");
            put(x, y + 2, z + k, "minecraft:dark_oak_trapdoor[facing=" + face + ",half=bottom,open=false,powered=false,waterlogged=false]");
        }
    }

    /** 4.8.11 (addendum 3): the master quarters' added dressing (every tier). */
    void quartersDressing(int a, int b2, int z0, int z1, int y, int cx) {
        // the second rug and a low tea table with cups
        int tx = b2 - 4, tz = z0 + 5;
        for (int x = tx - 2; x <= tx + 2; x++)
            for (int z = tz - 2; z <= tz + 2; z++)
                put(x, y, z, Math.abs(x - tx) == 2 || Math.abs(z - tz) == 2 ? "minecraft:brown_carpet" : "minecraft:" + rugColour() + "_carpet");
        teaTable(tx, y, tz, "minecraft:dark_oak_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]");
        put(tx - 1, y, tz - 1, "minecraft:flower_pot");
        put(tx + 1, y, tz + 1, "minecraft:flower_pot");
        mark485("x11_quarters_tea", tx, y, tz);
        // shelves on the west wall, a weapon stand on the east wall
        fill(a, y, z0 + 9, a, y + 1, z0 + 13, "minecraft:bookshelf");
        mark485("x11_quarters_shelf", a, y, z0 + 9);
        weaponRack(b2, y, z0 + 9, "west");
        mark485("x11_quarters_rack", b2, y + 1, z0 + 9);
        // scrolls and banners on the walls
        put(a, y + 3, z0 + 11, warBanner("east"));
        put(b2, y + 3, z0 + 6, warBanner("west"));
        put(a + 3, y + 3, z0, warBanner("south"));
        put(b2 - 3, y + 3, z0, warBanner("south"));
        mark485("x11_quarters_scroll", a, y + 3, z0 + 11);
        // plants at every tier
        put(b2 - 1, y, z0 + 1, "minecraft:potted_azalea_bush");
        put(cx + 4, y, z1 - 1, "minecraft:potted_fern");
    }

    /** 4.8.5 D4: a target wall on the training hall's west wall: targets in a dark frame on a plank sill. */
    void targetWall(int x, int y, int z) {
        fill(x, y, z - 1, x, y + 4, z - 1, b("P"));
        fill(x, y, z + 5, x, y + 4, z + 5, b("P"));
        fill(x, y, z, x, y, z + 4, b("J"));
        fill(x, y + 1, z, x, y + 3, z + 4, "minecraft:target[power=0]");
        fill(x, y + 4, z, x, y + 4, z + 4, b("J"));
        put(x + 1, y, z + 2, "minecraft:hay_block[axis=y]");
    }

    /** 4.8.5 D1: the meditation room's stone basin, sunk flush into the floor: water in a mossy stone rim, slabs
     *  round its edge, lily pads, a floor lantern at each corner. */
    void basin(int cx, int y, int cz) {
        fill(cx - 2, y - 1, cz - 2, cx + 2, y - 1, cz + 2, "minecraft:mossy_stone_bricks");
        fill(cx - 1, y - 1, cz - 1, cx + 1, y - 1, cz + 1, "minecraft:water[level=0]");
        for (int x = cx - 2; x <= cx + 2; x++)
            for (int z = cz - 2; z <= cz + 2; z++)
                if (Math.abs(x - cx) == 2 || Math.abs(z - cz) == 2) put(x, y, z, "minecraft:stone_brick_slab[type=bottom,waterlogged=false]");
        put(cx - 1, y, cz, "minecraft:lily_pad");
        put(cx + 1, y, cz + 1, "minecraft:lily_pad");
        for (int[] d : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) put(cx + d[0], y, cz + d[1], b("L"));
    }

    /** A standing banner in the war banners' colour (white without a style; LM recolours it to a picked one). */
    String standingWarBanner(int rotation) {
        return "minecraft:" + (style == null ? "white" : accent.get("colour")) + "_banner[rotation=" + rotation + "]";
    }

    /**
     * 4.8.4: the loft over a one-storey room, on its ceiling: shoji walls with a door from the walkway, lit by lanterns
     * hanging from the hall's roof. Over the meditation room the tea room and library (shelves along the back, a low tea
     * table on cushions; refined adds a second table, lecterns and taller shelves; masterwork the style's banner and a
     * kettle); over the master quarters the elite desks (two desks with chairs, the dojo's two elites; refined adds
     * lanterns, lecterns and shelves; masterwork rugs and banners). Cosmetic: the meditation room's effect stays below.
     */
    void loft(String name, int a, int b2, int level) {
        int my = mezzY(), y = my + 1, z0 = L.wingZ + 1, z1 = L.hall[3] - 1, door = (a + b2) / 2, wallTop = y + 3;
        int[] h = L.hall;
        for (int x = a - 1; x <= b2 + 1; x++)
            for (int yy = y; yy <= wallTop; yy++)
                if (!(Math.abs(x - door) <= 1 && yy < y + 2)) put(x, yy, L.wingZ, loftShoji(x, yy, y));
        for (int xx : new int[]{a - 1, b2 + 1})
            if (xx > h[0] && xx < h[2])
                for (int z = L.wingZ + 1; z < h[3]; z++) for (int yy = y; yy <= wallTop; yy++) put(xx, yy, z, loftShoji(z, yy, y));
        fill(a, my, z0, b2, my, z1, b("Y"));                                                   // tatami / boards
        for (int x = a + 3; x <= b2 - 2; x += 8) hangLantern(x, y + 3, (z0 + z1) / 2 - 3);
        int cx = (a + b2) / 2;
        String table = "minecraft:dark_oak_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]";
        switch (name) {
            case "meditation" -> {
                fill(a, y, z1, b2, y + (level >= 2 ? 2 : 1), z1, "minecraft:bookshelf");
                int tz = (z0 + z1) / 2 + 1;
                // 4.8.5 D6: a rug under the tea table from basic (the loft read bare at basic)
                for (int x = cx - 3; x <= cx + 3; x++)
                    for (int z = tz - 2; z <= tz + 2; z++)
                        put(x, y, z, Math.abs(x - cx) == 3 || Math.abs(z - tz) == 2 ? "minecraft:brown_carpet" : "minecraft:" + rugColour() + "_carpet");
                teaTable(cx, y, tz, table);
                mark485("tea_rug", cx - 3, y, tz);
                markF("tea_shelves", a, y, z1);
                markF("tea_table", cx, y, tz);
                markF("tea_door", door, y, L.wingZ);
                if (level >= 2) {
                    teaTable(cx, y, z0 + 4, table);
                    put(a + 1, y, z1 - 2, "minecraft:lectern[facing=north,has_book=false,powered=false]");
                    put(b2 - 1, y, z1 - 2, "minecraft:lectern[facing=north,has_book=false,powered=false]");
                    put(a, y, z0 + 1, "minecraft:potted_bamboo");
                    put(b2, y, z0 + 1, "minecraft:potted_bamboo");
                }
                if (level >= 3) {
                    put(cx, y + 3, z1, banner("north"));
                    for (int x = a; x <= b2; x += 4) if (Math.abs(x - cx) > 1) put(x, y + 3, z1, "minecraft:bookshelf");
                    put(cx + 2, y, tz, "minecraft:brewing_stand[has_bottle_0=false,has_bottle_1=false,has_bottle_2=false]");
                }
            }
            case "quarters" -> {
                fill(a, y, z1, b2, y + (level >= 2 ? 1 : 0), z1, "minecraft:bookshelf");
                for (int dx : new int[]{-5, 4}) desk(cx + dx, y, z0 + 6, level, table);
                // 4.8.5 D6: a potted plant beside each desk from basic
                for (int dx : new int[]{-5, 4}) put(cx + dx - 1, y, z0 + 6, "minecraft:potted_fern");
                mark485("desk_plant", cx - 6, y, z0 + 6);
                markF("desk_1", cx - 5, y, z0 + 6);
                markF("desk_2", cx + 4, y, z0 + 6);
                markF("desk_chair", cx - 5, y, z0 + 7);
                if (level >= 2) {
                    put(a, y, z0 + 1, "minecraft:potted_azalea_bush");
                    put(b2, y, z0 + 1, "minecraft:potted_azalea_bush");
                }
                if (level >= 3)
                    for (int dx : new int[]{-5, 4}) {
                        fill(cx + dx - 1, y - 1 + 1, z0 + 8, cx + dx + 2, y, z0 + 9, b("M"));
                        put(cx + dx, y + 2, z1, banner("north"));
                    }
            }
            default -> { }
        }
    }

    /** 4.8.5 D6: the tea loft rug's colour: a muted one that sits under the style's cushions. */
    String rugColour() {
        return switch (style == null ? "" : style) {
            case "ki" -> "cyan";
            case "melee" -> "black";
            case "strike" -> "gray";
            case "evasion" -> "green";
            default -> "light_gray";
        };
    }

    String loftShoji(int along, int yy, int y) {
        if (along % 4 == 0) return b("P");
        return yy == y || yy == y + 3 ? b("J") : b("W");
    }

    /** A low tea table (a trapdoor on its top half) with a cushion on each side and a candle on it. */
    void teaTable(int x, int y, int z, String table) {
        put(x, y, z, table);
        put(x, y + 1, z, "minecraft:candle[candles=3,lit=true,waterlogged=false]");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) put(x + d[0], y, z + d[1], b("M"));
    }

    /** An elite's desk: two table blocks, a chair on its south side facing it; refined adds a lantern and a lectern. */
    void desk(int x, int y, int z, int level, String table) {
        put(x, y, z, table);
        put(x + 1, y, z, table);
        put(x, y, z + 1, "minecraft:dark_oak_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]");
        put(x + 1, y + 1, z, "minecraft:candle[candles=2,lit=true,waterlogged=false]");
        if (level >= 2) {
            put(x, y + 1, z, b("L"));
            put(x + 2, y, z, "minecraft:lectern[facing=south,has_book=false,powered=false]");
        }
    }

    /** One training piece in the style: focus stones (Ki), straw dummies with arms (Melee), anvils (Strike), bamboo
     *  poles (Evasion). */
    void dummy(int x, int y, int z, int level) {
        String d = b("D");
        switch (style == null ? "" : style) {
            case "ki" -> { put(x, y, z, d); put(x, y + 1, z, "minecraft:end_rod[facing=up]"); }
            case "melee" -> {
                put(x, y, z, b("P"));
                put(x, y + 1, z, d);
                put(x - 1, y + 1, z, "minecraft:spruce_fence[east=true,north=false,south=false,waterlogged=false,west=false]");
                put(x + 1, y + 1, z, "minecraft:spruce_fence[east=false,north=false,south=false,waterlogged=false,west=true]");
                put(x, y + 2, z, d);
            }
            case "strike" -> { put(x, y, z, level >= 2 ? b("E") : "minecraft:smooth_stone"); put(x, y + 1, z, d); }
            default -> { for (int k = 0; k < 1 + level; k++) put(x, y + k, z, d); }
        }
    }

    /** The spectator balcony along the north wall: a floor, a rail, stairs down at the west end. */
    void balcony(int level) {
        int[] h = L.hall;
        int by = floorY + L.balconyUp - 1;                 // the balcony's floor block
        fill(h[0] + 1, by, L.balconyZ[0], h[2] - 1, by, L.balconyZ[1], b("Q"));
        for (int x = h[0] + 4; x < L.mezzSide[0] - 1; x++) put(x, by + 1, L.balconyZ[1], b("H"));   // open to the east gallery
        for (int x = h[0] + 4; x < h[2]; x += 8) fill(x, floorY, L.balconyZ[1], x, by - 1, L.balconyZ[1], b("P"));
        // stairs at the west end, climbing north onto the balcony
        int steps = by - floorY + 1;
        for (int i = 0; i < steps; i++) {
            int z = L.balconyZ[1] + steps - i, y = floorY + i;
            fill(h[0] + 1, y, z, h[0] + 3, y, z, b("S") + "[facing=north,half=bottom,shape=straight,waterlogged=false]");
            if (i > 0) fill(h[0] + 1, floorY, z, h[0] + 3, y - 1, z, b("J"));
        }
        // 4.8.5 D3: the rail lanterns from basic (they are the balcony's only light; they came at refined), the banner
        // row on the back wall from refined (masterwork before; war banners, so it flies before a style is picked)
        for (int x = h[0] + 8; x < L.mezzSide[0] - 1; x += 8) put(x, by + 2, L.balconyZ[1], b("L"));
        if (level >= 2) for (int x = h[0] + 6; x < h[2]; x += 8) put(x, by + 3, L.balconyZ[0], warBanner("south"));
        mark485("balcony_lantern", h[0] + 8, by + 2, L.balconyZ[1]);
        mark485("balcony_banner", h[0] + 6, by + 3, L.balconyZ[0]);
        // benches
        for (int x = h[0] + 6; x < h[2] - 1; x += 2) put(x, by + 1, L.balconyZ[0] + 1, b("S") + "[facing=north,half=bottom,shape=straight,waterlogged=false]");
        // 4.8.11 (addendum 3): scrolls on the back wall between the banner spots, a viewing cushion in front of each
        // bench, plants between the benches, flower pots on the rail between its lanterns
        for (int x = h[0] + 10; x < h[2] - 2; x += 8) put(x, by + 3, L.balconyZ[0], warBanner("south"));
        for (int x = h[0] + 6; x < h[2] - 1; x += 2) put(x, by + 1, L.balconyZ[0] + 2, b("M"));
        for (int x = h[0] + 7; x < h[2] - 2; x += 8) put(x, by + 1, L.balconyZ[0] + 1, "minecraft:potted_azalea_bush");
        for (int x = h[0] + 12; x < L.mezzSide[0] - 1; x += 8) put(x, by + 2, L.balconyZ[1], "minecraft:potted_red_tulip");
        mark485("x11_balcony_cushion", h[0] + 6, by + 1, L.balconyZ[0] + 2);
        mark485("x11_balcony_scroll", h[0] + 10, by + 3, L.balconyZ[0]);
        mark485("x11_balcony_plant", h[0] + 7, by + 1, L.balconyZ[0] + 1);
    }

    /** The main sliding doors: through the hall's south wall into the entrance porch. */
    void doors() {
        int z = L.hall[3], x0 = L.mainDoor[0], x1 = L.mainDoor[1];
        fill(x0, floorY, z, x1, floorY + 3, z, air());
        // the porch: open its north wall and close the slot between the two buildings
        for (int zz = z + 1; zz < L.porch[0] + 1; zz++) {
            fill(x0 - 1, floorY - 1, zz, x1 + 1, floorY - 1, zz, b("F"));
            fill(x0 - 1, floorY, zz, x0 - 1, floorY + 4, zz, b("W"));
            fill(x1 + 1, floorY, zz, x1 + 1, floorY + 4, zz, b("W"));
            fill(x0, floorY + 4, zz, x1, floorY + 4, zz, b("J"));
        }
        fill(x0, floorY, L.porch[0], x1, floorY + 3, L.porch[0], air());
        // the porch floor and lights; noren over its south door
        for (int x = x0 - 4; x <= x1 + 4; x++) for (int zz = L.porch[0] + 1; zz < L.porch[1]; zz++)
            if (s.isAirOrVoid(fx + x, floorY, fz + zz) && s.isBlock(fx + x, floorY - 1, fz + zz)) put(x, floorY - 1, zz, b("F"));
        for (int zz = L.porch[0]; zz <= L.porch[1] + 1; zz++)
            for (int x = x0 - 6; x <= x1 + 6; x++)
                if (s.get(fx + x, floorY, fz + zz).contains("_door")) {
                    for (int dx = -2; dx <= 2; dx++) put(x + dx, floorY + 2, zz + 1, dx % 2 == 0 ? banner("south") : air());
                    return;
                }
    }

    /** Outside identity: the style's banners between the posts under the main eaves, on all four sides. */
    void outside() {
        int[] h = L.hall;
        int y = ceilY - 2;                              // under the main eaves (4.8.4: the hall is taller)
        for (int x = h[0] + 2; x < h[2]; x += 6) {
            if (s.isAirOrVoid(fx + x, y, fz + h[1] - 1)) put(x, y, h[1] - 1, banner("north"));
            if (x < L.porch[0] - 100 || Math.abs(x - (L.mainDoor[0] + L.mainDoor[1]) / 2) > 12)
                if (s.isAirOrVoid(fx + x, y, fz + h[3] + 1)) put(x, y, h[3] + 1, banner("south"));
        }
        for (int z = h[1] + 2; z < h[3]; z += 6) {
            if (s.isAirOrVoid(fx + h[0] - 1, y, fz + z)) put(h[0] - 1, y, z, banner("west"));
            if (s.isAirOrVoid(fx + h[2] + 1, y, fz + z)) put(h[2] + 1, y, z, banner("east"));
        }
    }

    // ------------------------------------------------------------------ the grounds and the garden (4.8.4)
    /** The plot's outer band LM keeps for its barrier shell (three layers at the plot boundary): no garden there. */
    static final int SHELL = 3;

    /** True when plot column (x, z) is garden: outside the foundation and the porch (the index's garden boxes) and
     *  inside the barrier band. */
    boolean garden(int x, int z) {
        if (x < SHELL || z < SHELL || x > s.sx - 1 - SHELL || z > s.sz - 1 - SHELL) return false;
        return x < fx || x > fx + L.footW - 1 || z < fz || z > fz + L.porch[1] + 2;
    }

    /** A garden block at plot (x, y, z); nothing outside the garden. */
    void gput(int x, int y, int z, String state) {
        if (state != null && garden(x, z)) s.set(x, y, z, state.contains(":") ? state : "minecraft:" + state);
    }

    /** The Visit landing point and the cells round it stay as the base leaves them (path, air above). */
    boolean nearSpawn(int x, int z) {
        return Math.abs(x - (fx + L.spawn[0])) <= 2 && Math.abs(z - (fz + L.spawn[1])) <= 2;
    }

    /** A tree, rock or bush from SceneKit, its footprint centred on plot (x, z), standing on the ground; only into air,
     *  only inside the garden. */
    void plant(Structure t, int x, int z) {
        int[] bb = t.bounds();
        if (bb == null) return;
        int ox = x - (bb[0] + bb[3]) / 2, oz = z - (bb[2] + bb[5]) / 2, oy = floorY - bb[1];
        for (int y = bb[1]; y <= bb[4]; y++) for (int k = bb[2]; k <= bb[5]; k++) for (int i = bb[0]; i <= bb[3]; i++) {
            String v = t.get(i, y, k);
            if (v.equals(Structure.VOID) || v.equals(Structure.AIR)) continue;
            int px = ox + i, py = oy + y, pz = oz + k;
            if (garden(px, pz) && s.isAirOrVoid(px, py, pz) && !nearSpawn(px, pz)) s.set(px, py, pz, v);
        }
    }

    void tree(String kind, double size, long seed, int x, int z) {
        plant(SceneKit.tree(SceneKit.SPECIES.get(kind), size, seed).toStructure(), x, z);
    }

    /** The walking path's block: dirt path (basic), gravel (refined), polished andesite with stone-brick edges
     *  (masterwork), with a few odd stones so it doesn't read as a stripe. */
    String pathBlock(int x, int z, boolean edge) {
        double h = BuildStyle.hash(x, 0, z, 484);
        return switch (tier) {
            // 4.8.11 (addendum 3): stone edging on the walk from basic
            case 1 -> edge ? (h < 0.4 ? "minecraft:mossy_cobblestone" : "minecraft:cobblestone")
                    : h < 0.18 ? "minecraft:coarse_dirt" : "minecraft:dirt_path";
            case 2 -> edge ? "minecraft:stone_bricks" : h < 0.2 ? "minecraft:andesite" : "minecraft:gravel";
            default -> edge ? "minecraft:stone_bricks" : h < 0.15 ? "minecraft:andesite" : "minecraft:polished_andesite";
        };
    }

    /** A pond (4.8.4's, 4.8.5 also a small one at basic): water two deep on clay in a stone rim, lily pads; columns
     *  {@code x0..x1}, centre ({@code cx, cz}), radii; {@code rocks}: odd rocks standing on the rim. */
    void pond(int x0, int x1, int cx, int cz, double rx, double rz, boolean rocks) {
        int g = floorY - 1;
        for (int z = cz - (int) rz - 3; z <= cz + (int) rz + 3; z++)
            for (int x = x0; x <= x1; x++) {
                double n = BuildStyle.noise(x * 0.3, 0, z * 0.3, 484) * 0.35;
                double d = Math.hypot((x - cx) / rx, (z - cz) / rz) + n - 0.15;
                if (d <= 1.0) {
                    gput(x, g - 2, z, "minecraft:clay");
                    gput(x, g - 1, z, "minecraft:water[level=0]");
                    gput(x, g, z, "minecraft:water[level=0]");
                    if (BuildStyle.hash(x, 5, z, 484) < 0.12) gput(x, g + 1, z, "minecraft:lily_pad");
                } else if (d <= 1.3) {
                    double h = BuildStyle.hash(x, 6, z, 484);
                    gput(x, g, z, h < 0.4 ? "minecraft:mossy_cobblestone" : h < 0.7 ? "minecraft:stone" : "minecraft:andesite");
                    if (rocks && h > 0.86) gput(x, g + 1, z, "minecraft:mossy_cobblestone");
                }
            }
    }

    /** 4.8.11 (addendum 3): stepping stones across the pond's water from the walk's side to its middle, every other cell. */
    void stepping(int x0, int cx, int cz) {
        int g = floorY - 1;
        boolean first = true;
        for (int x = x0; x <= cx; x += 2)
            if (s.get(x, g, cz).startsWith("minecraft:water")) {
                gput(x, g, cz, "minecraft:polished_andesite");
                if (first) { mark("x11_garden_stones", x, g, cz); first = false; }
            }
    }

    /** A stone lantern (toro): a stone post, the lantern, a stone cap. */
    void toro(int x, int z) {
        int g = floorY - 1;
        gput(x, g + 1, z, "minecraft:stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]");
        gput(x, g + 2, z, "minecraft:lantern[hanging=false,waterlogged=false]");
        gput(x, g + 3, z, "minecraft:stone_brick_slab[type=bottom,waterlogged=false]");
    }

    /** A bench of {@code len} stairs from (x, z) along +x ({@code alongX}) or +z, its sitter looking {@code look}. */
    void bench(int x, int z, int len, boolean alongX, String look) {
        String back = switch (look) { case "north" -> "south"; case "south" -> "north"; case "east" -> "west"; default -> "east"; };
        for (int i = 0; i < len; i++)
            gput(alongX ? x + i : x, floorY, alongX ? z : z + i,
                    "minecraft:spruce_stairs[facing=" + back + ",half=bottom,shape=straight,waterlogged=false]");
    }

    /** A standing banner in the style's colour (white without a style; LM recolours it to a picked banner). */
    void standingBanner(int x, int z, int rotation) {
        gput(x, floorY, z, "minecraft:" + (style == null ? "white" : accent.get("colour")) + "_banner[rotation=" + rotation + "]");
    }

    /**
     * The grounds round the hall. Always (the base): the path from the porch to the plot's south edge. The garden
     * upgrade builds a designed outdoor space in the strips round the hall, each level adding to the last:
     * <ol>
     *   <li>a walking path all the way round the hall (joining the main path), stone lanterns along it and by the main
     *       path, and a tree in each corner and at both ends of the side strips;</li>
     *   <li>a pond in the east strip (stone rim, lily pads, rocks) with benches at both ends, a pavilion with benches
     *       behind the hall (a path from the walk), and benches either side of the main path;</li>
     *   <li>a sparring yard with wooden posts in the west strip, the dojo's banners (main path, the yard, the walk's
     *       corners, the torii), cherry trees, bamboo, bushes and flowers everywhere there is grass, and a torii over
     *       the main path.</li>
     * </ol>
     * Nothing is placed in the barrier band at the plot edge or round the Visit landing point.
     */
    void grounds(int garden) {
        int px = (L.mainDoor[0] + L.mainDoor[1]) / 2;
        int zEnd = s.sz - fz - 1, zFrom = L.porch[1] + 1;
        String path = b("O");
        int g = floorY - 1;                             // the ground's top layer: level with the hall floor
        for (int z = zFrom; z <= zEnd; z++) {
            fill(px - 2, g, z, px + 2, g, z, path);
            for (int side : new int[]{-3, 3}) if (BuildStyle.hash(px + side, 0, z, 68) < 0.45) put(px + side, g, z, path);
        }
        if (garden <= 0) return;
        // plot coordinates from here: the foundation box and the walk round it (one grass row from the foundation)
        int X0 = fx, X1 = fx + L.footW - 1, Z0 = fz, Z1 = fz + L.porch[1] + 2, PX = fx + px;
        int wx0 = X0 - 4, wx1 = X1 + 4, wz0 = Z0 - 4, wz1 = Z1 + 4;        // the walk's outer corners
        int lastX = s.sx - 1 - SHELL, lastZ = s.sz - 1 - SHELL;

        // ---- level 1: the walk, stone lanterns, trees
        for (int z = wz0; z <= wz1; z++)
            for (int x = wx0; x <= wx1; x++) {
                boolean onWalk = x <= wx0 + 2 || x >= wx1 - 2 || z <= wz0 + 2 || z >= wz1 - 2;
                if (!onWalk || !garden(x, z)) continue;
                boolean edge = x == wx0 || x == wx1 || z == wz0 || z == wz1
                        || ((x == wx0 + 2 || x == wx1 - 2) && z > wz0 + 2 && z < wz1 - 2)
                        || ((z == wz0 + 2 || z == wz1 - 2) && x > wx0 + 2 && x < wx1 - 2);
                gput(x, g, z, pathBlock(x, z, edge));
            }
        mark("garden_lantern", wx0 + 6, g + 2, Z0 - 1);
        mark("garden_walk", wx0 + 1, g, (Z0 + Z1) / 2);
        for (int x = wx0 + 6; x <= wx1 - 6; x += 12) {                 // on the grass row between walk and hall
            toro(x, Z0 - 1);
            if (Math.abs(x - PX) > 4) toro(x, Z1 + 1);
        }
        for (int z = wz0 + 6; z <= wz1 - 6; z += 12) { toro(X0 - 1, z); toro(X1 + 1, z); }
        for (int z = fz + zFrom + 2; z <= lastZ; z += 5) for (int x : new int[]{PX - 4, PX + 4}) toro(x, z);
        String corner = garden >= 3 ? "cherry" : "oak";
        int[][] corners = {{SHELL + 4, SHELL + 4}, {lastX - 4, SHELL + 4}, {SHELL + 4, lastZ - 3}, {lastX - 4, lastZ - 3}};
        for (int i = 0; i < 4; i++) tree(corner, 1.2, 680 + i, corners[i][0], corners[i][1]);
        int midW = (SHELL + wx0) / 2, midE = (wx1 + lastX) / 2;
        for (int z : new int[]{Z0 + 8, Z1 - 10}) {
            tree("birch", 0.9, 690 + z, midW, z);
            tree("birch", 0.9, 691 + z, midE, z);
        }
        // 4.8.5 D10: from basic a small pond at the middle of the east strip (where refined's full pond grows from) and
        // the bench pair either side of the main path (they were refined's), so the garden reads designed at level 1
        int pcx = midE, pcz = (Z0 + Z1) / 2;
        double rx = (lastX - wx1 - 2) / 2.0, rz = (Z1 - Z0) / 2.0 - 12;
        pond(wx1 + 1, lastX, pcx, pcz, rx, 6, false);
        mark("garden_pond_small", pcx, g, pcz);
        mark("garden_pond_full", pcx, g, pcz + 15);
        mark("garden_bench_path", PX - 7, floorY, wz1 + 2);
        bench(PX - 7, wz1 + 2, 3, false, "east");
        bench(PX + 7, wz1 + 2, 3, false, "west");
        // 4.8.11 (addendum 3): stepping stones into the pond, two more trees behind the hall, flower beds along the
        // hall and a few bushes on the open grass, from basic
        stepping(wx1 + 1, pcx, pcz);
        // smaller and close to the plot's back edge, so no canopy reaches under the hall's eaves
        for (int x : new int[]{X0 + 19, X1 - 19}) tree("oak", 0.8, 720 + x, x, SHELL + 3);
        for (int z = SHELL; z <= lastZ; z++)
            for (int x = SHELL; x <= lastX; x++) {
                if (!garden(x, z) || nearSpawn(x, z) || !s.get(x, g, z).startsWith("minecraft:grass_block") || !s.isAirOrVoid(x, g + 1, z)) continue;
                double h = BuildStyle.hash(x, 12, z, 4811);
                boolean inner = x == X0 - 1 || x == X1 + 1 || z == Z0 - 1 || z == Z1 + 1;
                if (inner && h < 0.45) gput(x, g + 1, z, BuildKit.FLOWERS[(int) (BuildStyle.hash(x, 13, z, 4811) * BuildKit.FLOWERS.length)]);
                else if (!inner && h < 0.03) gput(x, g + 1, z, "minecraft:oak_leaves[distance=7,persistent=true,waterlogged=false]");
            }
        if (garden < 2) {
            return;
        }

        // ---- level 2: the full pond in the east strip, the pavilion behind the hall, benches
        pond(wx1 + 1, lastX, pcx, pcz, rx, rz, true);
        stepping(wx1 + 1, pcx, pcz);                    // 4.8.11: the stepping stones stay over the bigger pond
        mark("garden_pond", pcx, g, pcz);
        mark("garden_bench", pcx, floorY, pcz - (int) rz - 5);
        mark("garden_pavilion", PX - 3 - 1, g + 4, SHELL + 1);
        bench(pcx - 1, pcz - (int) rz - 5, 3, true, "south");
        bench(pcx - 1, pcz + (int) rz + 5, 3, true, "north");
        // the pavilion: a raised wooden floor, four posts, a slab roof, benches facing in, a lantern
        int gz0 = SHELL + 1, gz1 = wz0 - 1, gx0 = PX - 3, gx1 = PX + 3;
        for (int x = gx0; x <= gx1; x++) for (int z = gz0; z <= gz1; z++) gput(x, g, z, b("J"));
        for (int x = PX - 1; x <= PX + 1; x++) for (int z = gz1 + 1; z < wz0 + 3; z++) gput(x, g, z, pathBlock(x, z, false));
        for (int[] c : new int[][]{{gx0, gz0}, {gx1, gz0}, {gx0, gz1}, {gx1, gz1}})
            for (int y = g + 1; y <= g + 3; y++) gput(c[0], y, c[1], b("P"));
        for (int x = gx0 - 1; x <= gx1 + 1; x++) for (int z = gz0 - 1; z <= gz1 + 1; z++)
            gput(x, g + 4, z, "minecraft:dark_oak_slab[type=" + (x == gx0 - 1 || x == gx1 + 1 || z == gz0 - 1 || z == gz1 + 1 ? "bottom" : "top") + ",waterlogged=false]");
        gput(PX, g + 4, (gz0 + gz1) / 2, "minecraft:dark_oak_planks");
        gput(PX, g + 3, (gz0 + gz1) / 2, b("L").replace("hanging=false", "hanging=true"));
        bench(gx0 + 1, gz0 + 1, gz1 - gz0 - 1, false, "east");
        bench(gx1 - 1, gz0 + 1, gz1 - gz0 - 1, false, "west");
        if (garden < 3) return;

        // ---- level 3: the sparring yard, banners, full planting, the torii
        int yz0 = Z0 + 18, yz1 = Z1 - 22, yx0 = SHELL + 1, yx1 = wx0 - 1;
        for (int z = yz0; z <= yz1; z++) for (int x = yx0; x <= yx1; x++) {
            boolean border = x == yx0 || x == yx1 || z == yz0 || z == yz1;
            gput(x, g, z, border ? "minecraft:stripped_spruce_wood[axis=y]"
                    : BuildStyle.hash(x, 7, z, 484) < 0.3 ? "minecraft:packed_mud" : "minecraft:coarse_dirt");
            for (int y = g + 1; y <= g + 12; y++) if (garden(x, z) && !s.isAirOrVoid(x, y, z) && s.get(x, y, z).contains("leaves")) s.set(x, y, z, Structure.AIR);
        }
        for (int z = yz0 + 3; z <= yz1 - 3; z += 5)
            for (int x : new int[]{yx0 + 2, yx1 - 2}) {
                for (int y = g + 1; y <= g + 3; y++) gput(x, y, z, "minecraft:stripped_spruce_log[axis=y]");
                gput(x, g + 2, z - 1, "minecraft:spruce_fence[east=false,north=false,south=true,waterlogged=false,west=false]");
                gput(x, g + 2, z + 1, "minecraft:spruce_fence[east=false,north=true,south=false,waterlogged=false,west=false]");
                gput(x, g + 4, z, "minecraft:stripped_spruce_wood[axis=y]");
            }
        for (int z : new int[]{yz0 + 1, yz1 - 1}) gput((yx0 + yx1) / 2, g + 1, z, "minecraft:hay_block[axis=y]");
        mark("garden_post", yx0 + 2, g + 1, yz0 + 3);
        mark("garden_banner", PX - 6, floorY, Z1 + 1);
        mark("garden_torii", PX - 4, g + 2, lastZ - 1);
        standingBanner(yx1, yz0, 12);
        standingBanner(yx1, yz1, 12);
        // the dojo's banners: by the main path, at the walk's corners, by the torii
        int tz = lastZ - 1;
        for (int x : new int[]{PX - 6, PX + 6}) { standingBanner(x, Z1 + 1, 0); standingBanner(x, tz, 0); }
        standingBanner(wx0 - 1, wz0 - 1, 14);
        standingBanner(wx1 + 1, wz0 - 1, 2);
        standingBanner(wx0 - 1, wz1 + 1, 10);
        standingBanner(wx1 + 1, wz1 + 1, 6);
        // the torii over the main path
        for (int x : new int[]{PX - 4, PX + 4}) for (int y = g + 1; y <= g + 7; y++) s.set(x, y, tz, b("G"));
        for (int x = PX - 6; x <= PX + 6; x++) s.set(x, g + 8, tz, "minecraft:polished_blackstone");
        for (int x = PX - 4; x <= PX + 4; x++) s.set(x, g + 6, tz, b("G"));
        s.set(PX, g + 7, tz, b("G"));
        // trees: cherries behind the hall and at the ends of the side strips, bamboo in the back corners
        for (int x : new int[]{X0 + 10, X0 + 28, X1 - 28, X1 - 10}) tree("cherry", 1.0, 700 + x, x, (SHELL + wz0) / 2);
        tree("cherry", 0.95, 711, midE, Z1 - 2);
        tree("azalea", 1.0, 712, midW, Z1 - 2);
        for (int[] c : new int[][]{{SHELL + 9, SHELL + 1}, {lastX - 10, SHELL + 1}})
            for (int i = 0; i < 14; i++) {
                int bx = c[0] + (int) (BuildStyle.hash(i, 1, c[0], 484) * 4), bz = c[1] + (int) (BuildStyle.hash(i, 2, c[0], 484) * 5);
                int hgt = 4 + (int) (BuildStyle.hash(i, 3, c[0], 484) * 4);
                if (!s.isAirOrVoid(bx, g + 1, bz)) continue;
                for (int y = g + 1; y < g + 1 + hgt; y++) gput(bx, y, bz, "minecraft:bamboo[age=1,leaves=" + (y >= g + hgt - 1 ? "large" : y >= g + hgt - 2 ? "small" : "none") + ",stage=0]");
            }
        // bushes and flowers on the grass everywhere else
        for (int z = SHELL; z <= lastZ; z++)
            for (int x = SHELL; x <= lastX; x++) {
                if (!garden(x, z) || nearSpawn(x, z) || !s.get(x, g, z).startsWith("minecraft:grass_block") || !s.isAirOrVoid(x, g + 1, z)) continue;
                double h = BuildStyle.hash(x, 8, z, 484), n = BuildStyle.noise(x * 0.12, 0, z * 0.12, 485);
                boolean inner = x == X0 - 1 || x == X1 + 1 || z == Z0 - 1 || z == Z1 + 1;
                if (inner) {
                    if (h < 0.5) gput(x, g + 1, z, h < 0.2 ? "minecraft:flowering_azalea" : "minecraft:azalea");
                } else if (h < 0.28 * (0.6 + n)) gput(x, g + 1, z, "minecraft:grass");
                else if (h < 0.28 * (0.6 + n) + 0.07) gput(x, g + 1, z, BuildKit.FLOWERS[(int) (BuildStyle.hash(x, 9, z, 484) * BuildKit.FLOWERS.length)]);
            }
    }

    // ------------------------------------------------------------------ pictures
    static BlockLib LIB;

    BufferedImage plan(String title) { return plan(title, 1100, 1000, null); }

    /** The floor plan, roof off. {@code green}: columns (plot x, z packed) tinted green, the Buy button's colour (the
     *  menu's "what this adds"); a picture with no title gets no labels (the menu says what it shows). */
    BufferedImage plan(String title, int w, int h, java.util.Set<Long> green) {
        Structure c = s.copy();
        c.fill(0, floorY + 2, 0, c.sx - 1, c.sy - 1, c.sz - 1, Structure.AIR);
        // keep the balcony floor (one layer above the cut) by drawing it into the cut
        int by = floorY + L.balconyUp - 1;
        for (int z = L.balconyZ[0]; z <= L.balconyZ[1]; z++)
            for (int x = L.hall[0] + 1; x < L.hall[2]; x++) if (s.isBlock(fx + x, by, fz + z)) c.set(fx + x, floorY + 1, fz + z, s.get(fx + x, by, fz + z));
        // crop to the foundation and the porch
        Structure crop = new Structure(L.footW + 2, c.sy, L.porch[1] + 4);
        for (int y = 0; y < c.sy; y++) for (int z = 0; z < crop.sz; z++) for (int x = 0; x < crop.sx; x++)
            crop.set(x, y, z, c.get(fx - 1 + x, y, fz - 1 + z));
        BlockRender.Options o = new BlockRender.Options();
        o.width = w; o.height = h; o.ao = true;
        if (green != null) {
            o.highlight = new java.util.HashMap<>();
            for (long col : green) {
                int x = (int) (col >> 32) - (fx - 1), z = (int) col - (fz - 1);
                for (int y = 0; y <= floorY + 1; y++) o.highlight.put(Structure.pack(x, y, z), 0x3CD25A);
            }
        }
        BlockRender r = new BlockRender(crop, LIB, o);
        BlockRender.Camera cam = r.fitOrtho(180, 89.9);
        if (title.isEmpty()) return noSky(r, cam);
        BufferedImage img = r.render(cam);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        java.util.function.BiFunction<Double, Double, double[]> at = (x, z) -> r.project(new double[]{x + 1, floorY + 2, z + 1, 0, 0, 0, 0, 0});
        for (int k = 0; k < L.rings.size(); k++)
            label(g, at.apply((double) L.rings.get(k)[0] + .5, (double) L.rings.get(k)[1] + .5), "Ring " + (k + 1), k < st.arenas);
        label(g, at.apply((L.hall[0] + L.hall[2]) / 2.0, (L.balconyZ[0] + L.balconyZ[1]) / 2.0 + .5), "Spectator balcony",
                st.level("spectator") > 0);
        String[] names = {"Training hall", "Meditation", "Trophy hall", "Master quarters"};
        int i = 0;
        for (Map.Entry<String, int[]> e : L.rooms.entrySet()) {
            int[] rm = e.getValue();
            label(g, at.apply((rm[0] + rm[1]) / 2.0 + .5, (L.wingZ + L.hall[3]) / 2.0 + .5), names[i++], st.level(e.getKey()) > 0);
        }
        label(g, at.apply((L.corridor[0] + L.corridor[1]) / 2.0 + .5, (L.porch[0] + L.porch[1]) / 2.0 + 1), "Main doors", true);
        title(g, img, title);
        g.dispose();
        return img;
    }

    /** A plan label; a part the dojo hasn't bought reads "... (empty)" in grey. */
    static void label(Graphics2D g, double[] p, String text, boolean built) {
        if (!built) text = text + " (empty)";
        g.setFont(new Font("SansSerif", built ? Font.BOLD : Font.PLAIN, 17));
        FontMetrics fm = g.getFontMetrics();
        int w = fm.stringWidth(text) + 14, h = fm.getHeight() + 4;
        int x = (int) p[0] - w / 2, y = (int) p[1] - h / 2;
        g.setColor(new Color(0, 0, 0, 175));
        g.fillRoundRect(x, y, w, h, 8, 8);
        g.setColor(built ? Color.WHITE : new Color(190, 190, 190));
        g.drawString(text, x + 7, y + fm.getAscent() + 2);
    }

    static void title(Graphics2D g, BufferedImage img, String text) {
        g.setFont(new Font("SansSerif", Font.BOLD, 20));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRect(0, 0, img.getWidth(), fm.getHeight() + 10);
        g.setColor(Color.WHITE);
        g.drawString(text, 10, fm.getAscent() + 5);
    }

    BufferedImage view(BlockRender r, BlockRender.Camera c, String title) {
        BufferedImage img = r.render(c);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        title(g, img, title);
        g.dispose();
        return img;
    }

    BlockRender.Camera eye(double x, double y, double z, double tx, double ty, double tz, double fov) {
        BlockRender.Camera c = BlockRender.Camera.look(fx + x, y, fz + z, fx + tx, ty, fz + tz);
        c.fov = fov;
        return c;
    }

    Map<String, BufferedImage> pictures(String name) {
        Map<String, BufferedImage> out = new LinkedHashMap<>();
        String who = style == null ? "a new dojo (one sparring mat, no style yet)"
                : STYLE_NAMES.get(style) + ", " + TIER_NAMES[tier].toLowerCase(Locale.ROOT);
        out.put("plan", plan("Floor plan - " + who));
        if (style == null) out.put("menu_plan", plan("", 600, 545, null));   // the new dojo on My dojo and Upgrades
        BlockRender.Options o = new BlockRender.Options();
        o.width = 1100; o.height = 640;
        BlockRender r = new BlockRender(s, LIB, o);
        double eyeB = floorY + L.balconyUp + 1.62;
        int midX = (L.hall[0] + L.hall[2]) / 2;
        out.put("arena", view(r, eye(midX + 3.5, eyeB + 1.3, L.balconyZ[1] + 0.4, midX + 3.5, floorY, (L.balconyZ[1] + L.wingZ) / 2.0 + 4, 84),
                "The hall floor from the spectator balcony - " + who));
        int[] tr = L.rooms.get("training_hall");
        double tx = (tr[0] + tr[1]) / 2.0 + .5;
        out.put("training", view(r, eye(tx - 4, floorY + 2.2, L.wingZ + 1.3, tx + 1, floorY + 0.6, L.hall[3] - 2, 84),
                "The training hall from its door - " + who));
        out.put("outside", view(r, r.fitOrtho(150, 28), "Outside - " + who));
        out.put("front", view(r, r.fitPerspective(180, 10, 0), "From the path - " + who));
        o.daylight = 0;
        BlockRender rn = new BlockRender(s, LIB, o);
        out.put("night", view(rn, rn.fitOrtho(150, 28), "At night - " + who));
        if ("ki".equals(style)) out.putAll(mezzPictures(who));        // one style shows every tier
        if ("ki".equals(style) || style == null) out.putAll(designPictures(who));   // 4.8.5 Part D
        return out;
    }

    /** 4.8.4: the mezzanine: a section through the south wing (roof off), the upper floor from above, and the views
     *  the test rig photographs in game (the walkway, the tea room, the elite desks, the trophy hall, the gallery). */
    Map<String, BufferedImage> mezzPictures(String who) {
        Map<String, BufferedImage> out = new LinkedHashMap<>();
        int[] h = L.hall;
        int my = mezzY();
        BlockRender.Options so = new BlockRender.Options();
        so.width = 1100; so.height = 640; so.ao = true;
        Structure sec = new Structure(L.footW + 2, ceilY, h[3] - L.wingZ + 16);
        for (int y = 0; y < sec.sy; y++) for (int z = 0; z < sec.sz; z++) for (int x = 0; x < sec.sx; x++)
            sec.set(x, y, z, s.get(fx - 1 + x, y, fz + L.wingZ - 13 + z));
        BlockRender rs = new BlockRender(sec, LIB, so);
        out.put("mezz_section", view(rs, rs.fitOrtho(340, 32), "The mezzanine over the south wing, roof off - " + who));
        Structure up = s.copy();
        up.fill(0, my + 4, 0, up.sx - 1, up.sy - 1, up.sz - 1, Structure.AIR);
        Structure crop = new Structure(L.footW + 2, up.sy, L.porch[1] + 4);
        for (int y = 0; y < up.sy; y++) for (int z = 0; z < crop.sz; z++) for (int x = 0; x < crop.sx; x++)
            crop.set(x, y, z, up.get(fx - 1 + x, y, fz - 1 + z));
        BlockRender ru = new BlockRender(crop, LIB, so);
        out.put("mezz_plan", view(ru, ru.fitOrtho(180, 89.9), "Upper floor from above (walkway, gallery, lofts) - " + who));
        BlockRender.Options o = new BlockRender.Options();
        o.width = 1100; o.height = 640;
        BlockRender r = new BlockRender(s, LIB, o);
        for (Map.Entry<String, double[]> v : views().entrySet()) {
            if (!VIEW_TITLES.containsKey(v.getKey())) continue;
            double[] e = v.getValue();
            out.put("mezz_" + v.getKey(), view(r, eye(e[0] - fx, e[1], e[2] - fz, e[3] - fx, e[4], e[5] - fz, 84), VIEW_TITLES.get(v.getKey()) + " - " + who));
        }
        return out;
    }

    /** 4.8.5 Part D: the room design's eye-level views (the in-game shots of the test rig), pictures first. */
    Map<String, BufferedImage> designPictures(String who) {
        Map<String, BufferedImage> out = new LinkedHashMap<>();
        BlockRender.Options o = new BlockRender.Options();
        o.width = 1100; o.height = 640;
        BlockRender r = new BlockRender(s, LIB, o);
        for (Map.Entry<String, double[]> v : views().entrySet()) {
            if (!VIEW_TITLES_485.containsKey(v.getKey())) continue;
            double[] e = v.getValue();
            out.put("d485_" + v.getKey(), view(r, eye(e[0] - fx, e[1], e[2] - fz, e[3] - fx, e[4], e[5] - fz, 84), VIEW_TITLES_485.get(v.getKey()) + " - " + who));
        }
        return out;
    }

    static final Map<String, String> VIEW_TITLES_485 = Map.ofEntries(
            Map.entry("med_eye", "The meditation room at eye level"), Map.entry("quarters_eye", "The master quarters at eye level"),
            Map.entry("balcony_eye", "The spectator balcony at eye level"), Map.entry("training_eye", "The training hall from its door"),
            Map.entry("trophy_far", "The trophy hall's plinths from the hall floor"), Map.entry("overlook", "The training floor from the walkway, through the gallery opening"),
            Map.entry("street", "The hall from the street"), Map.entry("unbuilt", "An unbuilt room (the master quarters)"),
            Map.entry("ring_corner", "Ring 1's corner dressing"), Map.entry("garden_pond", "The garden's pond"),
            Map.entry("garden_benches", "The benches by the main path"));

    static final Map<String, String> VIEW_TITLES = Map.of("walkway", "The mezzanine walkway from the west stairs",
            "front", "The mezzanine from the hall floor", "tea", "The tea room and library loft",
            "desks", "The elite desks over the master quarters", "trophy", "The trophy hall, double height",
            "gallery", "The training floor from its gallery", "link", "The east gallery joining the balcony");

    /** 4.8.4: viewpoints (plot coordinates: eye x, y, z, then the point looked at) for the pictures and the in-game
     *  screenshots of the test rig (the index's "views"). */
    Map<String, double[]> views() {
        int[] h = L.hall;
        int my = mezzY(), z0 = L.mezzZ[0], z1 = L.hall[3] - 1;
        double eyeUp = my + 1 + 1.62;
        int[] med = L.rooms.get("meditation"), qu = L.rooms.get("quarters"), tr = L.rooms.get("trophy_hall"), th = L.rooms.get("training_hall");
        Map<String, double[]> m = new LinkedHashMap<>();
        m.put("walkway", new double[]{fx + h[0] + 1.5, eyeUp, fz + z0 + 1.5, fx + h[2] - 10, my, fz + z0 + 2});
        m.put("front", new double[]{fx + (h[0] + h[2]) / 2.0, floorY + 1.62, fz + L.wingZ - 22, fx + (h[0] + h[2]) / 2.0, my + 3, fz + L.wingZ});
        double mx = (med[0] + med[1]) / 2.0 + .5;
        m.put("tea", new double[]{fx + mx - 3, eyeUp, fz + L.wingZ + 1.3, fx + mx + 1, my + 1, fz + z1});
        double qx = (qu[0] + qu[1]) / 2.0 + .5;
        m.put("desks", new double[]{fx + qx, eyeUp + 1, fz + L.wingZ + 1.3, fx + qx, my + 1, fz + z1 - 4});
        double tx = (tr[0] + tr[1]) / 2.0 + .5;
        m.put("trophy", new double[]{fx + tx, floorY + 1.62, fz + L.wingZ + 1.5, fx + tx, floorY + 6, fz + z1});
        double gx = (th[0] + th[1]) / 2.0 + .5;
        m.put("gallery", new double[]{fx + gx, eyeUp, fz + L.wingZ + 1.5, fx + gx, floorY, fz + z1 - 3});
        m.put("link", new double[]{fx + L.mezzSide[1] + .5, eyeUp, fz + L.balconyZ[0] + 1.5, fx + L.mezzSide[0], my, fz + z0});
        // 4.8.5 Part D: eye-level views of the furnished rooms, the plinths from the door, the gallery opening, the street,
        // an unbuilt room, a ring corner and the basic garden's pond and benches
        double eye = floorY + 1.62;
        m.put("med_eye", new double[]{fx + mx - 4, eye, fz + L.wingZ + 1.5, fx + mx, floorY, fz + (L.wingZ + 1 + z1 - 4) / 2.0 + 2});
        m.put("quarters_eye", new double[]{fx + qx + 3, eye, fz + L.wingZ + 1.5, fx + qx - 2, floorY + 0.3, fz + z1 - 2});
        m.put("balcony_eye", new double[]{fx + h[0] + 9.5, floorY + L.balconyUp + 1.62, fz + L.balconyZ[1] + 0.3,
                fx + h[0] + 26, floorY + L.balconyUp + 2.5, fz + L.balconyZ[0] + 0.5});
        double thx = (th[0] + th[1]) / 2.0 + .5;
        m.put("training_eye", new double[]{fx + thx + 5, eye, fz + L.wingZ + 1.5, fx + thx - 3, floorY + 1, fz + z1 - 3});
        m.put("trophy_far", new double[]{fx + tx, eye, fz + L.wingZ + 1.5, fx + tx, floorY + 1, fz + z1});
        m.put("overlook", new double[]{fx + gx, eyeUp, fz + L.wingZ - 0.6, fx + gx, floorY, fz + L.wingZ + 8});
        double cxp = s.sx / 2.0;
        int pxs = fx + (L.mainDoor[0] + L.mainDoor[1]) / 2;
        m.put("street", new double[]{pxs + 14.5, floorY + 7, s.sz - 5.5, pxs - 6, floorY + 12, fz + L.hall[3] - 10});
        m.put("unbuilt", new double[]{fx + qx - 6, eye + 1, fz + L.wingZ - 7, fx + qx, floorY + 0.5, fz + L.wingZ + 6});
        int[] r1 = L.rings.get(0);
        m.put("ring_corner", new double[]{fx + r1[0] + 6.5, eye + 1, fz + r1[1] + 12.5, fx + r1[0] + 13, floorY + 2, fz + r1[1] + 8});
        int lastX = s.sx - 1 - SHELL, wx1 = fx + L.footW - 1 + 4, pcx = (wx1 + lastX) / 2, pcz = (fz + fz + L.porch[1] + 2) / 2;
        m.put("garden_pond", new double[]{pcx - 1.5, floorY + 4, pcz + 14.5, pcx, floorY - 1, pcz});
        int PX = fx + (L.mainDoor[0] + L.mainDoor[1]) / 2, wz1 = fz + L.porch[1] + 2 + 4;
        m.put("garden_benches", new double[]{PX + 0.5, floorY + 3.5, wz1 + 9.5, PX + 0.5, floorY, wz1 + 2});
        double cx = s.sx / 2.0, cz = s.sz / 2.0;
        // inside the plot: a test server sends only the chunks near the camera
        m.put("garden_se", new double[]{s.sx - 4, floorY + 24, s.sz - 4, cx + 12, floorY, cz + 12});
        m.put("garden_nw", new double[]{4, floorY + 24, 4, cx - 12, floorY, cz - 12});
        m.put("garden_west", new double[]{5, floorY + 12, cz + 34, 9, floorY, cz - 10});
        m.put("garden_front", new double[]{cx, floorY + 9, s.sz - 5, cx, floorY + 2, fz + L.porch[1] - 4});
        m.put("garden_east", new double[]{s.sx - 5, floorY + 14, fz + 4, s.sx - 10, floorY, cz + 10});
        return m;
    }

    // ------------------------------------------------------------------ upgrade previews (the menus)
    /** The part of the dojo an upgrade builds, in foundation coordinates {x0, z0, x1, z1, cut, yaw}: cut is how many
     *  layers above the floor stay in the close-up (the roof and room ceilings come off), yaw where the camera looks
     *  from. Null: the grounds (the garden). */
    int[] partBox(String id, State before) {
        int[] h = L.hall;
        switch (id) {
            case "arena" -> {
                int[] c = L.rings.get(Math.min(before.arenas, L.rings.size() - 1));
                int r = L.ringSize / 2 + 2;
                return new int[]{c[0] - r, c[1] - r, c[0] + r, c[1] + r, 4, 150};
            }
            case "spectator" -> { return new int[]{h[0] + 1, h[1] + 1, h[2] - 1, L.balconyZ[1] + L.balconyUp + 2, L.balconyUp + 2, 150}; }
            case "garden" -> { return null; }
            default -> {
                int[] rm = L.rooms.get(id);
                if (rm == null) throw new IllegalArgumentException("no picture for " + id);
                return new int[]{rm[0] - 1, L.wingZ, rm[1] + 1, h[3], 3, 330};   // from the hall side, over the low partition
            }
        }
    }

    /** That part of the dojo, roof off, from above and to the south-east. */
    BufferedImage closeUp(int[] box, String caption, java.util.Set<Long> green) {
        BlockRender.Options o = new BlockRender.Options();
        o.width = 520; o.height = 400;
        BlockRender r;
        if (box == null) {
            if (green != null) {
                o.highlight = new java.util.HashMap<>();
                for (long c : green) {
                    int x = (int) (c >> 32), z = (int) c;
                    for (int y = 0; y < s.sy; y++) if (s.isBlock(x, y, z)) o.highlight.put(Structure.pack(x, y, z), 0x3CD25A);
                }
            }
            r = new BlockRender(s, LIB, o);
            return caption(noSky(r, r.fitOrtho(150, 30)), caption);
        }
        int m = 3, x0 = box[0] - m, z0 = box[1] - m, x1 = box[2] + m, z1 = box[3] + m, top = floorY + box[4];
        Structure c = new Structure(x1 - x0 + 1, top + 1, z1 - z0 + 1);
        for (int y = 0; y <= top; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++)
            c.set(x - x0, y, z - z0, s.get(fx + x, y, fz + z));
        r = new BlockRender(c, LIB, o);
        return caption(noSky(r, r.fitOrtho(box[5], 45)), caption);
    }

    /** Columns (plot x, z packed) inside {@code box} where two builds of the same plot differ. */
    static java.util.Set<Long> changed(DojoKit a, DojoKit b, int[] box) {
        java.util.Set<Long> out = new java.util.HashSet<>();
        int x0 = 0, z0 = 0, x1 = b.s.sx - 1, z1 = b.s.sz - 1;
        if (box != null) { x0 = b.fx + box[0]; z0 = b.fz + box[1]; x1 = b.fx + box[2]; z1 = b.fz + box[3]; }
        for (int z = z0; z <= z1; z++)
            for (int x = x0; x <= x1; x++) {
                if (box == null && x >= b.fx && x < b.fx + b.L.footW && z >= b.fz && z <= b.fz + b.L.porch[1]) continue;
                for (int y = 0; y < b.s.sy; y++)
                    if (!a.s.get(x, y, z).equals(b.s.get(x, y, z))) { out.add(((long) x << 32) | (z & 0xFFFFFFFFL)); break; }
            }
        return out;
    }

    /** Now, after and where: the three pictures an upgrade page shows. */
    static Map<String, BufferedImage> upgradePictures(Structure[] halls, Layout L, State before, String id) {
        State after = before.with(id);
        DojoKit a = new DojoKit(halls[before.hallTier() - 1], L, before);
        a.build();
        DojoKit b = new DojoKit(halls[after.hallTier() - 1], L, after);
        b.build();
        int[] box = b.partBox(id, before);
        java.util.Set<Long> green = changed(a, b, box);
        if (box != null)                                // the whole part the upgrade builds or raises, not only what changed
            for (int z = box[1]; z <= box[3]; z++) for (int x = box[0]; x <= box[2]; x++)
                green.add(((long) (b.fx + x) << 32) | ((b.fz + z) & 0xFFFFFFFFL));
        Map<String, BufferedImage> out = new LinkedHashMap<>();
        out.put("now", a.closeUp(box, "Now", null));
        out.put("after", b.closeUp(box, "After", null));
        out.put("map", box == null ? b.closeUp(null, "Where", green) : caption(b.plan("", 520, 473, green), "Where"));
        return out;
    }

    /** The render with the sky left out (transparent), so the menu's own box shows round the building. */
    static BufferedImage noSky(BlockRender r, BlockRender.Camera cam) {
        BufferedImage img = r.render(cam);
        BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++)
                if (r.zb[y * img.getWidth() + x] != Float.MAX_VALUE) out.setRGB(x, y, img.getRGB(x, y) | 0xFF000000);
        return out;
    }

    // Captions in Minecraft's own font (the toolkit's McFont, read from the installed game), like the menu around them.
    static McFont FONT;
    static boolean fontTried;

    static BufferedImage caption(BufferedImage img, String text) {
        if (text == null) return img;
        if (!fontTried) {
            fontTried = true;
            try {
                FONT = McFont.load(new File(System.getProperty("mc.install", "C:/Users/antho/curseforge/minecraft/Install")));
            } catch (Exception e) {
                System.out.println("no Minecraft font (" + e.getMessage() + "): captions in a system font");
            }
        }
        Graphics2D g = img.createGraphics();
        int k = 3;
        int w = FONT != null ? FONT.width(text) : text.length() * 6;
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, 0, (w + 8) * k, (McFont.LINE + 5) * k);
        if (FONT != null) {
            FONT.draw((x0, y0, x1, y1, argb) -> {
                g.setColor(new Color(argb, true));
                g.fillRect((int) Math.round(x0 * k), (int) Math.round(y0 * k), (int) Math.round((x1 - x0) * k), (int) Math.round((y1 - y0) * k));
            }, text, 4, 3, 0xFFFFFFFF, true);
        } else {
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 9 * k));
            g.drawString(text, 4 * k, 11 * k);
        }
        g.dispose();
        return img;
    }

    static BufferedImage sheet(List<BufferedImage> imgs, List<String> rowNames, int cols, String title, double scale) {
        int w = (int) (imgs.get(0).getWidth() * scale), h = (int) (imgs.get(0).getHeight() * scale);
        int rows = (imgs.size() + cols - 1) / cols, head = 40;
        BufferedImage s = new BufferedImage(cols * w + (cols + 1) * 6, head + rows * (h + 6) + 6, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = s.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(28, 30, 36));
        g.fillRect(0, 0, s.getWidth(), s.getHeight());
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.drawString(title, 10, 28);
        for (int i = 0; i < imgs.size(); i++) {
            int x = 6 + (i % cols) * (w + 6), y = head + (i / cols) * (h + 6);
            g.drawImage(imgs.get(i), x, y, w, h, null);
        }
        g.dispose();
        return s;
    }

    // ------------------------------------------------------------------ export (what LM ships)
    static final String[] EXPORT_STYLES = {"none", "ki", "melee", "strike", "evasion"};
    static final String[] ROOM_PARTS = {"training_hall", "meditation", "trophy_hall", "quarters"};
    static final int PLAN_PX = 4;                       // plan textures: pixels per block

    static State bare(String style, int tier) {
        State s = new State();
        s.style = style.equals("none") ? null : style;
        s.arenas = 0;
        s.forceTier = tier;
        return s;
    }

    static DojoKit built(Structure[] halls, Layout L, State st) {
        DojoKit k = new DojoKit(halls[st.hallTier() - 1], L, st);
        k.build();
        return k;
    }

    /** The cells where {@code b} differs from {@code a}, cut to their bounds (structure void elsewhere); {at} gets the
     *  piece's position in the plot. Null when nothing differs. */
    static Structure piece(Structure a, Structure b, int[] at) {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = -1, y1 = -1, z1 = -1;
        for (int y = 0; y < b.sy; y++) for (int z = 0; z < b.sz; z++) for (int x = 0; x < b.sx; x++)
            if (!a.get(x, y, z).equals(b.get(x, y, z))) {
                x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
                x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
            }
        if (x1 < 0) return null;
        Structure p = new Structure(x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1);
        for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            String v = b.get(x, y, z);
            if (!a.get(x, y, z).equals(v)) p.set(x - x0, y - y0, z - z0, v.equals(Structure.VOID) ? Structure.AIR : v);
        }
        at[0] = x0; at[1] = y0; at[2] = z0;
        return p;
    }

    /** The floor plan as a texture: exactly {@link #PLAN_PX} pixels per block over the foundation and the porch, so
     *  LM can cut any part's rectangle out of it (top-left = plot x fx-1, z fz-1). */
    BufferedImage planTexture() {
        Structure c = s.copy();
        c.fill(0, floorY + 2, 0, c.sx - 1, c.sy - 1, c.sz - 1, Structure.AIR);
        int by = floorY + L.balconyUp - 1;
        for (int z = L.balconyZ[0]; z <= L.balconyZ[1]; z++)
            for (int x = L.hall[0] + 1; x < L.hall[2]; x++) if (s.isBlock(fx + x, by, fz + z)) c.set(fx + x, floorY + 1, fz + z, s.get(fx + x, by, fz + z));
        int cw = L.footW + 2, cd = L.porch[1] + 4;
        Structure crop = new Structure(cw, floorY + 3, cd);
        for (int y = 0; y < crop.sy; y++) for (int z = 0; z < cd; z++) for (int x = 0; x < cw; x++)
            crop.set(x, y, z, c.get(fx - 1 + x, y, fz - 1 + z));
        BlockRender.Options o = new BlockRender.Options();
        o.width = cw * PLAN_PX; o.height = cd * PLAN_PX;
        BlockRender r = new BlockRender(crop, LIB, o);
        BlockRender.Camera cam = BlockRender.Camera.ortho(180, 90, cw / 2.0, floorY + 1, cd / 2.0, PLAN_PX);
        return noSky(r, cam);
    }

    static void exportAll(Structure[] halls, Layout L, File structDir, File texDir, File indexFile) throws Exception {
        structDir.mkdirs(); texDir.mkdirs();
        StringBuilder pieces = new StringBuilder();
        List<String> lint = new ArrayList<>();
        DojoKit any = null;
        for (int t = 1; t <= 3; t++)
            for (String style : EXPORT_STYLES) {
                String key = "t" + t + "_" + style;
                File dir = new File(structDir, key);
                dir.mkdirs();
                DojoKit base = built(halls, L, bare(style, t));
                any = base;
                darkLint(base.s, key + "/base", lint);
                base.s.save(new File(dir, "base.nbt"), true);
                int n = 0;
                State prev = bare(style, t);
                DojoKit prevK = base;
                for (int k = 1; k <= L.rings.size(); k++) {
                    State st = bare(style, t);
                    st.arenas = k;
                    DojoKit now = built(halls, L, st);
                    n += savePiece(prevK.s, now.s, dir, "arena_" + k, key, pieces);
                    prevK = now;
                }
                for (String part : State.PARTS)
                    for (int lv = 1; lv <= 3; lv++) {
                        State st = bare(style, t);
                        st.lv.put(part, lv);
                        DojoKit k = built(halls, L, st);
                        lint(base, k, part, key + "/" + part + "_" + lv, lint);
                        n += savePiece(base.s, k.s, dir, part + "_" + lv, key, pieces);
                    }
                // the plans the menus cut parts out of: the empty hall, and every part built at this tier
                ImageIO.write(base.planTexture(), "png", new File(texDir, "plan_" + key + "_empty.png"));
                State full = bare(style, t);
                full.arenas = L.rings.size();
                for (String part : State.PARTS) full.lv.put(part, t);
                DojoKit fullK = built(halls, L, full);
                darkLint(fullK.s, key + " every part at " + t, lint);
                ImageIO.write(fullK.planTexture(), "png", new File(texDir, "plan_" + key + "_full.png"));
                System.out.println("export " + key + ": base + " + n + " pieces, plans");
            }
        // close-ups: each part at each level (the hall at that tier), and each part's empty space per tier
        int pics = 0;
        for (String style : EXPORT_STYLES)
            for (int lv = 1; lv <= 3; lv++) {
                State st = bare(style, lv);
                st.arenas = Math.min(L.rings.size(), 2);
                for (String part : State.PARTS) st.lv.put(part, lv);
                DojoKit k = built(halls, L, st);
                State before = bare(style, lv);
                before.arenas = 1;
                ImageIO.write(k.closeUpTex(k.partBox("arena", before)), "png", new File(texDir, "cu_arena_" + lv + "_" + style + ".png"));
                for (String part : State.PARTS)
                    ImageIO.write(k.closeUpTex(k.partBox(part, before)), "png", new File(texDir, "cu_" + part + "_" + lv + "_" + style + ".png"));
                pics += 1 + State.PARTS.size();
            }
        for (int t = 1; t <= 3; t++) {
            State st = bare("none", t);
            st.arenas = 1;
            DojoKit k = built(halls, L, st);
            ImageIO.write(k.closeUpTex(k.partBox("arena", st)), "png", new File(texDir, "cu_arena_0_t" + t + ".png"));
            for (String part : State.PARTS)
                ImageIO.write(k.closeUpTex(k.partBox(part, st)), "png", new File(texDir, "cu_" + part + "_0_t" + t + ".png"));
            pics += 1 + State.PARTS.size();
        }
        State all = bare("ki", 3);
        all.arenas = L.rings.size();
        for (String part : State.PARTS) all.lv.put(part, 3);
        DojoKit full = built(halls, L, all);
        if (!lint.isEmpty()) {
            for (String f : lint) System.out.println("LINT FAIL " + f);
            throw new IllegalStateException(lint.size() + " export lint failure(s)");
        }
        System.out.println("export lint: every piece inside its boxes, plinth spots clear, the landing and spectate points clear, every inside floor lit");
        Files.writeString(indexFile.toPath(), any.indexJson(pieces.toString(), full.extrasJson()));
        System.out.println("export: " + pics + " close-ups, index " + indexFile);
    }

    /**
     * 4.8.4 export lint for one room or garden piece: every cell it changes (other than a rail or step that only joins a
     * neighbour) lies inside the part's boxes, so LM can clear it on a rebuild or a downgrade; a trophy hall keeps the
     * six plinth spots, the two cells above each and the plaque cells air; the Visit landing point stays clear
     * (air at the feet and head, ground under them) and nothing lands in the barrier band at the plot's edge.
     */
    static void lint(DojoKit base, DojoKit k, String part, String name, List<String> out) {
        List<int[]> boxes = k.boxes(part, true);
        int outside = 0;
        String first = null;
        for (int y = 0; y < k.s.sy; y++) for (int z = 0; z < k.s.sz; z++) for (int x = 0; x < k.s.sx; x++) {
            String a = base.s.get(x, y, z), b = k.s.get(x, y, z);
            if (a.equals(b) || Structure.name(a).equals(Structure.name(b))) continue;
            boolean in = false;
            for (int[] bx : boxes) in |= x >= bx[0] && x <= bx[3] && y >= bx[1] && y <= bx[4] && z >= bx[2] && z <= bx[5];
            if (part.equals("garden") && (x < SHELL || z < SHELL || x >= k.s.sx - SHELL || z >= k.s.sz - SHELL)) in = false;
            if (!in) { outside++; if (first == null) first = x + " " + y + " " + z + " " + b; }
        }
        if (outside > 0) out.add(name + ": " + outside + " cells outside its boxes (first " + first + ")");
        if (part.equals("trophy_hall"))
            for (int[] p : k.plinths()) {
                for (int dy = 0; dy <= 2; dy++)
                    if (!k.s.get(k.fx + p[0], p[1] + dy, k.fz + p[2]).equals(Structure.AIR)) out.add(name + ": plinth spot not air at " + (k.fx + p[0]) + " " + (p[1] + dy) + " " + (k.fz + p[2]));
                if (!k.s.get(k.fx + p[0], p[1], k.fz + p[2] - 1).equals(Structure.AIR)) out.add(name + ": plaque spot not air");
            }
        int sx = k.fx + k.L.spawn[0], sz = k.fz + k.L.spawn[1];
        if (!k.s.isAirOrVoid(sx, k.floorY, sz) || !k.s.isAirOrVoid(sx, k.floorY + 1, sz) || !k.s.isBlock(sx, k.floorY - 1, sz))
            out.add(name + ": the Visit landing point is not clear");
        // 2026-12-13: with a balcony LM also lands visitors on the spectate point (DojoWorld.afterBuild checks both)
        int px = k.fx + k.L.spectate[0], pz = k.fz + k.L.spectate[1], py = k.floorY + k.L.balconyUp;
        if (part.equals("spectator") && (!k.s.isAirOrVoid(px, py, pz) || !k.s.isAirOrVoid(px, py + 1, pz) || !k.s.isBlock(px, py - 1, pz)))
            out.add(name + ": the balcony spectate point is not clear");
    }

    /** 2026-12-13 export lint: no floor inside (BuildLint's floor rule: a standing spot under cover) at light 0, in an
     *  empty dojo and in one with every part built (BuildLint's own DARK warning counts below 8; this is the hard floor). */
    static void darkLint(Structure s, String name, List<String> out) throws Exception {
        BuildLint l = new BuildLint(s, LIB);
        int n = 0;
        String first = null;
        for (int y = 1; y < s.sy - 1; y++) for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            if (!s.isAirOrVoid(x, y, z) || s.isVoid(x, y, z) || !l.floorAt(x, y, z)) continue;
            int[] lt = l.light.lightAt(x, y, z);
            if (lt[0] < 12 && lt[1] == 0 && lt[0] == 0) { n++; if (first == null) first = x + " " + y + " " + z; }
        }
        if (n > 0) out.add(name + ": " + n + " inside floor cells at light 0 (first " + first + ")");
    }

    static int savePiece(Structure before, Structure after, File dir, String name, String key, StringBuilder index) throws Exception {
        int[] at = new int[3];
        Structure p = piece(before, after, at);
        if (p == null) return 0;
        p.save(new File(dir, name + ".nbt"), true);
        if (index.length() > 0) index.append(",\n");
        index.append(String.format(Locale.ROOT, "    \"%s/%s\": [%d, %d, %d]", key, name, at[0], at[1], at[2]));
        return 1;
    }

    BufferedImage closeUpTex(int[] box) {
        BufferedImage img = closeUp(box, null, null);
        int[] bb = alphaBounds(img);
        return img.getSubimage(bb[0], bb[1], bb[2] - bb[0] + 1, bb[3] - bb[1] + 1);
    }

    static int[] alphaBounds(BufferedImage img) {
        int x0 = img.getWidth(), y0 = img.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++)
            if ((img.getRGB(x, y) >>> 24) != 0) { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
        return x1 < 0 ? new int[]{0, 0, img.getWidth() - 1, img.getHeight() - 1} : new int[]{x0, y0, x1, y1};
    }

    static String boxJson(String name, List<int[]> list) {
        StringBuilder b = new StringBuilder("    \"" + name + "\": [");
        for (int i = 0; i < list.size(); i++) {
            int[] x = list.get(i);
            b.append(i > 0 ? ", " : "").append(String.format(Locale.ROOT, "[%d, %d, %d, %d, %d, %d]", x[0], x[1], x[2], x[3], x[4], x[5]));
        }
        return b.append("]").toString();
    }

    /** A part's boxes in plot coordinates {x0, y0, z0, x1, y1, z1}. A room's box is its ground floor up to its ceiling
     *  (the mezzanine floor: 4.8.4, LM's meditation effect reads this box); {@code withUpper} adds the box above it
     *  (the index's "&lt;room&gt;_upper": the loft, the gallery or the double-height space), which LM clears and
     *  rebuilds with the room. The garden is the plot round the foundation and the porch, as four strips. */
    List<int[]> boxes(String part, boolean withUpper) {
        List<int[]> out = new ArrayList<>();
        if (part.equals("garden")) {
            int fx1 = fx + L.footW - 1, fz1 = fz + L.porch[1] + 2;
            out.add(new int[]{0, 0, 0, s.sx - 1, s.sy - 1, fz - 1});                // north of the foundation
            out.add(new int[]{0, 0, fz1 + 1, s.sx - 1, s.sy - 1, s.sz - 1});          // south of the porch
            out.add(new int[]{0, 0, fz, fx - 1, s.sy - 1, fz1});                      // west
            out.add(new int[]{fx1 + 1, 0, fz, s.sx - 1, s.sy - 1, fz1});              // east
            return out;
        }
        if (part.startsWith("arena")) {
            State b = State.start();
            b.arenas = Integer.parseInt(part.substring(6)) - 1;
            int[] bx = partBox("arena", b);
            out.add(new int[]{fx + bx[0], 0, fz + bx[1], fx + bx[2], ceilY, fz + bx[3]});
            return out;
        }
        int[] bx = partBox(part, State.start());
        int top = part.equals("spectator") ? ceilY - 1 : mezzY();
        out.add(new int[]{fx + bx[0], floorY - 1, fz + bx[1], fx + bx[2], top, fz + bx[3]});
        if (withUpper && !part.equals("spectator")) out.add(upperBox(part));
        return out;
    }

    int[] upperBox(String room) {
        int[] bx = partBox(room, State.start());
        return new int[]{fx + bx[0], mezzY() + 1, fz + bx[1], fx + bx[2], ceilY - 1, fz + bx[3]};
    }

    /** Everything LM places and positions from, in plot coordinates (x, y, z inside the plot structure). */
    /** 4.8.4 index keys from a fully built dojo: the hall version, the trophy plinths (LM's trophies agent reads them),
     *  the viewpoints and the checks the test rig reads back in game. */
    String extrasJson() {
        StringBuilder b = new StringBuilder();
        b.append("  \"hallVersion\": ").append(HALL_VERSION).append(",\n");
        b.append("  \"mezzanineY\": ").append(mezzY()).append(",\n");
        StringBuilder pl = new StringBuilder(), pq = new StringBuilder();
        for (int[] p : plinths()) {
            pl.append(pl.length() > 0 ? ", " : "").append(String.format(Locale.ROOT, "[%d, %d, %d]", fx + p[0], p[1], fz + p[2]));
            pq.append(pq.length() > 0 ? ", " : "").append(String.format(Locale.ROOT, "[%d, %d, %d]", fx + p[0], p[1], fz + p[2] - 1));
        }
        b.append("  \"trophyPlinths\": [").append(pl).append("],\n");
        b.append("  \"trophyPlaques\": [").append(pq).append("],\n");
        b.append("  \"views\": {");
        int i = 0;
        for (Map.Entry<String, double[]> v : views().entrySet()) {
            double[] e = v.getValue();
            b.append(i++ > 0 ? ", " : "").append(String.format(Locale.ROOT, "\"%s\": [%.2f, %.2f, %.2f, %.2f, %.2f, %.2f]", v.getKey(),
                    e[0], e[1], e[2], e[3], e[4], e[5]));
        }
        b.append("},\n  \"checks\": [\n");
        checksJson(b, CHECKS);
        // 4.8.5 Part D: the room design's spots (a negative level: present until the part reaches -level)
        b.append("\n  ],\n  \"checks485\": [\n");
        checksJson(b, CHECKS485);
        return b.append("\n  ],\n").toString();
    }

    void checksJson(StringBuilder b, String[][] checks) {
        int i = 0;
        for (String[] c : checks) {
            int[] at = marks.get(c[0]);
            if (at == null) throw new IllegalStateException("check " + c[0] + " was never marked");
            b.append(i++ > 0 ? ",\n" : "").append(String.format(Locale.ROOT,
                    "    {\"id\": \"%s\", \"part\": \"%s\", \"level\": %s, \"block\": \"%s\", \"at\": [%d, %d, %d], \"what\": \"%s\"}",
                    c[0], c[1], c[2], c[3], at[0], at[1], at[2], c[4]));
        }
    }

    /** 4.8.4: bump when the hall's geometry changes, so LM rebuilds every dojo once (its build signature carries it).
     *  3 (4.8.5): the per-tier shell shapes and the furnished t1/t2 rooms. */
    static final int HALL_VERSION = 5;   // 4.8.16: pagoda shell + furnished rooms; each dojo rebuilds once, when its master confirms (DojoLook)

    String indexJson(String pieces, String extras) {
        int[] h = L.hall;
        StringBuilder rings = new StringBuilder(), boxes = new StringBuilder();
        State none = State.start();
        for (int k = 0; k < L.rings.size(); k++) {
            if (k > 0) rings.append(", ");
            rings.append("[").append(fx + L.rings.get(k)[0]).append(", ").append(fz + L.rings.get(k)[1]).append("]");
            State b = State.start();
            b.arenas = k;
            int[] bx = partBox("arena", b);
            boxes.append(String.format(Locale.ROOT, "    \"arena_%d\": [[%d, %d, %d, %d, %d, %d]],%n", k + 1, fx + bx[0], 0, fz + bx[1],
                    fx + bx[2], ceilY, fz + bx[3]));
        }
        for (String part : State.PARTS) {
            if (part.equals("garden")) continue;
            boxes.append(boxJson(part, boxes(part, false))).append(",\n");
            if (!part.equals("spectator")) boxes.append(boxJson(part + "_upper", List.of(upperBox(part)))).append(",\n");
        }
        boxes.append(boxJson("garden", boxes("garden", false))).append("\n");
        int balY = floorY + L.balconyUp;
        return String.format(Locale.ROOT, """
                {
                  "_comment": "LM 4.7.68 dojo plot, written by DojoKit export (tools/dmz-adaptive-difficulty/tools/fx). Plot coordinates: x, y, z inside the plot structure; LM puts the plot's floor (floorY) at its dojo floor height. 4.8.4: a room's box is its ground floor, '<room>_upper' the space above it (loft, gallery, double height); trophyPlinths are LM's six plinth cells (kept air with the cell above, the one above that and the plaque cell on their north side, trophyPlaques); views and checks are for the test rig.",
                  "size": [%d, %d, %d],
                  "floorY": %d,
                  "ceilY": %d,
                  "foundation": [%d, %d, %d, %d],
                  "ringSize": %d,
                  "rings": [%s],
                  "spawn": [%d.5, %d, %d.5, 180],
                  "spectate": [%d.5, %d, %d.5, 0],
                  "balcony": [%d, %d, %d, %d, %d, %d],
                  "hall": [%d, %d, %d, %d],
                  "planPx": %d,
                  "planOrigin": [%d, %d],
                  "planSize": [%d, %d],
                %s  "boxes": {
                %s  },
                  "pieces": {
                %s
                  }
                }
                """, s.sx, s.sy, s.sz, floorY, ceilY, fx, fz, fx + L.footW - 1, fz + L.footD - 1, L.ringSize, rings,
                fx + L.spawn[0], floorY, fz + L.spawn[1], fx + L.spectate[0], balY, fz + L.spectate[1],
                fx + L.hall[0] + 1, balY, fz + L.balconyZ[0], fx + L.hall[2] - 1, balY + 4, fz + L.balconyZ[1],
                fx + h[0], fz + h[1], fx + h[2], fz + h[3], PLAN_PX, fx - 1, fz - 1, (L.footW + 2) * PLAN_PX, (L.porch[1] + 4) * PLAN_PX,
                extras, boxes, pieces);
    }

    // ------------------------------------------------------------------ main
    /** The upgrade previews the menus use: from a new dojo, and from one that has grown. */
    static final String[][] PREVIEWS = {
        {"start", "arena", "ring2"}, {"start", "training_hall", "training1"}, {"start", "spectator", "balcony1"},
        {"start", "garden", "garden1"}, {"ki:arenas=4,all=1", "arena", "ring5"}, {"ki:arenas=4,all=1", "meditation", "meditation2"},
    };

    public static void main(String[] a) throws Exception {
        if (a.length < 5 || !(a[0].equals("make") || a[0].equals("upgrade") || a[0].equals("export"))) {
            System.out.println("usage: DojoKit make <hall_t1.nbt,hall_t2.nbt,hall_t3.nbt> <recipe.json> <outNbtDir> <outPictureDir> [-only name] [-noviews]\n"
                    + "       DojoKit upgrade <halls> <recipe.json> <state> <upgrade id> <out prefix>\n"
                    + "       DojoKit export <halls> <recipe.json> <structures dir> <textures dir> <index.json>");
            System.exit(2);
        }
        String[] hallFiles = a[1].split(",");
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[2]).toPath())).read());
        Layout L = Layout.of(recipe);
        BuildStyle.lib();
        LIB = new BlockLib(BlockLib.mods());
        Structure[] halls = new Structure[3];
        for (int t = 1; t <= 3; t++) {
            halls[t - 1] = Structure.load(new File(hallFiles[t - 1]));
            DetailKit.weather(halls[t - 1], 0.25, 68 + t);
        }
        for (int i = 3; i < a.length - 1; i++)
            if (a[i].equals("-legacy")) {
                String[] lf = a[i + 1].split(",");
                LEGACY = new Structure[lf.length];
                for (int j = 0; j < lf.length; j++) LEGACY[j] = Structure.load(new File(lf[j]));
                a = java.util.stream.Stream.concat(java.util.Arrays.stream(a, 0, i), java.util.Arrays.stream(a, i + 2, a.length)).toArray(String[]::new);
                break;
            }
        frame(halls, L.margin);
        if (a[0].equals("export")) {
            if (a.length < 6) { System.out.println("export needs <structures dir> <textures dir> <index.json>"); System.exit(2); }
            exportAll(halls, L, new File(a[3]), new File(a[4]), new File(a[5]));
            return;
        }
        if (a[0].equals("upgrade")) {
            if (a.length < 6) { System.out.println("upgrade needs <state> <upgrade id> <out prefix>"); System.exit(2); }
            for (Map.Entry<String, BufferedImage> e : upgradePictures(halls, L, State.parse(a[3]), a[4]).entrySet())
                ImageIO.write(e.getValue(), "png", new File(a[5] + "_" + e.getKey() + ".png"));
            return;
        }
        File nbtDir = new File(a[3]), picDir = new File(a[4]);
        nbtDir.mkdirs(); picDir.mkdirs();
        String only = null;
        boolean views = true;
        for (int i = 5; i < a.length; i++) {
            if (a[i].equals("-only")) only = a[++i];
            if (a[i].equals("-noviews")) views = false;
        }
        Map<String, List<BufferedImage>> byKind = new LinkedHashMap<>();
        List<String[]> builds = new ArrayList<>();
        builds.add(new String[]{"start", "start"});
        for (String style : STYLES) for (int t = 1; t <= 3; t++) builds.add(new String[]{style + "_t" + t, style + ":" + t});
        for (String[] bd : builds) {
            String name = bd[0];
            if (only != null && !only.equals(name)) continue;
            State st = bd[1].equals("start") ? State.start()
                    : State.showcase(bd[1].split(":")[0], Integer.parseInt(bd[1].split(":")[1]));
            DojoKit k = new DojoKit(halls[st.hallTier() - 1], L, st);
            k.build();
            File out = new File(nbtDir, "dojo_" + name + ".nbt");
            k.s.save(out, true);
            System.out.printf(Locale.ROOT, "%s: %dx%dx%d, floor y %d, ceiling y %d, foundation at %d %d -> %s%n", name,
                    k.s.sx, k.s.sy, k.s.sz, k.floorY, k.ceilY, k.fx, k.fz, out);
            if (!views) continue;
            for (Map.Entry<String, BufferedImage> e : k.pictures(name).entrySet()) {
                ImageIO.write(e.getValue(), "png", new File(picDir, e.getKey() + "_" + name + ".png"));
                if (!name.equals("start")) byKind.computeIfAbsent(e.getKey(), x -> new ArrayList<>()).add(e.getValue());
            }
        }
        if (views && (only == null || only.equals("garden"))) {
            // 4.8.4: the garden at each level (everything else refined, Ki Masters), from the south-east and north-west
            List<BufferedImage> gs = new ArrayList<>();
            for (int gl = 0; gl <= 3; gl++) {
                State st = State.parse("ki:arenas=4,all=2,garden=" + gl);
                DojoKit k = new DojoKit(halls[st.hallTier() - 1], L, st);
                k.build();
                BlockRender.Options o = new BlockRender.Options();
                o.width = 1100; o.height = 640;
                BlockRender r = new BlockRender(k.s, LIB, o);
                String t = gl == 0 ? "No garden (the path only)" : "Garden level " + gl;
                BufferedImage se = k.view(r, r.fitOrtho(150, 30), t + " - from the south-east");
                BufferedImage nw = k.view(r, r.fitOrtho(330, 30), t + " - from the north-west");
                ImageIO.write(se, "png", new File(picDir, "garden_" + gl + "_se.png"));
                ImageIO.write(nw, "png", new File(picDir, "garden_" + gl + "_nw.png"));
                gs.add(se); gs.add(nw);
                System.out.println("garden level " + gl);
            }
            ImageIO.write(sheet(gs, null, 2, "The garden by level (rows 0-3): from the south-east and the north-west", 0.5), "png", new File(picDir, "sheet_garden.png"));
        }
        if (views && (only == null || only.equals("upgrades")))
            for (String[] pv : PREVIEWS) {
                for (Map.Entry<String, BufferedImage> e : upgradePictures(halls, L, State.parse(pv[0]), pv[1]).entrySet())
                    ImageIO.write(e.getValue(), "png", new File(picDir, "upgrade_" + pv[2] + "_" + e.getKey() + ".png"));
                System.out.println("upgrade preview " + pv[2] + ": " + pv[1] + " from " + pv[0]);
            }
        if (only == null && views) {
            Map<String, String> titles = Map.of("plan", "Floor plans (roof off) - rows: Ki Masters, Melee, Strike Moves, Evasion; columns: basic, refined, masterwork",
                    "arena", "The hall floor from the spectator balcony - rows: styles; columns: tiers",
                    "training", "The training hall from its door - rows: styles; columns: tiers",
                    "outside", "Outside - rows: styles; columns: tiers",
                    "front", "From the path - rows: styles; columns: tiers",
                    "night", "At night - rows: styles; columns: tiers");
            for (Map.Entry<String, List<BufferedImage>> e : byKind.entrySet())
                if (titles.containsKey(e.getKey())) ImageIO.write(sheet(e.getValue(), null, 3, titles.get(e.getKey()), 0.5), "png", new File(picDir, "sheet_" + e.getKey() + ".png"));
        }
    }
}
