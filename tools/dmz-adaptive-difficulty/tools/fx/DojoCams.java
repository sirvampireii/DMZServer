import java.io.File;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 2026-12-13 dojo look rework, Phase 2: the cameras of the approved Phase 1 renders (docs/dojo-visuals/pagoda_*), in
 * plot coordinates, for the in-game screenshots the test rig takes at the same angles (tools/lm-ui-probe DojoLook).
 * <pre>
 *   DojoCams &lt;halls t1,t2,t3&gt; &lt;layout.json&gt; &lt;out.txt&gt; [-legacy ...]
 * </pre>
 * Each line: the picture it matches, the hall tier, eye x y z, look-at x y z, field of view. The exterior views
 * (pagoda_front_ki_tN: BlockRender's fitted perspective from the south, which depends on the plot; d485 overlook and
 * street: the index views, fov 84) and the rooms (pagoda_int_*: Phase 1's InteriorMock cameras, written out here).
 */
public final class DojoCams {
    private DojoCams() {}

    public static void main(String[] a) throws Exception {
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
        DojoKit.frame(halls, L.margin);
        StringBuilder b = new StringBuilder();
        for (int t = 1; t <= 3; t++) {
            DojoKit k = DojoKit.built(halls, L, DojoKit.State.showcase("ki", t));
            BlockRender.Options o = new BlockRender.Options();
            o.width = 1100; o.height = 640;
            BlockRender r = new BlockRender(k.s, DojoKit.LIB, o);
            BlockRender.Camera c = r.fitPerspective(180, 10, 0);
            double ya = Math.toRadians(c.yaw), pi = Math.toRadians(c.pitch);
            double[] f = {-Math.sin(ya) * Math.cos(pi), -Math.sin(pi), Math.cos(ya) * Math.cos(pi)};
            line(b, "pagoda_front_ki_t" + t, t, new double[]{c.ex, c.ey, c.ez, c.ex + f[0] * 20, c.ey + f[1] * 20, c.ez + f[2] * 20}, c.fov);
            Map<String, double[]> v = k.views();
            line(b, "pagoda_d485_overlook_ki_t" + t, t, v.get("overlook"), 84);
            line(b, "pagoda_d485_street_ki_t" + t, t, v.get("street"), 84);
            if (t == 2) continue;
            for (Map.Entry<String, double[]> e : rooms(k).entrySet()) {
                if (t == 1 && e.getKey().endsWith("_focal")) continue;        // the focal walls were rendered at masterwork only
                double[] p = e.getValue();
                line(b, "pagoda_int_" + e.getKey() + "_ki_t" + t, t,
                        new double[]{p[0] + k.fx, p[1], p[2] + k.fz, p[3] + k.fx, p[4], p[5] + k.fz}, p[6]);
            }
        }
        Files.writeString(new File(a[2]).toPath(), b.toString());
        System.out.print(b);
    }

    static void line(StringBuilder b, String name, int t, double[] e, double fov) {
        b.append(String.format(Locale.ROOT, "%s %d %.2f %.2f %.2f %.2f %.2f %.2f %.0f%n", name, t, e[0], e[1], e[2], e[3], e[4], e[5], fov));
    }

    /** InteriorMock.cameras (Phase 1, commit 94319eed): foundation x / z, plot y, and the field of view. */
    static Map<String, double[]> rooms(DojoKit k) {
        Map<String, double[]> v = k.views(), m = new LinkedHashMap<>();
        java.util.function.BiConsumer<String, String> from = (name, key) -> {
            double[] e = v.get(key);
            m.put(name, new double[]{e[0] - k.fx, e[1], e[2] - k.fz, e[3] - k.fx, e[4], e[5] - k.fz, 84});
        };
        DojoKit.Layout L = k.L;
        from.accept("training", "training_eye");
        from.accept("meditation", "med_eye");
        from.accept("trophy", "trophy_far");
        from.accept("quarters", "quarters_eye");
        int y = k.floorY;
        int aisle = (L.rings.get(0)[1] + L.rings.get(3)[1] + 1) / 2;
        m.put("hall", new double[]{L.hall[0] + 17.5, y + 2.6, aisle + 0.5, L.hall[0] + 1, y + 3.2, aisle + 0.5, 70});
        int midX = (L.hall[0] + L.hall[2]) / 2;
        double eyeB = y + L.balconyUp + 1.62;
        m.put("rings", new double[]{midX + 3.5, eyeB + 1.3, L.balconyZ[1] + 0.4, midX + 3.5, y, (L.balconyZ[1] + L.wingZ) / 2.0 + 4, 84});
        from.accept("balcony", "balcony_eye");
        int[] med = L.rooms.get("meditation");
        m.put("garden", new double[]{med[0] - 6.5, y + 2.2, L.hall[3] + 13.5, med[1] + 2, y + 2.5, L.hall[3], 70});
        from.accept("tealoft", "tea");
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
}
