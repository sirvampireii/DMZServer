package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.api.LmDojoApi;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.TaughtStyle;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles;
import com.dbzlegacy.adaptivedifficulty.dojo.DukBridge;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 (Addendum 5, A6): the Dojo styles section (Home tab): the list, one style's page and the create form. And
 * (Addendum 6, B2) the Combo Kits button's action. Every page draws the Dojo tab row and the Home section row.
 */
public final class UltraDojoStyleScreens {
    private UltraDojoStyleScreens() {}

    public static final String PAGE_LIST = "dojo_styles";
    public static final String PAGE_VIEW = "dstyle_view:";
    public static final String PAGE_NEW = "dstyle_new";
    static final String ACT_SOURCE = "dstyle_src";
    static final String ACT_BASED = "dstyle_based";
    static final String ACT_CREATE = "dstyle_create";
    public static final String ACT_KITS = "dojo_kits";
    static final String INPUT_NAME = "input:dstyle_name";
    static final String INPUT_MENTOR = "input:dstyle_mentor";
    /** Styles a list page shows (plus Create a style: five counted buttons). */
    static final int SHOWN = 4;
    /** "Combo Kits unavailable": DUK has no kit screen (yet). */
    public static final String KITS_UNAVAILABLE = "Combo Kits unavailable";

    /** The create form's choices so far. source / based: -1 = none, else an index into the learned styles. */
    record Draft(String name, int source, int based, boolean mentor, String mentorText) {}

    private static final Map<UUID, Draft> DRAFTS = new ConcurrentHashMap<>();

    static Draft draft(ServerPlayer p) {
        return DRAFTS.getOrDefault(p.m_20148_(), new Draft("", -1, -1, false, ""));
    }

    public static boolean owns(String lower) {
        String base = UltraPickHelper.pageBase(lower);
        return base.equals(PAGE_LIST) || lower.startsWith(PAGE_VIEW) || lower.equals(PAGE_NEW);
    }

