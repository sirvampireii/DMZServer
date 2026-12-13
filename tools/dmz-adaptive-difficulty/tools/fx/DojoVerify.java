import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 2026-12-13 dojo look rework, Phase 2: offline proof of what the rig checks in game, before the rig runs.
 * <pre>
 *   DojoVerify &lt;hall_t1.nbt,hall_t2.nbt,hall_t3.nbt&gt; &lt;recipe.json&gt; &lt;out.txt&gt; [-legacy a.nbt,b.nbt,...]
 * </pre>
 * <ol>
 *   <li><b>The index's checks</b> ("checks", "checks485"; the spots come from the fully built Ki masterwork dojo, as
 *       DojoKit export writes them) against the dojo at the states the rig's probes build (V484Hall: rooms 3, garden
 *       1-3; V485Design: a new dojo, then basic, refined and masterwork), every style: the same rule the probes use
 *       (present from the check's level, gone below it; a negative level: present until the part reaches it).</li>
 *   <li><b>Base plus pieces is the dojo.</b> LM places the base (every part at 0), then the rings one by one, then one
 *       piece per bought part (the cells that part alone changes). For each state the base with its pieces laid over
 *       must equal DojoKit's whole build, cell for cell: a part whose look depended on another part's level would
 *       differ in game from every picture.</li>
 * </ol>
 */
public final class DojoVerify {
    private DojoVerify() {}

    public static void main(String[] a) throws Exception {
        if (a.length < 3) { System.out.println("usage: DojoVerify <halls> <recipe.json> <out.txt> [-legacy a.nbt,...]"); System.exit(2); }
        Map<String, Object> recipe = ModelPreview.obj(new ModelPreview.J(Files.readString(new File(a[1]).toPath())).read());
        DojoKit.Layout L = DojoKit.Layout.of(recipe);
        BuildStyle.lib();
        DojoKit.LIB = new BlockLib(BlockLib.mods());
        Structure[] halls = new Structure[3];
        String[] hf = a[0].split(",");
        for (int t = 1; t <= 3; t++) {
            halls[t - 1] = Structure.load(new File(hf[t - 1]));
            DetailKit.weather(halls[t - 1], 0.25, 68 + t);
        }
        for (int i = 3; i < a.length - 1; i++)
            if (a[i].equals("-legacy")) {
                String[] lf = a[i + 1].split(",");
                DojoKit.LEGACY = new Structure[lf.length];
                for (int j = 0; j < lf.length; j++) DojoKit.LEGACY[j] = Structure.load(new File(lf[j]));
            }
        DojoKit.frame(halls, L.margin);

        // the spots, as the export takes them
        DojoKit.State all = DojoKit.bare("ki", 3);
        all.arenas = L.rings.size();
        for (String p : DojoKit.State.PARTS) all.lv.put(p, 3);
        Map<String, int[]> marks = DojoKit.built(halls, L, all).marks;

        StringBuilder out = new StringBuilder("DojoVerify: the rig's dojo checks offline, and base + pieces = the whole build\n");
        int bad = 0;
        // {rooms, spectator, garden, arenas}: V485Design's steps, then V484Hall's (rooms 3, garden 1-3, six rings)
        int[][] states = {{0, 0, 0, 1}, {1, 1, 1, 1}, {2, 2, 2, 4}, {3, 3, 3, 6}, {3, 3, 1, 6}, {3, 3, 2, 6}};
        for (String style : DojoKit.STYLES)
            for (int[] sv : states) {
                DojoKit.State st = new DojoKit.State();
                st.style = style;
                st.arenas = sv[3];
                for (String r : new String[]{"training_hall", "meditation", "trophy_hall", "quarters"}) st.lv.put(r, sv[0]);
                st.lv.put("spectator", sv[1]);
                st.lv.put("garden", sv[2]);
                DojoKit k = DojoKit.built(halls, L, st);
                List<String> fails = new ArrayList<>();
                check(k.s, marks, DojoKit.CHECKS, st, false, fails);
                check(k.s, marks, DojoKit.CHECKS485, st, true, fails);
                String name = String.format(Locale.ROOT, "%s rooms %d balcony %d garden %d rings %d (hall tier %d)", style, sv[0], sv[1], sv[2], sv[3], st.hallTier());
                int diff = assembly(halls, L, st, k.s, fails);
                out.append(String.format(Locale.ROOT, "  %-58s checks %s, base + pieces %s%n", name,
                        fails.stream().noneMatch(f -> !f.startsWith("ASSEMBLY")) ? "OK" : "FAIL",
                        diff == 0 ? "= the build" : diff + " cells differ"));
                for (String f : fails) out.append("      ").append(f).append('\n');
                bad += fails.size();
            }
        out.append(bad == 0 ? "RESULT: OK\n" : "RESULT: " + bad + " failure(s)\n");
        Files.writeString(new File(a[2]).toPath(), out.toString());
        System.out.print(out);
        if (bad > 0) System.exit(1);
    }

    static boolean matches(String state, String want) {
        boolean air = state.equals(Structure.AIR) || state.equals(Structure.VOID) || Structure.name(state).endsWith(":air");
        String id = Structure.name(state);
        return switch (want) {
            case "air" -> air;
            case "solid" -> !air;
            default -> want.startsWith("!") ? !id.contains(want.substring(1)) : id.contains(want);
        };
    }

    static void check(Structure s, Map<String, int[]> marks, String[][] checks, DojoKit.State st, boolean v485, List<String> fails) {
        for (String[] c : checks) {
            int[] at = marks.get(c[0]);
            if (at == null) { fails.add(c[0] + ": never marked"); continue; }
            int need = Integer.parseInt(c[2]);
            int have = c[1].equals("hall") ? 99 : st.level(c[1]);
            boolean want = v485 ? need == 0 || (need > 0 ? have >= need : have < -need) : need == 0 || have >= need;
            String block = s.get(at[0], at[1], at[2]);
            boolean present = matches(block, c[3]);
            if (present != want)
                fails.add(c[0] + (want ? " missing" : " should be gone") + " at " + at[0] + " " + at[1] + " " + at[2] + " (" + block + "; wants " + c[3] + ")");
        }
    }

    /** The base, the rings one by one, one piece per bought part, as LM lays them; cells unlike the whole build. */
    static int assembly(Structure[] halls, DojoKit.Layout L, DojoKit.State st, Structure whole, List<String> fails) {
        String style = st.style == null ? "none" : st.style;
        int t = st.hallTier();
        DojoKit.State b0 = DojoKit.bare(style, t);
        Structure base = DojoKit.built(halls, L, b0).s, cur = copy(base);
        Structure prev = base;
        for (int n = 1; n <= st.arenas; n++) {
            DojoKit.State s = DojoKit.bare(style, t);
            s.arenas = n;
            Structure now = DojoKit.built(halls, L, s).s;
            lay(cur, prev, now);
            prev = now;
        }
        for (String part : DojoKit.State.PARTS) {
            int lv = st.level(part);
            if (lv <= 0) continue;
            DojoKit.State s = DojoKit.bare(style, t);
            s.lv.put(part, lv);
            lay(cur, base, DojoKit.built(halls, L, s).s);
        }
        int n = 0;
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (int y = 0; y < whole.sy; y++) for (int z = 0; z < whole.sz; z++) for (int x = 0; x < whole.sx; x++) {
            String w = whole.get(x, y, z), c = cur.get(x, y, z);
            if (w.equals(c) || (whole.isAirOrVoid(x, y, z) && cur.isAirOrVoid(x, y, z))) continue;
            n++;
            if (kinds.size() < 6) kinds.merge(x + " " + y + " " + z + " build " + Structure.name(w) + " / placed " + Structure.name(c), 1, Integer::sum);
        }
        if (n > 0) fails.add("ASSEMBLY " + n + " cells differ, e.g. " + kinds.keySet());
        return n;
    }

    /** A piece laid over the plot: the cells where {@code after} differs from {@code before} (DojoKit.piece's rule). */
    static void lay(Structure plot, Structure before, Structure after) {
        for (int y = 0; y < after.sy; y++) for (int z = 0; z < after.sz; z++) for (int x = 0; x < after.sx; x++) {
            String a = before.get(x, y, z), b = after.get(x, y, z);
            if (!a.equals(b)) plot.set(x, y, z, b.equals(Structure.VOID) ? Structure.AIR : b);
        }
    }

    static Structure copy(Structure s) { return s.copy(); }
}
