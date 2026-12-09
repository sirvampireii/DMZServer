package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData.Entry;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData.Release;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.7 (A): the in-game changelog, three pages on the hub screen (no screen of its own).
 *
 * <ul>
 *   <li>{@code changelog}: What's new, the releases newest first. Each release: its version, date, change count and a
 *       "client update" tag, then one gray line per change ({@code [Category] Title}). Buttons: the notes of each
 *       release on the page, Category (or the active one), Newest and Older. Filtered lists are
 *       {@code changelog:list:<category>[:<n>]} and {@code changelog:find:<words>[:<n>]} (/lm changelog search).</li>
 *   <li>{@code changelog:<version>[:<n>]}: one version's notes. The Client update / Server-side badge, then each
 *       change: its title in its system's colour, its category, its points. Newer / All releases / Older; a long
 *       release has Previous page / Next page.</li>
 *   <li>{@code changelog:categories[:<category>]}: the ten categories with their change counts, the active one
 *       marked, and Show all.</li>
 * </ul>
 *
 * <p>Opened from the More tile, {@code /lm changelog}, and the "Open the LM changelog" key (the client sends
 * {@code page:changelog} on the hub screen). Every page keeps to the 300 px height budget (the panel is
 * {@code 110 + 13 * lines + 22 * rows} px with a footer; see {@link #LIST_LINES} and {@link #NOTES_LINES}).
 */
public final class UltraChangelogScreens {
    private UltraChangelogScreens() {}

    public static final String PAGE = "changelog";
    public static final String PAGE_CATEGORIES = "changelog:categories";
    static final String LIST = "list";
    static final String FIND = "find";
    static final String CATS = "categories";
    /** 4.8.11 (Addendum 5, C2): the staff Add entry form. */
    static final String ADD = "add";
    public static final String PAGE_ADD = "changelog:add";
    static final String ACT_ADD_CAT = "changelog_add_cat";
    static final String ACT_ADD_SAVE = "changelog_add_save";
    static final String IN_VERSION = "input:cl_version";
    static final String IN_TITLE = "input:cl_title";
    static final String[] IN_POINTS = {"input:cl_point1", "input:cl_point2", "input:cl_point3"};

    /** Release lines a list page may hold (header and count lines are extra; two button rows). */
    static final int LIST_LINES = 9;
    /** Releases a list page may hold (one row of Notes buttons). */
    static final int LIST_RELEASES = 2;
    /** Change lines shown under a release in the list before "+N more in the notes". */
    static final int LIST_ENTRIES = 3;
    /** Change lines a notes page may hold (header and badge are extra; one button row): 12 lines in all. */
    static final int NOTES_LINES = 10;
    /** Longest search shown in a header or a page id. */
    static final int QUERY_MAX = 30;

    /** Hub page router: every {@code changelog} / {@code changelog:*} id lands here. */
    public static boolean handles(String page) {
        return page != null && (page.equals(PAGE) || page.startsWith(PAGE + ":"));
    }

    /** Open {@code page} (any changelog id) for {@code player}. */
    public static void open(ServerPlayer player, String page) {
        if (player == null) {
            return;
        }
        build(page, StaffAccess.isStaff(player)).send(player);
    }

    /** The page {@code page} as {@code staff} or a player sees it (pure: the boot self-test builds every page). */
    static UltraScreenSpec build(String page, boolean staff) {
        DifficultyConfig cfg = DifficultyConfig.get();
        if (cfg != null && !cfg.changelogEnabled) {
            UltraScreenSpec spec = base(PAGE);
            spec.line(UltraStyle.header("What's new"))
                    .line(UltraStyle.LABEL + "The changelog is off on this server. Ask staff if you want it back.")
                    .buttonsAfterLines();
            spec.back();
            return spec;
        }
        View v = parse(page);
        return switch (v.kind) {
            case NOTES -> notes(v.version, v.n, staff);
            case CATEGORIES -> categories(v.category);
            case ADD -> addForm(staff, null, null);
            default -> list(v.category, v.query, v.n, staff);
        };
    }

    // ------------------------------------------------------------------ page ids

    enum Kind { LIST, NOTES, CATEGORIES, ADD }

    /** What a page id asks for. */
    record View(Kind kind, String category, String query, String version, int n) {}

    static View parse(String page) {
        String p = page == null ? "" : page.trim().toLowerCase(Locale.ROOT);
        String rest = p.startsWith(PAGE + ":") ? p.substring(PAGE.length() + 1) : "";
        String[] parts = rest.isEmpty() ? new String[0] : rest.split(":");
        if (parts.length == 0) {
            return new View(Kind.LIST, null, null, null, 0);
        }
        switch (parts[0]) {
            case LIST -> {
                String cat = parts.length > 1 ? ChangelogData.categoryForSlug(parts[1]) : null;
                return new View(Kind.LIST, cat, null, null, parts.length > 2 ? num(parts[2]) : 0);
            }
            case FIND -> {
                String q = parts.length > 1 ? decode(parts[1]) : "";
                return new View(Kind.LIST, null, q.isEmpty() ? null : q, null, parts.length > 2 ? num(parts[2]) : 0);
            }
            case ADD -> {
                return new View(Kind.ADD, null, null, null, 0);
            }
            case CATS -> {
                return new View(Kind.CATEGORIES, parts.length > 1 ? ChangelogData.categoryForSlug(parts[1]) : null,
                        null, null, 0);
            }
            default -> {
                if (parts[0].matches("\\d+(\\.\\d+)+")) {
                    return new View(Kind.NOTES, null, null, parts[0], parts.length > 1 ? num(parts[1]) : 0);
                }
                return new View(Kind.LIST, null, null, null, 0);
            }
        }
    }

    private static int num(String s) {
        try {
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** The list page id: all, one category, or a search; page {@code n} (0 = the newest). */
    public static String listId(String category, String query, int n) {
        if (query != null && !query.isBlank()) {
            return PAGE + ":" + FIND + ":" + encode(query) + (n > 0 ? ":" + n : "");
        }
        if (category == null) {
            return n > 0 ? PAGE + ":" + LIST + ":all:" + n : PAGE;
        }
        return PAGE + ":" + LIST + ":" + ChangelogData.slug(category) + (n > 0 ? ":" + n : "");
    }

    /** One version's notes, page {@code n}. */
    public static String notesId(String version, int n) {
        return PAGE + ":" + version + (n > 0 ? ":" + n : "");
    }

    static String categoriesId(String category) {
        return category == null ? PAGE_CATEGORIES : PAGE_CATEGORIES + ":" + ChangelogData.slug(category);
    }

    /** Search words in a page id: lower case letters, digits and dots, words joined by {@code _}. */
    static String encode(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.]+", "_").replaceAll("^_+|_+$", "");
        return q.length() > QUERY_MAX ? q.substring(0, QUERY_MAX) : q;
    }

    static String decode(String part) {
        return part == null ? "" : part.replace('_', ' ').trim();
    }

    // ------------------------------------------------------------------ shared

    private static UltraScreenSpec base(String page) {
        return UltraScreenSpec.of("hub").fitMenu().title("What's new").page(page).activeTab(UltraHubScreens.PAGE_MORE);
    }

    private static int fit() {
        return UltraStyle.bodyTextFitPx(UltraStyle.MENU_W, -1);
    }

    /** Body lines {@code styled} takes once wrapped. */
    static int lines(String styled) {
        return Math.max(1, UltraStyle.wrapBody(styled, fit()).size());
    }

    /** Ink for a category: the per-system accent the menus already use; no accent of its own: the value ink. */
    static String ink(String category) {
        String system = switch (category == null ? "" : category) {
            case "Difficulty" -> "difficulty";
            case "Sparring" -> "spar";
            case "Dojo" -> "dojo";
            case "Prestige" -> "prestige";
            case "Character" -> "character";
            case "Rivals" -> "rival";
            case "Progression" -> "skills";
            case "Admin" -> "admin";
            default -> "";                                  // HUD & Menus, Fixes: no system accent
        };
        String accent = UltraStyle.systemAccent(system);
        return accent.isEmpty() ? UltraStyle.VALUE : accent;
    }

    /** One body line, cut to fit with {@code ...} (list rows never wrap). */
    static String oneLine(String plain) {
        int max = Math.max(8, fit() / UltraStyle.BODY_GLYPH_PX);
        return plain.length() <= max ? plain : plain.substring(0, max - 3).trim() + "...";
    }

    static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    // ------------------------------------------------------------------ What's new (the list)

    /** Lines one release takes in the list: version line, up to {@link #LIST_ENTRIES} changes, "+N more". */
    static int blockLines(Release r) {
        int n = r.entries().size();
        return 1 + Math.min(n, LIST_ENTRIES) + (n > LIST_ENTRIES ? 1 : 0);
    }

    /** The releases split into list pages: as many as fit {@code budget} lines, at least one a page. */
    static List<List<Release>> listPages(List<Release> releases, int budget) {
        List<List<Release>> pages = new ArrayList<>();
        List<Release> cur = new ArrayList<>();
        int used = 0;
        for (Release r : releases) {
            int b = blockLines(r);
            // Two releases a page at most: their Notes buttons share one row (a third would add a row past 300 px).
            if (!cur.isEmpty() && (used + b > budget || cur.size() >= LIST_RELEASES)) {
                pages.add(cur);
                cur = new ArrayList<>();
                used = 0;
            }
            cur.add(r);
            used += b;
        }
        if (!cur.isEmpty()) {
            pages.add(cur);
        }
        return pages;
    }

    static String versionLine(Release r) {
        return UltraStyle.GOLD + r.version() + UltraStyle.LABEL + " | " + r.date() + " | "
                + count(r.entries().size(), "change", "changes") + (r.clientUpdate() ? " | client update" : "");
    }

    private static UltraScreenSpec list(String category, String query, int n, boolean staff) {
        List<Release> all = ChangelogData.releases();
        List<Release> rels = query != null ? ChangelogData.search(all, query) : ChangelogData.byCategory(all, category);
        int budget = LIST_LINES - (staff ? STAFF_LINES : 0);
        List<List<Release>> pages = listPages(rels, budget);
        int page = pages.isEmpty() ? 0 : Math.min(n, pages.size() - 1);
        List<Release> shown = pages.isEmpty() ? List.of() : pages.get(page);
        UltraScreenSpec spec = base(listId(category, query, page));
        String q = query == null ? null : (query.length() > QUERY_MAX ? query.substring(0, QUERY_MAX) : query);
        // 4.8.11 (Addendum 5, C3): the header carries DUK's release count, counting the filtered releases.
        spec.line(UltraStyle.header(q != null ? "What's new - search '" + q + "'"
                : category != null ? "What's new - " + category : "What's new") + UltraStyle.LABEL + " | "
                + releaseCount(rels.size(), all.size()));
        if (rels.isEmpty()) {
            spec.line(UltraStyle.LABEL + (q != null
                    ? "Nothing matches '" + q + "'. Try one word, like dojo or spar."
                    : "No changes in " + category + " yet. Pick another category or show all."));
        }
        for (Release r : shown) {
            spec.line(versionLine(r));
            int i = 0;
            for (Entry e : r.entries()) {
                if (i++ >= LIST_ENTRIES) {
                    break;
                }
                spec.line(UltraStyle.LABEL + oneLine("[" + e.category() + "] " + e.title()));
            }
            if (r.entries().size() > LIST_ENTRIES) {
                spec.line(UltraStyle.LABEL + "+" + (r.entries().size() - LIST_ENTRIES) + " more in the notes");
            }
        }
        if (!rels.isEmpty()) {
            int first = 0;
            for (int i = 0; i < page; i++) {
                first += pages.get(i).size();
            }
            String range = shown.size() == 1 ? "Release " + (first + 1) : "Releases " + (first + 1) + "-"
                    + (first + shown.size());
            String tail = query != null || category != null
                    ? " of " + rels.size() + ", " + count(ChangelogData.count(rels, null), "matching change",
                            "matching changes") + "."
                    : " of " + rels.size() + ", newest first.";
            spec.line(UltraStyle.LABEL + range + tail);
        }
        spec.buttonsAfterLines();
        // Row 1: the notes of each release on this page.
        for (int i = 0; i < shown.size(); i++) {
            Release r = shown.get(i);
            String action = "page:" + notesId(r.version(), 0);
            String label = UltraStyle.plain("Notes: " + r.version());
            if (i % 2 == 0) {
                spec.buttonLeft(action, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(action, label, UltraStyle.STYLE_NORMAL).rowGap();
            }
        }
        if (shown.size() % 2 == 1) {
            spec.rowGap();
        }
        // Row 2: the filter, Newest, Older.
        if (q != null) {
            spec.button("page:" + PAGE, UltraStyle.plain("Clear search"), UltraStyle.STYLE_NORMAL,
                    UltraHubScreens.tileX(0), spec.row(), UltraHubScreens.TILE_W);
        } else {
            spec.button("page:" + categoriesId(category), UltraStyle.plain(category == null ? "Category" : category),
                    category == null ? UltraStyle.STYLE_NORMAL : UltraStyle.STYLE_CONFIRM, UltraHubScreens.tileX(0),
                    spec.row(), UltraHubScreens.TILE_W);
        }
        tile(spec, 1, page > 0 ? "page:" + listId(category, query, 0) : null, "Newest");
        tile(spec, 2, page + 1 < pages.size() ? "page:" + listId(category, query, page + 1) : null, "Older");
        spec.rowGap();
        if (staff) {
            // 4.8.11 (Addendum 5, C2): DUK's Add entry, staff only: a form that saves an override file and reloads.
            spec.buttonLeft("page:" + PAGE_ADD, UltraStyle.confirm("Add entry"), UltraStyle.STYLE_CONFIRM).rowGap();
        }
        spec.back();
        return spec;
    }

    /** Lines the staff Add entry row costs on a list page (a 22 px row against 13 px lines). */
    static final int STAFF_LINES = 2;

    /** "12 of 98 releases" (DUK's line): the releases this list shows out of every release. */
    static String releaseCount(int shown, int all) {
        return shown + " of " + all + (all == 1 ? " release" : " releases");
    }

    // ------------------------------------------------------------------ 4.8.11 (Addendum 5, C2): Add entry

    /** One staff member's form so far: version, category index, title, points. */
    record AddDraft(String version, int category, String title, List<String> points) {}

    private static final java.util.Map<java.util.UUID, AddDraft> ADD_DRAFTS = new java.util.concurrent.ConcurrentHashMap<>();

    static AddDraft addDraft(java.util.UUID id) {
        AddDraft d = id == null ? null : ADD_DRAFTS.get(id);
        return d != null ? d : new AddDraft(com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.VERSION, 0, "",
                List.of("", "", ""));
    }

    static UltraScreenSpec addForm(boolean staff, AddDraft d, String notice) {
        UltraScreenSpec spec = base(PAGE_ADD);
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        spec.line(UltraStyle.header("Add a changelog entry"));
        if (!staff) {
            spec.line(UltraStyle.LABEL + "Only staff can add changelog entries.").buttonsAfterLines();
            spec.back();
            return spec;
        }
        AddDraft dr = d != null ? d : addDraft(null);
        spec.line(UltraStyle.LABEL + "Saves to the changelog entries folder, then reloads.");
        spec.buttonsAfterLines();
        spec.textFieldRow(IN_VERSION, dr.version(), "Version, like "
                + com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.VERSION);
        spec.rowGap();
        String cat = ChangelogData.CATEGORIES.get(Math.floorMod(dr.category(), ChangelogData.CATEGORIES.size()));
        spec.buttonLeft("do:" + ACT_ADD_CAT, "Category: " + cat, UltraStyle.STYLE_NORMAL).rowGap();
        spec.textFieldRow(IN_TITLE, dr.title(), "Title, what changed in a few words");
        spec.rowGap();
        for (int i = 0; i < IN_POINTS.length; i++) {
            spec.textFieldRow(IN_POINTS[i], i < dr.points().size() ? dr.points().get(i) : "", "Point " + (i + 1)
                    + (i == 0 ? ", what players notice" : " (optional)"));
            spec.rowGap();
        }
        spec.buttonLeft("do:" + ACT_ADD_SAVE, UltraStyle.confirm("Save entry"), UltraStyle.STYLE_CONFIRM).rowGap();
        String[] fields = new String[2 + IN_POINTS.length];
        fields[0] = IN_VERSION;
        fields[1] = IN_TITLE;
        System.arraycopy(IN_POINTS, 0, fields, 2, IN_POINTS.length);
        spec.bindInputsToButtons(fields);
        spec.back();
        return spec;
    }

    static String typed(com.google.gson.JsonObject args, String field, String keep) {
        if (args != null) {
            for (String k : new String[] {"@hub:" + field, field}) {
                if (args.has(k) && args.get(k).isJsonPrimitive()) {
                    return args.get(k).getAsString().trim();
                }
            }
        }
        return keep;
    }

    /** The Add entry form's buttons. True when {@code action} was one of them. */
    public static boolean handle(ServerPlayer player, String action, com.google.gson.JsonObject args) {
        if (player == null || !(ACT_ADD_CAT.equals(action) || ACT_ADD_SAVE.equals(action))) {
            return false;
        }
        boolean staff = StaffAccess.isStaff(player);
        if (!staff) {
            addForm(false, null, null).send(player);
            return true;
        }
        java.util.UUID id = player.m_20148_();
        AddDraft d = addDraft(id);
        List<String> pts = new ArrayList<>();
        for (int i = 0; i < IN_POINTS.length; i++) {
            pts.add(typed(args, IN_POINTS[i], i < d.points().size() ? d.points().get(i) : ""));
        }
        d = new AddDraft(typed(args, IN_VERSION, d.version()), d.category(), typed(args, IN_TITLE, d.title()), pts);
        if (ACT_ADD_CAT.equals(action)) {
            d = new AddDraft(d.version(), Math.floorMod(d.category() + 1, ChangelogData.CATEGORIES.size()), d.title(),
                    d.points());
            ADD_DRAFTS.put(id, d);
            addForm(true, d, null).send(player);
            return true;
        }
        String[] why = new String[1];
        String saved = ChangelogData.addStaffEntry(d.version(),
                ChangelogData.CATEGORIES.get(Math.floorMod(d.category(), ChangelogData.CATEGORIES.size())), d.title(),
                d.points(), why);
        if (saved == null) {
            ADD_DRAFTS.put(id, d);
            addForm(true, d, why[0]).send(player);
            return true;
        }
        ADD_DRAFTS.remove(id);
        UltraScreenSpec notes = build(notesId(d.version(), 0), true);
        notes.notice("Saved. The entry is in " + d.version() + "'s notes now.");
        notes.send(player);
        return true;
    }

    /** A three-column cell; {@code action} null: the same label, dim and inert. */
    private static void tile(UltraScreenSpec spec, int col, String action, String label) {
        if (action == null) {
            spec.button(UltraGuiActions.NO_ACTION, UltraStyle.dim(label), UltraStyle.STYLE_DIM,
                    UltraHubScreens.tileX(col), spec.row(), UltraHubScreens.TILE_W);
        } else {
            spec.button(action, UltraStyle.plain(label), UltraStyle.STYLE_NORMAL, UltraHubScreens.tileX(col),
                    spec.row(), UltraHubScreens.TILE_W);
        }
    }

    // ------------------------------------------------------------------ one version's notes

    static String titleLine(Entry e) {
        return ink(e.category()) + UltraStyle.BOLD + e.title();
    }

    static String categoryLine(Entry e, boolean staff) {
        return UltraStyle.LABEL + e.category() + (staff ? " | id " + e.id() : "");
    }

    static String pointLine(String point) {
        return UltraStyle.VALUE + "- " + point;
    }

    /** Lines one change takes on its notes page. */
    static int entryLines(Entry e, boolean staff) {
        int n = lines(titleLine(e)) + lines(categoryLine(e, staff));
        for (String p : e.points()) {
            n += lines(pointLine(p));
        }
        return n;
    }

    /** A release's changes split into notes pages of at most {@link #NOTES_LINES} lines (one change at least). */
    static List<List<Entry>> notesPages(Release r, boolean staff) {
        List<List<Entry>> pages = new ArrayList<>();
        List<Entry> cur = new ArrayList<>();
        int used = 0;
        for (Entry e : r.entries()) {
            int l = entryLines(e, staff);
            if (!cur.isEmpty() && used + l > NOTES_LINES) {
                pages.add(cur);
                cur = new ArrayList<>();
                used = 0;
            }
            cur.add(e);
            used += l;
        }
        if (!cur.isEmpty()) {
            pages.add(cur);
        }
        return pages;
    }

    private static UltraScreenSpec notes(String version, int n, boolean staff) {
        List<Release> all = ChangelogData.releases();
        int at = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).version().equals(version)) {
                at = i;
            }
        }
        if (at < 0) {
            UltraScreenSpec spec = base(PAGE + ":" + version);
            spec.line(UltraStyle.header("Version " + version))
                    .line(UltraStyle.LABEL + "There are no notes for version " + version
                            + ". Pick a release from the list.")
                    .buttonsAfterLines();
            spec.button("page:" + PAGE, UltraStyle.plain("All releases"), UltraStyle.STYLE_NORMAL).rowGap();
            spec.back();
            return spec;
        }
        Release r = all.get(at);
        List<List<Entry>> pages = notesPages(r, staff);
        int page = Math.min(n, pages.size() - 1);
        UltraScreenSpec spec = base(notesId(r.version(), page));
        spec.line(UltraStyle.header("Version " + r.version() + " | " + r.date()
                + (pages.size() > 1 ? " | page " + (page + 1) + " of " + pages.size() : "")));
        spec.line(r.clientUpdate()
                ? UltraStyle.GREEN + "Client update" + UltraStyle.LABEL + " - players needed the new mod version."
                : UltraStyle.AQUA + "Server-side" + UltraStyle.LABEL + " - nothing to download.");
        for (Entry e : pages.get(page)) {
            spec.line(titleLine(e));
            spec.line(categoryLine(e, staff));
            for (String p : e.points()) {
                spec.line(pointLine(p));
            }
        }
        spec.buttonsAfterLines();
        // One row: the left and right cells step through this release's pages, then on into the newer / older
        // release; All releases in the middle.
        Release newer = at > 0 ? all.get(at - 1) : null;
        Release older = at + 1 < all.size() ? all.get(at + 1) : null;
        if (page > 0) {
            tile(spec, 0, "page:" + notesId(r.version(), page - 1), "Previous page");
        } else {
            tile(spec, 0, newer == null ? null : "page:" + notesId(newer.version(), 0),
                    newer == null ? "Newer" : "Newer: " + newer.version());
        }
        tile(spec, 1, "page:" + PAGE, "All releases");
        if (page + 1 < pages.size()) {
            tile(spec, 2, "page:" + notesId(r.version(), page + 1), "Next page");
        } else {
            tile(spec, 2, older == null ? null : "page:" + notesId(older.version(), 0),
                    older == null ? "Older" : "Older: " + older.version());
        }
        spec.rowGap();
        spec.back();
        return spec;
    }

    // ------------------------------------------------------------------ categories

    private static UltraScreenSpec categories(String active) {
        List<Release> all = ChangelogData.releases();
        UltraScreenSpec spec = base(categoriesId(active));
        spec.line(UltraStyle.header("Categories"))
                .line(UltraStyle.LABEL + "Pick one to see only its changes. Showing: "
                        + (active == null ? "all" : active) + ".")
                .buttonsAfterLines();
        List<String> cats = ChangelogData.CATEGORIES;
        for (int i = 0; i < cats.size(); i++) {
            String c = cats.get(i);
            int count = ChangelogData.count(all, c);
            String label = c + " (" + count + ")";
            boolean on = c.equals(active);
            String action = count == 0 ? UltraGuiActions.NO_ACTION : "page:" + listId(c, null, 0);
            String style = count == 0 ? UltraStyle.STYLE_DIM : on ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL;
            String face = count == 0 ? UltraStyle.dim(label) : on ? UltraStyle.confirm(label) : UltraStyle.plain(label);
            if (i % 2 == 0) {
                spec.buttonLeft(action, face, style);
            } else {
                spec.buttonRight(action, face, style).rowGap();
            }
        }
        if (cats.size() % 2 == 1) {
            spec.rowGap();
        }
        String allLabel = "Show all (" + ChangelogData.count(all, null) + ")";
        spec.button("page:" + PAGE, active == null ? UltraStyle.confirm(allLabel) : UltraStyle.plain(allLabel),
                active == null ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL).rowGap();
        spec.back();
        return spec;
    }

    // ------------------------------------------------------------------ self-test

    /** The panel height of a built page with its footer, as the LM client draws it. */
    static int height(UltraScreenSpec spec) {
        return UltraScreenSelfTest.nativePanelHeight(spec.toPacket());
    }

    /** Every page id the changelog can show right now (each list, filter, notes page and categories page). */
    public static List<String> allPageIds() {
        List<String> ids = new ArrayList<>();
        List<Release> all = ChangelogData.releases();
        for (boolean staff : new boolean[] {false, true}) {
            int budget = LIST_LINES - (staff ? STAFF_LINES : 0);
            for (int i = 0; i < listPages(all, budget).size(); i++) {
                ids.add(listId(null, null, i));
            }
            for (String c : ChangelogData.CATEGORIES) {
                for (int i = 0; i < Math.max(1, listPages(ChangelogData.byCategory(all, c), budget).size()); i++) {
                    ids.add(listId(c, null, i));
                }
            }
            for (Release r : all) {
                for (int i = 0; i < notesPages(r, staff).size(); i++) {
                    ids.add(notesId(r.version(), i));
                }
            }
        }
        ids.add(PAGE_CATEGORIES);
        for (String c : ChangelogData.CATEGORIES) {
            ids.add(categoriesId(c));
        }
        ids.add(listId(null, "dojo", 0));
        ids.add(listId(null, "nothing matches this", 0));
        ids.add(notesId("0.0.1", 0));
        ids.add(PAGE_ADD);                                  // 4.8.11 (Addendum 5, C2): the staff form
        return ids.stream().distinct().toList();
    }

    /**
     * Boot self-test: page ids round-trip; every page (player and staff) fits the 300 px budget with its footer; every
     * change fits one notes page; list rows are one line; buttons have a real action or are dim.
     */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        View a = parse(listId("HUD & Menus", null, 2));
        View b = parse(listId(null, "Dojo rooms!", 1));
        View c = parse(notesId("4.8.6", 1));
        View d = parse(categoriesId("Dojo"));
        if (a.kind() != Kind.LIST || !"HUD & Menus".equals(a.category()) || a.n() != 2
                || b.kind() != Kind.LIST || !"dojo rooms".equals(b.query()) || b.n() != 1
                || c.kind() != Kind.NOTES || !"4.8.6".equals(c.version()) || c.n() != 1
                || d.kind() != Kind.CATEGORIES || !"Dojo".equals(d.category())
                || parse(PAGE).kind() != Kind.LIST || parse(PAGE).category() != null
                || !PAGE.equals(listId(null, null, 0)) || parse("changelog:whatever").kind() != Kind.LIST) {
            bad.add("changelog pages: page ids round-trip (list, category, search, notes, categories)");
        }
        for (Release r : ChangelogData.releases()) {
            for (Entry e : r.entries()) {
                for (boolean staff : new boolean[] {false, true}) {
                    if (entryLines(e, staff) > NOTES_LINES) {
                        bad.add("changelog pages: " + e.id() + " takes " + entryLines(e, staff) + " lines (max "
                                + NOTES_LINES + "); shorten its points");
                    }
                }
            }
        }
        for (String id : allPageIds()) {
            for (boolean staff : new boolean[] {false, true}) {
                try {
                    int h = height(build(id, staff));
                    if (h > UltraScreenSelfTest.HEIGHT_BUDGET_PX) {
                        bad.add("changelog pages: hub|" + id + (staff ? " (staff)" : "") + " is " + h + " px (budget "
                                + UltraScreenSelfTest.HEIGHT_BUDGET_PX + ")");
                    }
                } catch (RuntimeException ex) {
                    bad.add("changelog pages: hub|" + id + " does not build: " + ex);
                }
            }
        }
        AdaptiveDifficultyMod.LOGGER.debug("[{}] changelog pages self-test checked {} page ids",
                AdaptiveDifficultyMod.MOD_ID, allPageIds().size());
        return bad;
    }
}