    public static void open(ServerPlayer p, String raw, String notice) {
        String lower = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith(PAGE_VIEW)) {
            openView(p, raw.trim().substring(PAGE_VIEW.length()), notice);
        } else if (lower.equals(PAGE_NEW)) {
            openNew(p, notice);
        } else {
            openList(p, UltraPickHelper.pageIndex(lower), notice);
        }
    }

    static UltraScreenSpec spec(String page, String notice) {
        return UltraDojoScreens.dojoSub(page, notice);
    }

    static void finish(UltraScreenSpec spec, ServerPlayer p) {
        UltraDojoScreens.yourDojosRow(spec, p);
        UltraDojoScreens.sectionRow(spec, "page:" + PAGE_LIST, UltraDojoScreens.HOME_SECTIONS);
        spec.back();
        spec.send(p);
    }

    // ------------------------------------------------------------------ list

    static void openList(ServerPlayer p, int page, String notice) {
        UltraScreenSpec spec = spec(PAGE_LIST, notice);
        Dojo d = UltraDojoScreens.viewed(p);
        if (d == null) {
            spec.line(UltraStyle.header("Taught styles"));
            UltraDojoScreens.noDojo(spec, p, "Join a dojo to learn its styles by sparring their teachers.");
            return;
        }
        UUID me = p.m_20148_();
        boolean manage = DojoService.canManage(me, d);
        List<TaughtStyle> all = d.taughtStyles;
        int pages = Math.max(1, (all.size() + SHOWN - 1) / SHOWN);
        int pg = Math.max(0, Math.min(page, pages - 1));
        spec.line(UltraStyle.header("Taught styles - " + d.name));
        if (all.isEmpty()) {
            spec.line(UltraStyle.VALUE + "No styles here yet.");
        }
        spec.line(UltraStyle.LABEL + "Spar a style's teacher as a disciple here to learn it, one tier at a time.");
        spec.line(UltraStyle.LABEL + (manage ? "Each tier you learn goes straight into your combo moves."
                : "Each tier you learn goes straight into your combo moves. The master or an elite makes styles."));
        spec.buttonsAfterLines();
        for (int i = pg * SHOWN; i < Math.min(all.size(), (pg + 1) * SHOWN); i++) {
            TaughtStyle s = all.get(i);
            spec.buttonWide("page:" + PAGE_VIEW + s.id, listLabel(me, d, s), UltraStyle.STYLE_NORMAL, null).rowGap();
        }
        UltraDojoScreens.pager(spec, PAGE_LIST, pg, pages);
        if (manage) {
            if (d.taughtStyles.size() >= DojoStyles.MAX_PER_DOJO) {
                spec.lockedButton("Create a style - dojo full");
            } else {
                spec.buttonLeft("page:" + PAGE_NEW, UltraStyle.confirm("Create a style"), UltraStyle.STYLE_CONFIRM);
            }
            spec.rowGap();
        }
        finish(spec, p);
    }

    /** "Tiger Fist - Bob - 2 of 4 learned", "Tiger Fist - Bob - on hold". */
    static String listLabel(UUID me, Dojo d, TaughtStyle s) {
        String head = s.name + " - " + s.creatorName;
        if (!DojoStyles.teaching(d, s)) {
            return head + " - on hold";
        }
        if (s.creatorUuid.equals(me.toString())) {
            return head + " (yours)";
        }
        int have = 0;
        int total = 0;
        int learned = DojoStyles.learned(me, s);
        for (int t = 0; t < DojoStyles.TIERS.length; t++) {
            if (DojoStyles.hasTier(s, t)) {
                total++;
                if (t < learned) {
                    have++;
                }
            }
        }
        return head + " - " + have + " of " + total + " learned";
    }

    // ------------------------------------------------------------------ one style

    static void openView(ServerPlayer p, String id, String notice) {
        UltraScreenSpec spec = spec(PAGE_VIEW + id, notice);
        TaughtStyle s = DojoStyles.find(id == null ? "" : id.trim());
        Dojo d = s == null ? null : DojoStyles.dojoOfStyle(s.id);
        if (s == null || d == null) {
            spec.line(UltraStyle.header("Taught styles"))
                    .line(UltraStyle.LABEL + "That style is gone. Its dojo may have been disbanded.").buttonsAfterLines();
            finish(spec, p);
            return;
        }
        UUID me = p.m_20148_();
        long now = System.currentTimeMillis();
        boolean teaching = DojoStyles.teaching(d, s);
        spec.line(UltraStyle.header(s.name));
        spec.line(UltraStyle.labelValue("Teacher", s.creatorName + (teaching ? "" : " - on hold until they are master"
                + " or an elite again")));
        String lineage = DojoStyles.lineageText(s);
        spec.line(lineage.isEmpty() ? UltraStyle.labelValue("History", "Founded by " + s.creatorName + " in " + d.name)
                : UltraStyle.labelValue("Learned from", fitFront(lineage, 300)));
        int learned = DojoStyles.learned(me, s);
        int next = DojoStyles.nextTier(s, learned);
        boolean mine = s.creatorUuid.equals(me.toString());
        spec.line(tierText(s, 0, learned, next, mine) + UltraStyle.LABEL + " - " + tierText(s, 1, learned, next, mine));
        spec.line(tierText(s, 2, learned, next, mine) + UltraStyle.LABEL + " - " + tierText(s, 3, learned, next, mine));
        if (mine) {
            StringBuilder b = new StringBuilder();
            for (int t = 0; t < DojoStyles.TIERS.length; t++) {
                if (DojoStyles.hasTier(s, t)) {
                    b.append(b.length() == 0 ? "" : ", ").append(DojoStyles.TIER_NAMES[t]).append(' ')
                            .append(DojoStyles.studentsPast(s, t));
                }
            }
            spec.line(UltraStyle.labelValue("Students", b.toString()));
        } else if (next < 0) {
            spec.line(UltraStyle.VALUE + "You learned all of it. It's in your combo moves.");
        } else if (d == DojoStyles.discipleDojo(me) && teaching) {
            long wait = progressWait(me, s, now);
            spec.line(UltraStyle.labelValue("Today", DojoStyles.today(me, s, now) + " of " + DojoStyles.PER_DAY
                    + " steps") + (wait > 0 ? UltraStyle.LABEL + " - next chance in " + DojoService.cooldownText(wait)
                    : UltraStyle.LABEL + " - spar " + s.creatorName + " for a chance at the next tier"));
        } else if (d == DojoStyles.discipleDojo(me)) {
            spec.line(UltraStyle.LABEL + "It teaches again once " + s.creatorName + " is master or an elite again.");
        } else {
            spec.line(UltraStyle.LABEL + "Disciples of " + d.name + " learn it by sparring " + s.creatorName + ".");
        }
        spec.buttonsAfterLines();
        finish(spec, p);
    }

    /** Time left on the 10-minute wait after a learned step, else 0. */
    static long progressWait(UUID me, TaughtStyle s, long now) {
        var pr = DojoStyles.progress(me, s.id);
        if (pr == null || pr.lastLearnAt <= 0) {
            return 0;
        }
        return Math.max(0, DojoStyles.COOLDOWN_MS - (now - pr.lastLearnAt));
    }

    static String tierText(TaughtStyle s, int t, int learned, int next, boolean mine) {
        String name = DojoStyles.TIER_NAMES[t];
        if (!DojoStyles.hasTier(s, t)) {
            return UltraStyle.LABEL + name + ": none";
        }
        if (mine || t < learned) {
            return UltraStyle.labelValue(name, mine ? "yours" : "learned");
        }
        return UltraStyle.labelValue(name, t == next ? "next" : "locked");
    }

    /** {@code text} cut from the front ("... > B > C") to fit {@code px}. */
    static String fitFront(String text, int px) {
        String t = text;
        while (UltraStyle.textWidthPx(t) > px && t.contains(" > ")) {
            t = t.substring(t.indexOf(" > ") + 3);
            t = "... > " + t.replaceFirst("^\\.\\.\\. > ", "");
            if (!t.substring(6).contains(" > ")) {
                break;
            }
        }
        return t;
    }

    // ------------------------------------------------------------------ create

    static void openNew(ServerPlayer p, String notice) {
        UltraScreenSpec spec = spec(PAGE_NEW, notice);
        Dojo d = UltraDojoScreens.viewed(p);
        UUID me = p.m_20148_();
        spec.line(UltraStyle.header("Create a style"));
        if (d == null || !DojoService.canManage(me, d)) {
            spec.line(UltraStyle.LABEL + "Only the master or an elite can create a style.").buttonsAfterLines();
            finish(spec, p);
            return;
        }
        Draft dr = draft(p);
        List<TaughtStyle> learned = DojoStyles.learnedStyles(me);
        TaughtStyle source = dr.source() >= 0 && dr.source() < learned.size() ? learned.get(dr.source()) : null;
        TaughtStyle based = source != null ? source
                : dr.based() >= 0 && dr.based() < learned.size() ? learned.get(dr.based()) : null;
        spec.line(UltraStyle.LABEL + "It keeps your moves exactly as they are now.");
        if (source == null && !DukBridge.strikeBookReady()) {
            spec.line(UltraStyle.dangerLine("The combo system isn't on this server, so only a learned style can be"
                    + " copied."));
        }
        spec.buttonsAfterLines();
        // The name and Create share a row (the founding name row's layout), so the form fits 300 px.
        String create = UltraStyle.confirm("Create style");
        int btn = Math.max(UltraStyle.BTN_MIN_W, UltraStyle.textWidthPx("Create style") + UltraStyle.BTN_PAD * 2 + 4);
        int fieldW = UltraStyle.BTN_W * 2 + UltraStyle.BTN_GAP - btn - UltraStyle.BTN_GAP;
        int y = spec.row();
        spec.textField(INPUT_NAME, dr.name(), "Style name, " + DojoStyles.NAME_MIN + " to " + DojoStyles.NAME_MAX
                + " characters", UltraStyle.COL_L, y, fieldW, UltraStyle.BTN_H, DojoStyles.NAME_MAX);
        spec.buttonBound("do:" + ACT_CREATE, create, UltraStyle.STYLE_CONFIRM, UltraStyle.COL_L + fieldW
                + UltraStyle.BTN_GAP, y, btn, INPUT_NAME);
        spec.rowGap();
        spec.buttonWide("do:" + ACT_SOURCE, "From: " + (source == null ? "your current moves (tap to change)"
                : source.name + ", learned (tap to change)"), UltraStyle.STYLE_NORMAL, null).rowGap();
        if (source != null) {
            spec.lockedButton("Based on: " + source.name);
            spec.rowGap();
        } else {
            spec.buttonWide("do:" + ACT_BASED, "Based on: " + (based != null ? based.name
                    : dr.mentor() ? "a mentor style (type it below)" : "nothing (tap to change)"),
                    UltraStyle.STYLE_NORMAL, null).rowGap();
            if (dr.mentor()) {
                spec.textFieldRow(INPUT_MENTOR, dr.mentorText(), "Mentor style, like Wolf Fang Style");
                spec.rowGap();
            }
        }
        spec.bindInputsToButtons(INPUT_NAME, INPUT_MENTOR);
        finish(spec, p);
    }

    static String typed(JsonObject args, String field) {
        if (args == null) {
            return null;
        }
        for (String k : new String[] {"@dojo:" + field, field}) {
            if (args.has(k) && args.get(k).isJsonPrimitive()) {
                return args.get(k).getAsString().trim();
            }
        }
        return null;
    }

    /** The section's actions and Combo Kits. True when {@code action} was one of them. */
    public static boolean handle(ServerPlayer p, String action, String arg, JsonObject args) {
        if (p == null || action == null) {
            return false;
        }
        switch (action) {
            case ACT_KITS -> {
                openKits(p);
                return true;
            }
            case ACT_SOURCE, ACT_BASED, ACT_CREATE -> {
            }
            default -> {
                return false;
            }
        }
        UUID me = p.m_20148_();
        Draft dr = draft(p);
        String name = typed(args, INPUT_NAME);
        String mentor = typed(args, INPUT_MENTOR);
        dr = new Draft(name == null ? dr.name() : name, dr.source(), dr.based(), dr.mentor(),
                mentor == null ? dr.mentorText() : mentor);
        int n = DojoStyles.learnedStyles(me).size();
        switch (action) {
            case ACT_SOURCE -> {
                int next = dr.source() + 1 >= n ? -1 : dr.source() + 1;
                DRAFTS.put(me, new Draft(dr.name(), next, dr.based(), dr.mentor(), dr.mentorText()));
                openNew(p, n == 0 ? "You have no fully learned dojo style to copy, so it comes from your moves." : null);
            }
            case ACT_BASED -> {
                // nothing -> each learned style -> a mentor style -> nothing
                Draft nd;
                if (dr.mentor()) {
                    nd = new Draft(dr.name(), dr.source(), -1, false, dr.mentorText());
                } else if (dr.based() + 1 < n) {
                    nd = new Draft(dr.name(), dr.source(), dr.based() + 1, false, dr.mentorText());
                } else {
                    nd = new Draft(dr.name(), dr.source(), -1, true, dr.mentorText());
                }
                DRAFTS.put(me, nd);
                openNew(p, null);
            }
            default -> {
                Dojo d = UltraDojoScreens.viewed(p);
                List<TaughtStyle> learned = DojoStyles.learnedStyles(me);
                String src = dr.source() >= 0 && dr.source() < learned.size() ? learned.get(dr.source()).id : "";
                String based = src.isEmpty() && !dr.mentor() && dr.based() >= 0 && dr.based() < learned.size()
                        ? learned.get(dr.based()).id : "";
                String[] why = new String[1];
                TaughtStyle s = DojoStyles.create(p, d, dr.name(), src, based, dr.mentor() ? dr.mentorText() : "",
                        why);
                if (s == null) {
                    DRAFTS.put(me, dr);
                    openNew(p, why[0]);
                } else {
                    DRAFTS.remove(me);
                    openView(p, s.id, "Created " + s.name + ". Spar your disciples to teach it.");
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Combo Kits (Addendum 6, B2)

    /** True when the Home shows Combo Kits: DUK is loaded and the player stands in a dojo plot. */
    public static boolean showKits(ServerPlayer p) {
        return DukBridge.dukLoaded() && LmDojoApi.dojoAt(p) != null;
    }

    /** "Combo Kits (3)" once DUK answers the count, else "Combo Kits". */
    public static String kitsLabel(ServerPlayer p) {
        int n = DukBridge.kitCount(LmDojoApi.dojoAt(p));
        return n >= 0 ? "Combo Kits (" + n + ")" : "Combo Kits";
    }

    static void openKits(ServerPlayer p) {
        String id = LmDojoApi.dojoAt(p);
        if (id == null) {
            UltraDojoScreens.openDojo(p, "Stand inside a dojo to open its Combo Kits.");
            return;
        }
        if (!DukBridge.openKits(p, id)) {
            UltraDojoScreens.openDojo(p, KITS_UNAVAILABLE);
        }
    }

    /** Boot self-test: page ids route here, the kits label without DUK. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (!owns(PAGE_LIST) || !owns(PAGE_LIST + ":1") || !owns(PAGE_VIEW + "abc") || !owns(PAGE_NEW)) {
            bad.add("page ids");
        }
        if (owns("dojo_style") || owns("dojo_style_ask:x")) {
            bad.add("Style and bonus ids claimed");
        }
        return bad;
    }
}
