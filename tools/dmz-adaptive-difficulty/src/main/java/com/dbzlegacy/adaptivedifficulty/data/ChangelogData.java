package com.dbzlegacy.adaptivedifficulty.data;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.ConfigPaths;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraVersion;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * LM 4.8.7 (A): the in-game changelog's data. One release is one LM version; one entry is one player-visible change in
 * that release. The built-in list ships in the jar ({@value #BUILTIN}); staff override files live in
 * {@code config/legacymechanics/changelog/entries/*.json} (DUK's rule: an entry with the same id replaces the built-in
 * one, {@code "hidden": true} hides it). A bad file or entry never stops the server: it is skipped with a WARN and
 * named in {@code /lm changelog status}. {@link #reload()} reads everything again without a restart.
 *
 * <p>Anti-rot: entries ship in the same change as the behaviour they describe, next to the ship-manifest row. The build
 * audit fails when a version named in a manifest row (4.8.5 or newer) has no release here, or when an entry names a
 * version newer than {@link AdaptiveDifficultyMod#VERSION}.
 */
public final class ChangelogData {
    private ChangelogData() {}

    /** The built-in list, in the jar. */
    public static final String BUILTIN = "assets/legacymechanics/changelog/changelog.json";

    /** The ten LM systems an entry can belong to, in the order the categories page lists them. */
    public static final List<String> CATEGORIES = List.of("Difficulty", "Sparring", "Dojo", "Prestige", "Character",
            "Rivals", "Progression", "HUD & Menus", "Fixes", "Admin");

    private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+){1,3}");
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    /** One player-visible change. */
    public record Entry(String id, String version, String date, String title, String category, boolean clientUpdate,
            int order, List<String> points, boolean hidden) {}

    /** One LM version: its date, whether players needed the new mod for it, and its entries (sorted by order). */
    public record Release(String version, String date, boolean clientUpdate, List<Entry> entries) {}

    /** What the last load produced. */
    public record Loaded(List<Release> releases, int entryCount, int overrideFiles, int hiddenCount,
            List<String> errors) {}

    private static volatile Loaded loaded;

    /** The current changelog (loads it on first use). */
    public static Loaded get() {
        Loaded l = loaded;
        if (l == null) {
            synchronized (ChangelogData.class) {
                if (loaded == null) {
                    loaded = load(builtinJson(), overridesDir());
                    logLoad(loaded);
                }
                l = loaded;
            }
        }
        return l;
    }

    /** Releases newest first. */
    public static List<Release> releases() {
        return get().releases();
    }

    /** {@code /lm changelog reload}: read the built-in list and the override files again. */
    public static Loaded reload() {
        Loaded l = load(builtinJson(), overridesDir());
        synchronized (ChangelogData.class) {
            loaded = l;
        }
        logLoad(l);
        return l;
    }

    /**
     * 4.8.11 (Addendum 5, C2): the staff Add entry form. Builds one entry (today's date, a new {@code staff-} id), checks
     * it with the same rules an override file gets, writes it to {@link #overridesDir()} as its own file and reloads.
     * Returns the saved entry's id, or null with the reason in {@code why[0]} (nothing written).
     */
    public static String addStaffEntry(String version, String category, String title, List<String> points,
            String[] why) {
        Path dir = overridesDir();
        if (dir == null) {
            why[0] = "The changelog folder isn't available on this server.";
            return null;
        }
        String v = version == null || version.isBlank() ? AdaptiveDifficultyMod.VERSION : version.trim();
        String cat = category(category);
        String t = title == null ? "" : title.trim();
        List<String> pts = new ArrayList<>();
        if (points != null) {
            for (String p : points) {
                if (p != null && !p.isBlank()) {
                    pts.add(p.trim());
                }
            }
        }
        if (t.isEmpty()) {
            why[0] = "Type a title for the entry.";
            return null;
        }
        if (pts.isEmpty()) {
            why[0] = "Type at least one point under the title.";
            return null;
        }
        for (char ch : (t + String.join("", pts)).toCharArray()) {
            if (ch > 0x7F || ch == '§') {
                why[0] = "Use plain letters and punctuation only (no accents, curly quotes or colour codes).";
                return null;
            }
        }
        String id = "staff-" + v.replace('.', '-') + "-" + Long.toString(System.currentTimeMillis(), 36);
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("version", v);
        o.addProperty("date", java.time.LocalDate.now().toString());
        o.addProperty("title", t);
        o.addProperty("category", cat == null ? String.valueOf(category) : cat);
        o.addProperty("clientUpdate", false);
        o.addProperty("order", 90);
        JsonArray arr = new JsonArray();
        for (String p : pts) {
            arr.add(p);
        }
        o.add("points", arr);
        List<String> errors = new ArrayList<>();
        List<Entry> ok = parse(o.toString(), "the new entry", errors);
        if (ok.isEmpty()) {
            String e = errors.isEmpty() ? "it couldn't be read back" : errors.get(0);
            why[0] = "That entry can't be saved: " + e.replace("the new entry entry " + id + ": ", "")
                    .replace("; skipped.", ".");
            return null;
        }
        try {
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Files.writeString(dir.resolve(id + ".json"),
                    new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            why[0] = "The entry couldn't be written to the changelog folder (" + firstLine(e.getMessage()) + ").";
            return null;
        }
        reload();
        AdaptiveDifficultyMod.LOGGER.info("[{}] changelog: staff added entry {} ({} {})", AdaptiveDifficultyMod.MOD_ID,
                id, v, t);
        return id;
    }

    public static Path overridesDir() {
        try {
            return ConfigPaths.dataDir().resolve("changelog").resolve("entries");
        } catch (Throwable t) {
            return null;
        }
    }

    /** The release for {@code version} (exact dotted match), or null. */
    public static Release release(String version) {
        if (version == null) {
            return null;
        }
        for (Release r : releases()) {
            if (UltraVersion.compare(r.version(), version) == 0 && r.version().equals(version.trim())) {
                return r;
            }
        }
        return null;
    }

    /** {@code "HUD & Menus"} -> {@code hud_menus}: the category's id inside page ids. */
    public static String slug(String category) {
        if (category == null) {
            return "";
        }
        return category.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    /** The category a slug names, or null. */
    public static String categoryForSlug(String slug) {
        for (String c : CATEGORIES) {
            if (slug(c).equals(slug)) {
                return c;
            }
        }
        return null;
    }

    /** The category spelled as {@link #CATEGORIES} spells it (any case, or its slug), or null. */
    public static String category(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        for (String c : CATEGORIES) {
            if (c.equalsIgnoreCase(t)) {
                return c;
            }
        }
        return categoryForSlug(slug(t));
    }

    /** Visible entries in {@code category} (null: all). */
    public static int count(List<Release> releases, String category) {
        int n = 0;
        for (Release r : releases) {
            for (Entry e : r.entries()) {
                n += category == null || category.equals(e.category()) ? 1 : 0;
            }
        }
        return n;
    }

    /** Releases with only the entries in {@code category} (null: all); releases left empty are dropped. */
    public static List<Release> byCategory(List<Release> releases, String category) {
        if (category == null) {
            return releases;
        }
        return filter(releases, e -> category.equals(e.category()));
    }

    /** Releases with only the entries whose version, title, category, points or id contain every word of {@code text}. */
    public static List<Release> search(List<Release> releases, String text) {
        String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return releases;
        }
        String[] words = q.split("\\s+");
        return filter(releases, e -> {
            String hay = (e.version() + " " + e.title() + " " + e.category() + " " + String.join(" ", e.points()) + " "
                    + e.id()).toLowerCase(Locale.ROOT);
            for (String w : words) {
                if (!hay.contains(w)) {
                    return false;
                }
            }
            return true;
        });
    }

    private static List<Release> filter(List<Release> releases, java.util.function.Predicate<Entry> keep) {
        List<Release> out = new ArrayList<>();
        for (Release r : releases) {
            List<Entry> es = new ArrayList<>();
            for (Entry e : r.entries()) {
                if (keep.test(e)) {
                    es.add(e);
                }
            }
            if (!es.isEmpty()) {
                out.add(new Release(r.version(), r.date(), r.clientUpdate(), List.copyOf(es)));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ loading

    /** The jar's built-in JSON, or null when it cannot be read. */
    static String builtinJson() {
        try (InputStream in = ChangelogData.class.getClassLoader().getResourceAsStream(BUILTIN)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Pure load: the built-in JSON text, then every {@code *.json} in {@code dir} (sorted by file name, so the last
     * file wins a clash). Never throws.
     */
    static Loaded load(String builtin, Path dir) {
        List<String> errors = new ArrayList<>();
        Map<String, Entry> byId = new LinkedHashMap<>();
        if (builtin == null) {
            errors.add("The built-in changelog is missing from the jar (" + BUILTIN + ").");
        } else {
            for (Entry e : parse(builtin, "the built-in changelog", errors)) {
                if (byId.containsKey(e.id())) {
                    errors.add("The built-in changelog has two entries named " + e.id() + "; the second was skipped.");
                    continue;
                }
                byId.put(e.id(), e);
            }
        }
        int files = 0;
        if (dir != null && Files.isDirectory(dir)) {
            List<Path> paths = new ArrayList<>();
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                        .forEach(paths::add);
            } catch (Throwable t) {
                errors.add("Could not list " + dir + ": " + t.getMessage());
            }
            paths.sort(Comparator.comparing(p -> p.getFileName().toString()));
            for (Path p : paths) {
                files++;
                String text;
                try (Reader r = new InputStreamReader(Files.newInputStream(p), StandardCharsets.UTF_8)) {
                    StringBuilder sb = new StringBuilder();
                    char[] buf = new char[4096];
                    int n;
                    while ((n = r.read(buf)) > 0) {
                        sb.append(buf, 0, n);
                    }
                    text = sb.toString();
                } catch (Throwable t) {
                    errors.add(p.getFileName() + ": could not be read (" + t.getMessage() + ").");
                    continue;
                }
                for (Entry e : parse(text, p.getFileName().toString(), errors)) {
                    byId.put(e.id(), e);                    // same id replaces; a hidden one hides
                }
            }
        }
        int hidden = 0;
        Map<String, List<Entry>> byVersion = new LinkedHashMap<>();
        for (Entry e : byId.values()) {
            if (e.hidden()) {
                hidden++;
                continue;
            }
            byVersion.computeIfAbsent(e.version(), k -> new ArrayList<>()).add(e);
        }
        List<Release> releases = new ArrayList<>();
        int count = 0;
        for (Map.Entry<String, List<Entry>> v : byVersion.entrySet()) {
            List<Entry> es = v.getValue();
            es.sort(Comparator.comparingInt(Entry::order).thenComparing(Entry::id));
            String date = "";
            boolean client = false;
            for (Entry e : es) {
                if (e.date().compareTo(date) > 0) {
                    date = e.date();
                }
                client |= e.clientUpdate();
            }
            count += es.size();
            releases.add(new Release(v.getKey(), date, client, List.copyOf(es)));
        }
        releases.sort((a, b) -> UltraVersion.compare(b.version(), a.version()));
        return new Loaded(List.copyOf(releases), count, files, hidden, List.copyOf(errors));
    }

    /** Entries in one JSON text: {@code {"entries": [...]}}, a bare array, or one entry object. */
    static List<Entry> parse(String text, String source, List<String> errors) {
        List<Entry> out = new ArrayList<>();
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (Throwable t) {
            errors.add(source + ": not valid JSON (" + firstLine(t.getMessage()) + ").");
            return out;
        }
        JsonArray arr;
        if (root.isJsonArray()) {
            arr = root.getAsJsonArray();
        } else if (root.isJsonObject() && root.getAsJsonObject().has("entries")
                && root.getAsJsonObject().get("entries").isJsonArray()) {
            arr = root.getAsJsonObject().getAsJsonArray("entries");
        } else if (root.isJsonObject()) {
            arr = new JsonArray();
            arr.add(root);
        } else {
            errors.add(source + ": expected an entry, a list of entries or {\"entries\": [...]}.");
            return out;
        }
        int i = 0;
        for (JsonElement el : arr) {
            i++;
            String where = source + " entry " + i;
            if (!el.isJsonObject()) {
                errors.add(where + ": not an object; skipped.");
                continue;
            }
            String problem = null;
            Entry e = null;
            try {
                JsonObject o = el.getAsJsonObject();
                String id = str(o, "id");
                if (!id.isEmpty()) {
                    where = source + " entry " + id;
                }
                boolean hidden = o.has("hidden") && o.get("hidden").getAsBoolean();
                if (!ID.matcher(id).matches()) {
                    problem = "needs an \"id\" of lower-case letters, digits, - or _";
                } else if (hidden) {
                    e = new Entry(id, str(o, "version"), str(o, "date"), str(o, "title"), str(o, "category"), false, 0,
                            List.of(), true);
                } else {
                    String version = str(o, "version");
                    String date = str(o, "date");
                    String title = str(o, "title");
                    String category = category(str(o, "category"));
                    List<String> points = new ArrayList<>();
                    if (o.has("points") && o.get("points").isJsonArray()) {
                        for (JsonElement p : o.getAsJsonArray("points")) {
                            String s = p.isJsonPrimitive() ? p.getAsString().trim() : "";
                            if (!s.isEmpty()) {
                                points.add(s);
                            }
                        }
                    }
                    if (!VERSION.matcher(version).matches()) {
                        problem = "\"version\" must look like 4.8.7";
                    } else if (!DATE.matcher(date).matches()) {
                        problem = "\"date\" must look like 2026-11-30";
                    } else if (title.isEmpty()) {
                        problem = "needs a \"title\"";
                    } else if (category == null) {
                        problem = "\"category\" must be one of " + String.join(", ", CATEGORIES);
                    } else if (UltraVersion.compare(version, AdaptiveDifficultyMod.VERSION) > 0) {
                        problem = "version " + version + " is newer than this server (" + AdaptiveDifficultyMod.VERSION
                                + ")";
                    } else {
                        boolean client = o.has("clientUpdate") && o.get("clientUpdate").getAsBoolean();
                        int order = o.has("order") ? o.get("order").getAsInt() : 0;
                        e = new Entry(id, version, date, title, category, client, order, List.copyOf(points), false);
                    }
                }
            } catch (Throwable t) {
                problem = "unreadable (" + firstLine(t.getMessage()) + ")";
            }
            if (problem != null) {
                errors.add(where + ": " + problem + "; skipped.");
            } else if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    private static String str(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().trim() : "";
        } catch (Throwable t) {
            return "";
        }
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "no detail";
        }
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    private static void logLoad(Loaded l) {
        for (String err : l.errors()) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] changelog: {}", AdaptiveDifficultyMod.MOD_ID, err);
        }
        AdaptiveDifficultyMod.LOGGER.info("[{}] changelog loaded: {} releases, {} entries ({} override files, {} hidden, {} "
                        + "problems)", AdaptiveDifficultyMod.MOD_ID, l.releases().size(), l.entryCount(),
                l.overrideFiles(), l.hiddenCount(), l.errors().size());
    }

    // ------------------------------------------------------------------ self-test

    /**
     * Boot self-test: the built-in JSON parses with no problems; an override with the same id replaces the built-in
     * entry and {@code hidden} hides it; every category is one of the ten; no id twice; every version at or below
     * {@link AdaptiveDifficultyMod#VERSION}; releases sort newest first; this version has a release.
     */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        String builtin = builtinJson();
        if (builtin == null) {
            bad.add("changelog: the built-in changelog.json is missing from the jar");
            return bad;
        }
        Loaded l = load(builtin, null);
        if (!l.errors().isEmpty()) {
            bad.add("changelog: the built-in changelog has problems: " + String.join(" / ", l.errors()));
        }
        List<String> ids = new ArrayList<>();
        for (Release r : l.releases()) {
            for (Entry e : r.entries()) {
                if (ids.contains(e.id())) {
                    bad.add("changelog: entry id used twice: " + e.id());
                }
                ids.add(e.id());
                if (!CATEGORIES.contains(e.category())) {
                    bad.add("changelog: " + e.id() + " has an unknown category " + e.category());
                }
                if (UltraVersion.compare(e.version(), AdaptiveDifficultyMod.VERSION) > 0) {
                    bad.add("changelog: " + e.id() + " names " + e.version() + ", newer than " + AdaptiveDifficultyMod.VERSION);
                }
                for (char ch : (e.title() + String.join("", e.points())).toCharArray()) {
                    if (ch > 0x7F) {
                        bad.add("changelog: non-ASCII text in " + e.id());
                        break;
                    }
                }
            }
        }
        for (int i = 1; i < l.releases().size(); i++) {
            if (UltraVersion.compare(l.releases().get(i - 1).version(), l.releases().get(i).version()) <= 0) {
                bad.add("changelog: releases are not newest first");
            }
        }
        if (l.releases().isEmpty() || !AdaptiveDifficultyMod.VERSION.equals(l.releases().get(0).version())) {
            bad.add("changelog: this version (" + AdaptiveDifficultyMod.VERSION + ") has no release");
        }
        // Override rules, on an in-memory list (no files).
        String base = "{\"entries\":[{\"id\":\"a\",\"version\":\"4.8.5\",\"date\":\"2026-11-28\",\"title\":\"A\","
                + "\"category\":\"Dojo\",\"points\":[\"x\"]},{\"id\":\"b\",\"version\":\"4.8.5\",\"date\":\"2026-11-28\","
                + "\"title\":\"B\",\"category\":\"Sparring\",\"order\":2}]}";
        List<String> errs = new ArrayList<>();
        Map<String, Entry> m = new LinkedHashMap<>();
        for (Entry e : parse(base, "test", errs)) {
            m.put(e.id(), e);
        }
        for (Entry e : parse("{\"id\":\"a\",\"version\":\"4.8.5\",\"date\":\"2026-11-28\",\"title\":\"A2\","
                + "\"category\":\"hud & menus\"}", "test", errs)) {
            m.put(e.id(), e);
        }
        for (Entry e : parse("[{\"id\":\"b\",\"hidden\":true}]", "test", errs)) {
            m.put(e.id(), e);
        }
        if (!errs.isEmpty() || !"A2".equals(m.get("a").title()) || !"HUD & Menus".equals(m.get("a").category())
                || !m.get("b").hidden()) {
            bad.add("changelog: an override with the same id replaces the entry and hidden hides it " + errs);
        }
        List<String> errs2 = new ArrayList<>();
        parse("{\"id\":\"c\",\"version\":\"99.0.0\",\"date\":\"2026-11-28\",\"title\":\"C\",\"category\":\"Dojo\"}",
                "test", errs2);
        parse("{\"id\":\"d\",\"version\":\"4.8.5\",\"date\":\"2026-11-28\",\"title\":\"D\",\"category\":\"Cooking\"}",
                "test", errs2);
        parse("{not json", "test", errs2);
        if (errs2.size() != 3) {
            bad.add("changelog: a future version, an unknown category and bad JSON are each skipped with a problem "
                    + errs2);
        }
        if (!"hud_menus".equals(slug("HUD & Menus")) || !"HUD & Menus".equals(categoryForSlug("hud_menus"))
                || CATEGORIES.size() != 10) {
            bad.add("changelog: category slugs");
        }
        // Numbers in the seed copy come from the code that owns them.
        long firstHitSec = 15L;
        try {
            firstHitSec = com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem.class
                    .getField("FIRST_HIT_GRACE_PERIOD_MS").getLong(null) / 1000L;
        } catch (Throwable ignored) {
            // the constant arrives with 4.8.7 part B; until then the copy's 15 s is the brief's number
        }
        String[][] pins = {
                {"487-spar-first-hit-grace", firstHitSec + " seconds to land the first hit"},
                {"487-spar-first-hit-grace", "the "
                        + com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem.SESSION_GRACE_PERIOD_MS / 1000L
                        + "-second damage grace"},
                {"486-spar-challenge-kind-pu", "Ranked unlocks after "
                        + com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog.RANKED_GATE + " counted"},
                {"485-ff-heals", "up to " + com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.FF_SAVES + " saves"},
                {"485-war-ring-timeout", com.dbzlegacy.adaptivedifficulty.dojo.DojoWar.RING_WAIT_MS / 1000L
                        + " seconds after sign-up"},
                // 4.8.11 (Addendum 5): the dojo style teaching numbers
                {"4811-dojo-styles", Math.round(com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles.LEARN_CHANCE * 100)
                        + "% chance"},
                {"4811-dojo-styles", "up to " + com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles.PER_DAY + " a day"},
                {"4811-dojo-styles", com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles.COOLDOWN_MS / 60000L
                        + " minutes apart"}};
        for (String[] pin : pins) {
            boolean found = false;
            for (Release r : l.releases()) {
                for (Entry e : r.entries()) {
                    found |= e.id().equals(pin[0]) && (e.title() + " " + String.join(" ", e.points())).contains(pin[1]);
                }
            }
            if (!found) {
                bad.add("changelog: " + pin[0] + " no longer says '" + pin[1] + "' (the number changed in the code)");
            }
        }
        return Collections.unmodifiableList(bad);
    }
}
