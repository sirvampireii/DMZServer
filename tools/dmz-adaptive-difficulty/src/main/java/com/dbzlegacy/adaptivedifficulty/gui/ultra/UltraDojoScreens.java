package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLook;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.7.68 Sparring pages for dojos and the Spar Board: the Spar Board tab (posts, challenges, the ranked gate,
 * wagers, level ranges, forfeit, watching), the fight result with a rematch, and the Dojo tab (found / close /
 * reopen, Dojo Points and clout, upgrades with the layout-map preview and "Visit dojo", style and bonus, elites,
 * wars with the live bracket, the dojo leaderboard). Buttons for what the player can't do yet are dim and inert,
 * never hidden, and the page says why.
 *
 * <p>4.7.84: every page fits about 300 px of panel height (no scrolling). The Spar Board shows 4 posts a page with
 * a pager (posts aimed at you first) and posting moved to its own page; Dojo Home has 5 actions with the floor plan
 * beside the stats; one Members page (6 a page) replaces "Roster and bonds" and "Members and elites"; the dojo list
 * opens a dojo profile with "Ask to join"; the Wars tab shows a war's sign-up with its countdown.
 */
public final class UltraDojoScreens {
    private UltraDojoScreens() {}

    static final String TAB_BOARD = "sparboard";
    /** 4.7.84 (SP-2): posts a board page shows; a pager reaches the rest. 4.8.11 (C): two cards a page. */
    static final int BOARD_SHOWN = 2;
    /** 4.7.84 (SP-2): the compose page (kind, wager, range, looking for, Post). */
    static final String PAGE_POST = "board_post";

    static UltraScreenSpec base(String page, String tab, String notice) {
        UltraScreenSpec spec = UltraScreenSpec.of("spar")
                .fitMenu()
                .title("Sparring")
                .page(page)
                .activeTab(tab)
                .tabs("home|Home", "leaderboard|Leaderboard", TAB_BOARD + "|Spar Board");
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        return spec;
    }

    // 4.7.78: Dojo is its own system (screen dojo): Home | Upgrades | Wars.
    static final String DOJO = "dojo";
    static final String TAB_DOJO_HOME = "home";
    static final String TAB_UPGRADES = "dojo_upgrades";
    static final String TAB_WARS = "dojo_wars";
    static final String PAGE_SETTINGS = "dojo_settings";
    static final String PAGE_MEMBERS = "dojo_members";
    static final String PAGE_MEMBER = "dojo_member:";
    /** 4.8.8 (B2): who left the viewed dojo this season, one tap from Members. */
    static final String PAGE_PREVIOUS = "dojo_previous_members";
    /**
     * 4.8.4 (I): "Make X an elite?" with the rules. 4.8.8 (B1): opened by "Make elite" on the member page (a name tap on
     * Members always opens the member page).
     */
    static final String PAGE_PROMOTE_ASK = "dojo_promote_ask:";
    /** 4.8.4 (N1): a disciple whose own dojo is closed reopens it from here (what it costs, then the confirm). */
    static final String PAGE_REOPEN_ASK = "dojo_reopen_ask";
    /** 4.8.4: the dojo's six trophies (Part A), one tap from Home. */
    static final String PAGE_TROPHIES = "dojo_trophies";
    /**
     * 4.8.4 (I): the confirm on that page. 4.8.8 (B1): success lands on the member page, where the Make elite tap
     * happened; a refusal stays on the confirm page with the reason.
     */
    static final String ACT_PROMOTE_LIST = "dojo_promote_list";
    static final String PAGE_VIEW = "dojo_view:";
    static final String PAGE_JOIN_ASK = "dojo_join_ask:";
    /** 4.8.11: the style picker is part of Style and bonus; this old id opens that page. */
    static final String PAGE_STYLE_PICK = "dojo_style_pick";
    /** Style and bonus (4.8.11: with the style buttons on it). */
    static final String PAGE_STYLE = "dojo_style";
    static final String ACT_JOIN = "dojo_join";
    /** 4.8.11 (C): the master's answers to a waiting Ask to join (on Masters &amp; Disciples). */
    static final String ACT_JOIN_ACCEPT = "dojo_join_accept";
    static final String ACT_JOIN_DECLINE = "dojo_join_decline";
    /** 4.7.88: "Your dojos", the picker for a player in more than one dojo. */
    static final String PAGE_MINE = "dojo_mine";
    /** 4.7.88: View on "Your dojos": that dojo's Home (and every Dojo page after it) shows and acts on that dojo. */
    static final String ACT_VIEW = "dojo_switch";
    /** 4.7.84 (DJ-2): members a Members page shows. */
    /** 4.8.4 (N2, N3): 4 a page, so a full page with the pager, Recruit row and Your dojos fits 300 px. */
    static final int MEMBERS_SHOWN = 4;

    static UltraScreenSpec dojoBase(String page, String tab, String notice) {
        UltraScreenSpec spec = UltraScreenSpec.of("dojo")
                .fitMenu()
                .title("Dojo")
                .page(page)
                .activeTab(tab)
                .tabs(TAB_DOJO_HOME + "|Home", TAB_UPGRADES + "|Upgrades", TAB_WARS + "|Wars");
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        return spec;
    }

    /**
     * A page below one of the Dojo tabs. 4.8.11: it shows the Dojo tab row with its tab lit ({@link #tabOf}), so no
     * Dojo page is ever without the tabs; Back still goes where the player came from.
     */
    static UltraScreenSpec dojoSub(String page, String notice) {
        UltraScreenSpec spec = UltraScreenSpec.of("dojo").fitMenu().title("Dojo").page(page)
                .tabs(TAB_DOJO_HOME + "|Home", TAB_UPGRADES + "|Upgrades", TAB_WARS + "|Wars")
                .underTab(tabOf(page));
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        return spec;
    }

    /** 4.8.11: the Dojo tab a page sits under: Upgrades for the upgrades and style pages, Wars for the war pages. */
    static String tabOf(String page) {
        String p = page == null ? "" : page.toLowerCase(Locale.ROOT);
        if (p.startsWith("dojo_up:") || p.startsWith(PAGE_EARN)) {
            return TAB_UPGRADES;
        }
        if (p.startsWith("dojo_war") || p.startsWith("dojo_list_wars")) {
            return TAB_WARS;
        }
        return TAB_DOJO_HOME;
    }

    // ------------------------------------------------------------------ 4.8.11: section rows

    /**
     * 4.8.11: each Dojo tab's sections, as {action, label}. The tab's own page is the tab; its sections sit in one
     * row just above the footer on the tab's page and on each section's page (the open one lit), so every one of them
     * is one tap from the tab and two from anywhere in the Dojo. A label is the page's own heading.
     */
    // 4.8.11 (Addendum 5): Taught styles (Addendum 7; was "Dojo styles") is the Home tab's fourth section (four cells).
    static final String[][] HOME_SECTIONS = {{"page:dojo_members", "Members"}, {"page:dojo_trophies", "Trophies"},
            {"page:dojo_styles", "Taught styles"}, {"page:dojo_settings", "Dojo settings"}};
    // 4.8.11 (Addendum 7): the Upgrades tab has no section row; all eight tracks and How to earn points are buttons.
    static final String[][] WAR_SECTIONS = {{"page:dojo_war_pick", "Declare a war"},
            {"page:dojo_list_wars", "Dojos by war wins"}};
    /** 4.8.11: the Spar Board's sections (the board itself is the tab). */
    static final String[][] BOARD_SECTIONS = {{"page:pick_challenge", "Challenge a player"}, {"page:watch", "Watch spars"},
            {"page:result", "Last fight"}};

    /**
     * 4.8.11: the section row: one cell per section (three columns; two sections take half the row each). The open
     * section ({@code current}, its action) is lit; {@code dimmed} actions are shown dim and inert (nothing there yet).
     */
    static void sectionRow(UltraScreenSpec spec, String current, String[][] sections, String... dimmed) {
        int col = 0;
        for (String[] s : sections) {
            String action = s[0];
            String label = s[1];
            boolean lit = action.equals(current);
            boolean dim = !lit && java.util.Arrays.asList(dimmed).contains(action);
            if (sections.length == 2) {
                if (dim) {
                    if (col == 0) {
                        spec.lockedButton(label);
                    } else {
                        spec.lockedButtonRight(label);
                    }
                } else if (col == 0) {
                    spec.buttonLeft(action, lit ? UltraStyle.confirm(label) : label,
                            lit ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL);
                } else {
                    spec.buttonRight(action, lit ? UltraStyle.confirm(label) : label,
                            lit ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL);
                }
            } else if (sections.length == 4) {
                col4(spec, col, dim ? null : action, lit ? UltraStyle.confirm(label) : label,
                        lit ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL);
            } else {
                col3(spec, col, dim ? null : action, lit ? UltraStyle.confirm(label) : label,
                        lit ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL);
            }
            col++;
        }
        spec.rowGap();
    }

    /** 4.8.11: true when {@code action} is one of a section row's cells (the probe and the audit count them apart). */
    public static boolean isSection(String action) {
        String a = action == null ? "" : action.replaceFirst("^@[a-z_]+:", "");
        if (a.startsWith("page:" + PAGE_WAGER_COINS) || a.startsWith("page:" + PAGE_WAGER_POINTS)) {
            return true;                                    // the Wager page's two kinds
        }
        for (String[][] row : List.of(HOME_SECTIONS, WAR_SECTIONS, BOARD_SECTIONS)) {
            for (String[] s : row) {
                if (s[0].equals(a)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 4.7.78: the Dojo system's pages (screen {@code dojo}). Home, Upgrades and Wars are its tabs; every other dojo page
     * (style, members, wars, the dojo list, founding) opens here too. Pages this class does not own go to the Sparring
     * router, whose dojo pages (previous members, training bonds) also draw on the Dojo screen.
     */
    public static void openSystem(ServerPlayer player, String page) {
        String raw = page == null || page.isBlank() ? "main" : page.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        // 4.8.6 (E): not done, Dojo Home opens the guide's Step 1; dojo_guide always opens Step 4. No other page.
        if (SparringTutorial.openStep(player, SparringTutorial.route(lower, SparringTutorial.done(player)))) {
            return;
        }
        if (lower.equals("main")) {
            // 4.7.88: opening the Dojo system (hub tile, open:dojo) asks which dojo first when there are two.
            openDojoEntry(player);
        } else if (lower.equals(TAB_DOJO_HOME) || lower.equals("dojo") || lower.equals("dojo_home")) {
            openDojo(player, null);
        } else if (lower.equals("upgrades")) {
            openUpgrades(player, null);
        } else if (lower.equals("wars")) {
            openWars(player, null);
        } else if (lower.equals("dojo_roster")) {
            // 4.7.84 (DJ-2): "Roster and bonds" became the one Members page.
            openMembers(player, 0, null);
        } else if (!open(player, raw, null)) {
            UltraSparScreens.open(player, raw);
        }
    }

    /** A Spar Board page below the tab. 4.8.11: it shows the Sparring tab row, Spar Board lit. */
    static UltraScreenSpec sub(String page, String notice) {
        UltraScreenSpec spec = UltraScreenSpec.of("spar").fitMenu().title("Sparring").page(page)
                .tabs("home|Home", "leaderboard|Leaderboard", TAB_BOARD + "|Spar Board")
                .underTab(TAB_BOARD);
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        return spec;
    }

    /** Route a Sparring page this class owns. True when it opened one. */
    public static boolean open(ServerPlayer player, String raw, String notice) {
        String p = raw == null ? "" : raw.trim();
        String lower = p.toLowerCase(Locale.ROOT);
        String base = UltraPickHelper.pageBase(lower);
        if (base.equals(TAB_BOARD) || base.equals("board")) {
            openBoard(player, UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.startsWith(PAGE_BOARD_F)) {
            // 4.8.11 (C): the board with a filter (display only)
            openBoard(player, base.substring(PAGE_BOARD_F.length()), UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.startsWith(PAGE_CHALLENGE_POST)) {
            // 4.8.11 (C): a card's Challenge: the challenge page with that poster first (the same draft and rules)
            try {
                CHALLENGE_FOCUS.put(player.m_20148_(), UUID.fromString(p.substring(PAGE_CHALLENGE_POST.length()).trim()));
            } catch (IllegalArgumentException ignored) {
                CHALLENGE_FOCUS.remove(player.m_20148_());
            }
            openChallengePick(player, 0, notice);
        } else if (lower.equals(PAGE_POST)) {
            openBoardPost(player, notice);
        } else if (lower.equals("result")) {
            openResult(player, notice);
        } else if (lower.equals(PAGE_WAGER) || wagerOrigin(lower, PAGE_WAGER) != null) {
            openWager(player, wagerOrigin(lower, PAGE_WAGER), notice);
        } else if (lower.equals(PAGE_WAGER_COINS) || wagerOrigin(lower, PAGE_WAGER_COINS) != null) {
            openWagerAmounts(player, "COINS", wagerOrigin(lower, PAGE_WAGER_COINS), notice);
        } else if (lower.equals(PAGE_WAGER_POINTS) || wagerOrigin(lower, PAGE_WAGER_POINTS) != null) {
            openWagerAmounts(player, "POINTS", wagerOrigin(lower, PAGE_WAGER_POINTS), notice);
        } else if (lower.startsWith(PAGE_ACCEPT)) {
            openAcceptAsk(player, p.substring(PAGE_ACCEPT.length()), notice);
        } else if (lower.startsWith("pick_challenge")) {
            if (lower.equals(CHALLENGE_ORIGIN)) {
                CHALLENGE_FOCUS.remove(player.m_20148_());          // Challenge a player: no poster first
            }
            openChallengePick(player, UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.equals("watch")) {
            openWatch(player, notice);
        } else if (lower.equals("dojo") || lower.equals("dojo_home")) {
            openDojo(player, notice);
        } else if (lower.equals(PAGE_MINE)) {
            openYourDojos(player, notice);
        } else if (DojoFounding.owns(lower)) {
            DojoFounding.open(player, raw, notice);
        } else if (UltraDojoStyleScreens.owns(lower)) {
            UltraDojoStyleScreens.open(player, p, notice);      // 4.8.11 (Addendum 5): Dojo styles
        } else if (lower.equals(PAGE_SETTINGS)) {
            openSettings(player, notice);
        } else if (lower.equals(PAGE_EARN)) {
            openEarn(player, notice);
        } else if (lower.equals("dojo_upgrades")) {
            openUpgrades(player, notice);
        } else if (lower.startsWith("dojo_up:")) {
            openUpgrade(player, p.substring("dojo_up:".length()), notice);
        } else if (base.equals(PAGE_STYLE) || lower.equals(PAGE_STYLE_PICK)) {
            // 4.8.11: the old style picker id opens Style and bonus (the styles are on it).
            openStyle(player, UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.startsWith("dojo_style_ask:")) {
            openStyleAsk(player, p.substring("dojo_style_ask:".length()), notice);
        } else if (lower.startsWith("dojo_bonus_ask:")) {
            openBonusAsk(player, p.substring("dojo_bonus_ask:".length()));
        } else if (base.equals(PAGE_MEMBERS) || lower.equals("dojo_elites") || lower.equals("dojo_roster")) {
            // 4.7.84 (DJ-2): one Members page; the old elites and roster page ids open it too.
            openMembers(player, UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.startsWith(PAGE_PREVIOUS)) {
            // 4.8.8 (B2): Previous members of the dojo the Dojo pages show; the old _own / _joined ids open it too.
            openPreviousMembers(player, notice);
        } else if (lower.startsWith(PAGE_MEMBERS + "_") || lower.equals("roster")) {
            // 4.8.8 (B2): the old "Dojo members" toggle page (dojo_members_own / _joined) and the bare roster id are
            // gone; their links open the one Members page.
            openMembers(player, 0, notice);
        } else if (lower.startsWith(PAGE_PROMOTE_ASK)) {
            openPromoteAsk(player, p.substring(PAGE_PROMOTE_ASK.length()), notice);
        } else if (lower.startsWith(PAGE_MEMBER)) {
            openMember(player, p.substring(PAGE_MEMBER.length()), notice);
        } else if (lower.equals("dojo_wars") || lower.equals("wars") || lower.equals("dojo_war")) {
            openWars(player, notice);
        } else if (lower.startsWith("dojo_war_pick")) {
            openWarPick(player, UltraPickHelper.pageIndex(lower), notice);
        } else if (lower.startsWith("dojo_war_fmt:")) {
            openWarFormat(player, p.substring("dojo_war_fmt:".length()), notice);
        } else if (lower.startsWith("dojo_war_view:")) {
            openWarView(player, p.substring("dojo_war_view:".length()), notice);
        } else if (lower.startsWith(PAGE_VIEW)) {
            openDojoView(player, p.substring(PAGE_VIEW.length()), notice);
        } else if (lower.startsWith(PAGE_JOIN_ASK)) {
            openJoinAsk(player, p.substring(PAGE_JOIN_ASK.length()), notice);
        } else if (lower.startsWith("dojo_list_wars")) {
            openList(player, UltraPickHelper.pageIndex(lower), notice, true);
        } else if (lower.startsWith("dojo_list")) {
            openList(player, UltraPickHelper.pageIndex(lower), notice, false);
        } else if (lower.startsWith("dojo_top_") || lower.equals("dojo_rank") || lower.equals("dojo_rankings")
                || lower.equals("dojo_hof") || lower.equals("chosen") || lower.equals("hall_of_chosen")
                || lower.equals("dojo_war_hof")) {
            // 4.7.77: the pre-4.7.68 boards (reputation, war wins, Hall of Chosen) read data the current dojos no
            // longer update; their links open the live leaderboard instead.
            openList(player, 0, notice, lower.equals("dojo_top_wars"));
        } else if (lower.equals(PAGE_TROPHIES)) {
            openTrophies(player, notice);
        } else if (lower.equals(PAGE_REOPEN_ASK)) {
            openReopenAsk(player, notice);
        } else if (lower.equals("dojo_close")) {
            openCloseConfirm(player);
        } else if (lower.equals(DojoLook.PAGE)) {
            openNewLook(player, notice);
        } else {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ Spar Board

    /** 4.7.84 (P2-1c): the in-fight line, the same rule the wager pages state. */
    static final String FORFEIT_LINE = "Forfeiting hands the win and any wager to your opponent.";
    /** 4.7.84 (P2-1c): when stakes come back. */
    static final String REFUND_LINE = "Stakes come back only on a disconnect, a dead-even draw or a server restart.";

    static void openBoard(ServerPlayer player, String notice) {
        openBoard(player, 0, notice);
    }

    /**
     * 4.7.84 (SP-2): the board is the listings. Your post (one line), the ranked progress, 4 posts a page (posts aimed
     * at you first, then the ones you can accept), their Accept buttons in the same order, a pager, then Post a spar,
     * Challenge a player, Watch spars and Last fight.
     */
    static void openBoard(ServerPlayer player, int page, String notice) {
        openBoard(player, FILTERS[0], page, notice);
    }

    /** 4.8.11 (C): the board's filter page ({@code sparboard_f:ranked}, {@code sparboard_f:ranked:1}). */
    static final String PAGE_BOARD_F = "sparboard_f:";
    /** 4.8.11 (C): the board filters, in the order Show: cycles them. Display only: no post, draft or rule changes. */
    static final String[] FILTERS = {"all", "friendly", "ranked", "wagered", "nowager"};

    static String filterLabel(String f) {
        return switch (f) {
            case "friendly" -> "Friendly";
            case "ranked" -> "Ranked";
            case "wagered" -> "Wagered";
            case "nowager" -> "No wager";
            default -> "All";
        };
    }

    /** 4.8.11 (Addendum 7): the filter after {@code f}, the one Show: opens. */
    static String nextFilter(String f) {
        return FILTERS[(java.util.Arrays.asList(FILTERS).indexOf(f) + 1) % FILTERS.length];
    }

    /** 4.8.11 (Addendum 7): the Show button's label names the next filter (what a tap shows), not the current one. */
    static String showLabel(String current) {
        return "Show: " + filterLabel(nextFilter(current));
    }

    /** 4.8.11 (Addendum 7): the one Practice spar button, the Spar Board's middle cell ({action, label}). */
    static final String[] BOARD_PRACTICE = {"page:" + PracticeSparScreen.PAGE, "Practice spar"};

    static boolean shows(String f, BoardSpar.Post p) {
        boolean wagered = p.wager() > 0L && p.wagerKind() != null && !p.wagerKind().isBlank();
        return switch (f) {
            case "friendly" -> !p.ranked();
            case "ranked" -> p.ranked();
            case "wagered" -> wagered;
            case "nowager" -> !wagered;
            default -> true;
        };
    }

    /** The page id of the board with filter {@code f} at page {@code pg}. */
    static String boardPage(String f, int pg) {
        return "all".equals(f) ? UltraPickHelper.pageArg(TAB_BOARD, pg) : UltraPickHelper.pageArg(PAGE_BOARD_F + f, pg);
    }

    /**
     * 4.8.11 (C): the Spar Board is the place to find a fight. Every open post is a card (who, level, their dojo and
     * its style; kind, wager, range, wants), two a page, each with its own Accept (the two accept paths as before) and
     * Challenge (the challenge page with that poster first). A player without a dojo sees the same cards with Ask to
     * join on the poster's dojo. Below: Post a spar (or Take my post down) and Practice spar, the view row (Previous,
     * Show: the filter, Next), then the board's sections.
     */
    static void openBoard(ServerPlayer player, String filter, int page, String notice) {
        UUID me = player.m_20148_();
        Dojo mine = DojoService.dojoOf(player);
        BoardSpar.Bout bout = BoardSpar.boutOf(me);
        if (bout != null) {
            UltraScreenSpec spec = base(TAB_BOARD, TAB_BOARD, notice);
            String opp = me.equals(bout.a) ? bout.nameB : bout.nameA;
            Dojo host = DojoService.byMaster(bout.host);
            spec.line(UltraStyle.header("You're fighting"))
                    .line(UltraStyle.labelValue("Opponent", opp))
                    .line(UltraStyle.labelValue("Where", (host == null ? "a dojo" : host.name) + ", ring "
                            + (bout.arena + 1)))
                    .line(UltraStyle.labelValue("Time left", BoardSpar.clock(DojoCatalog.BOUT_TIMEOUT_MS
                            - (System.currentTimeMillis() - bout.startAt))))
                    .line(UltraStyle.LABEL + FORFEIT_LINE)
                    .buttonsAfterLines();
            spec.button("do:" + BoardSpar.ACT_FORFEIT, UltraStyle.danger("Forfeit this spar"), UltraStyle.STYLE_DANGER)
                    .rowGap();
            spec.back();
            spec.send(player);
            return;
        }
        String f = java.util.Arrays.asList(FILTERS).contains(filter) ? filter : FILTERS[0];
        int unranked = BoardSpar.unranked(me);
        boolean unlocked = BoardSpar.rankedUnlocked(me);
        BoardSpar.Post mineUp = BoardSpar.postOf(me);
        List<BoardSpar.Post> posts = BoardSpar.board(player);
        posts.removeIf(p -> p.poster().equals(me) || !shows(f, p));
        // 4.8.11 (Addendum 7): two cards a page with the divider between them when they fit the board's body lines (the
        // heading, the ranked-gate line, two two-line cards and the divider); otherwise one card a page (a ranked card
        // whose TP preview needs a third line, or the gate line showing).
        boolean gateLine = mine != null && mineUp == null && !unlocked;
        int per = BOARD_SHOWN;
        if (1 + (gateLine ? 1 : 0) + 2 * 2 + 1 > BOARD_BODY_LINES
                || posts.stream().anyMatch(p -> p.ranked() && postCard(0, p, me, player).size() > 2)) {
            per = 1;
        }
        int pages = UltraPickHelper.pageCount(posts.size(), per);
        int pg = UltraPickHelper.clampPage(page, pages);
        UltraScreenSpec spec = base(boardPage(f, pg), TAB_BOARD, notice);
        List<BoardSpar.Post> shown = UltraPickHelper.pageSlice(posts, per, pg);
        // 4.8.11 (C): the heading carries the one status line (no dojo, your post, or the ranked gate), so two cards,
        // their buttons and the board's rows fit 300 px.
        String heading = "On the board (" + posts.size() + ")" + ("all".equals(f) ? "" : ", " + filterLabel(f).toLowerCase(
                Locale.ROOT)) + (pages > 1 ? ", page " + (pg + 1) + " of " + pages : "");
        String status = null;
        if (mine == null) {
            status = "join a dojo to spar";
        } else if (mineUp != null) {
            status = "your post: " + BoardSpar.clock(BoardSpar.POST_MS - (System.currentTimeMillis() - mineUp.at()))
                    + " left";
        } else if (!unlocked) {
            status = "Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars: "
                    + unranked + " done, " + (DojoCatalog.RANKED_GATE - unranked) + " to go.";
        }
        if (status != null && status.startsWith("Ranked")) {
            spec.line(UltraStyle.header(heading)).line(UltraStyle.LABEL + status);
        } else {
            spec.line(UltraStyle.header(heading) + (status == null ? "" : UltraStyle.LABEL + " - " + status));
        }
        if (posts.isEmpty()) {
            spec.line(UltraStyle.LABEL + ("all".equals(f) ? "Nobody is looking for a spar right now. Post your own, or"
                    + " challenge someone directly." : "No " + filterLabel(f).toLowerCase(Locale.ROOT) + " posts right"
                    + " now. Tap Show to see the others."));
        }
        int n = pg * per;
        for (BoardSpar.Post p : shown) {
            if (n > pg * per) {
                spec.line(UltraStyle.LABEL + CARD_DIVIDER);      // 4.8.11 (Addendum 7): the cards are divided
            }
            for (String l : postCard(++n, p, me, player)) {
                spec.line(l);
            }
        }
        spec.buttonsAfterLines();
        n = pg * per;
        for (BoardSpar.Post p : shown) {
            n++;
            if (mine == null) {
                // No dojo yet: the poster's dojo is the way in. Ask to join opens the join ask (the same request).
                Dojo theirs = DojoService.dojoOf(p.poster());
                String why = theirs == null ? "no dojo" : DojoService.joinProblem(player, theirs, true);
                String label = fitHalf("Ask to join " + (theirs == null ? "" : theirs.name), "Ask to join " + n + ".");
                if (why == null) {
                    spec.buttonLeft("page:" + PAGE_JOIN_ASK + theirs.masterUuid, UltraStyle.confirm(label),
                            UltraStyle.STYLE_CONFIRM);
                } else {
                    spec.lockedButton(fitHalf("Ask to join - " + why, "Ask to join " + n + "."));
                }
                spec.lockedButtonRight(fitHalf("Accept - needs a dojo", "Accept " + n + "."));
                spec.rowGap();
                continue;
            }
            String why = BoardSpar.whyNot(player, p);
            String label = fitHalf("Accept " + p.name(), "Accept " + n + ".");
            if (why != null) {
                spec.lockedButton(label);
            } else {
                // 4.7.80: a post with a wager asks first and says the stake the accepter matches.
                String act = p.wager() > 0L && p.wagerKind() != null && !p.wagerKind().isBlank()
                        ? "page:" + PAGE_ACCEPT + p.poster() : "do:" + BoardSpar.ACT_ACCEPT + ":" + p.poster();
                spec.buttonLeft(act, UltraStyle.confirm(label), UltraStyle.STYLE_CONFIRM);
            }
            spec.buttonRight("page:" + PAGE_CHALLENGE_POST + p.poster(), fitHalf("Challenge " + p.name(),
                    "Challenge " + n + "."), UltraStyle.STYLE_NORMAL).rowGap();
        }
        if (mine == null) {
            // 4.7.80: founding lives only in the Dojo section; the board links there. 4.8.11 (Addendum 7): Show: shares
            // their row (col3), so two cards and their divider fit 300 px.
            col3(spec, 0, "page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL);
            col3(spec, 1, "go:dojo|home", "Open the Dojo", UltraStyle.STYLE_NORMAL);
        } else {
            // Post a spar (or Take my post down), Practice spar (4.8.11 C: the Sparring Home page) and Show: the filter.
            if (mineUp != null) {
                col3(spec, 0, "do:" + BoardSpar.ACT_UNPOST, "Take my post down", UltraStyle.STYLE_NORMAL);
            } else {
                col3(spec, 0, "page:" + PAGE_POST, UltraStyle.confirm("Post a spar"), UltraStyle.STYLE_CONFIRM);
            }
            col3(spec, 1, BOARD_PRACTICE[0], BOARD_PRACTICE[1], UltraStyle.STYLE_NORMAL);
        }
        // Show: the next filter (4.8.11 Addendum 7: the label names what a tap shows). Previous / Next only with more
        // pages.
        String next = nextFilter(f);
        col3(spec, 2, "page:" + boardPage(next, 0), showLabel(f), UltraStyle.STYLE_NORMAL);
        spec.rowGap();
        if (pages > 1) {
            spec.buttonLeft(pg > 0 ? "page:" + boardPage(f, pg - 1) : UltraGuiActions.NO_ACTION,
                    pg > 0 ? "Previous" : UltraStyle.dim("Previous"), pg > 0 ? UltraStyle.STYLE_NORMAL : UltraStyle.STYLE_DIM);
            spec.buttonRight(pg + 1 < pages ? "page:" + boardPage(f, pg + 1) : UltraGuiActions.NO_ACTION,
                    pg + 1 < pages ? "Next" : UltraStyle.dim("Next"),
                    pg + 1 < pages ? UltraStyle.STYLE_NORMAL : UltraStyle.STYLE_DIM).rowGap();
        }
        boardSections(spec, player, null);
        spec.back();
        spec.send(player);
    }

    /** 4.8.11 (C): Challenge on a post's card: the challenge page with that poster first. */
    static final String PAGE_CHALLENGE_POST = "challenge_post:";
    /** 4.8.11 (C): the poster a card's Challenge opened the challenge page for (shown first there). */
    static final java.util.Map<UUID, UUID> CHALLENGE_FOCUS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 4.8.11 (C): a post as a card of two body lines: "1. Name Lv 12 - Dragon Hall (master Bob)" (or "master of Dragon
     * Hall") and "Ki Masters, friendly, 5 Dojo Points, +/- 25 Lv, wants TP, for you". A long first line is cut.
     */
    public static List<String> postCard(int n, BoardSpar.Post p, UUID me, ServerPlayer viewer) {
        Dojo d = DojoService.dojoOf(p.poster());
        DojoCatalog.Style st = d == null ? null : DojoCatalog.Style.of(d.style);
        String one = n + ". " + (p.name() == null ? "?" : p.name()) + " Lv "
                + BoardSpar.levelOf(p.poster(), viewer.m_20194_()) + " - " + (d == null ? "no dojo"
                : p.poster().toString().equals(d.masterUuid) ? "master of " + d.name : d.name + " (master " + d.masterName + ")");
        if (one.length() > bodyChars()) {
            one = one.substring(0, Math.max(8, bodyChars() - 2)) + "..";
        }
        String style = st == null ? (d == null ? "" : "no style, ") : st.label + ", ";
        int range = BoardSpar.levelRange(p.range());
        String stake = p.wager() > 0L && p.wagerKind() != null && !p.wagerKind().isBlank()
                ? ("POINTS".equals(p.wagerKind()) ? p.wager() + " Dojo Points"
                : com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(p.wager())) : "no wager";
        String two = "   " + style + (p.ranked() ? "ranked" : "friendly") + ", " + stake + ", " + (range <= 0 ? "any level"
                : "+/- " + range + " Lv") + ", wants " + postWant(p.want());
        boolean forMe = me.equals(p.target());
        String mark = forMe ? UltraStyle.GREEN + ", for you" : "";
        // 4.8.11 (Addendum 7): a ranked post says about what a melee hit pays the viewer against the poster (friendly
        // spars pay no TP since 4.7.68, so they have no preview). The preview takes the place of "wants" (a ranked
        // spar pays TP) on an unindented line 2 with a short range; when that line still doesn't fit one body line,
        // line 2 stays as it was and the preview is a third line (the board then shows one card a page).
        if (p.ranked()) {
            int tp = com.dbzlegacy.adaptivedifficulty.sparring.SparCombat.previewMeleeTp(viewer,
                    viewer.m_20194_().m_6846_().m_11259_(p.poster()));
            if (tp > 0) {
                String ranked = style + "ranked, " + stake + ", " + (range <= 0 ? "any Lv" : "+/- " + range + " Lv")
                        + ", " + tpPreview(tp);
                if (bodyLines(UltraStyle.LABEL + ranked + mark) <= 1) {
                    return List.of(UltraStyle.VALUE + one, UltraStyle.LABEL + ranked + mark);
                }
                return List.of(UltraStyle.VALUE + one, UltraStyle.LABEL + two + mark,
                        UltraStyle.LABEL + "   " + tpPreview(tp));
            }
        }
        return List.of(UltraStyle.VALUE + one, UltraStyle.LABEL + two + mark);
    }

    /** 4.8.11 (Addendum 7): a ranked card's TP preview ("about 1,260 TP a hit"). */
    public static String tpPreview(int tp) {
        return "about " + com.dbzlegacy.adaptivedifficulty.util.DmzRewards.formatWhole(tp) + " TP a hit";
    }

    /** 4.8.11 (Addendum 7): the plain ASCII line between two board cards (KaiPath mojibakes multi-byte punctuation). */
    public static final String CARD_DIVIDER = "- - - - - - - - - - - - - - - - - - - -";

    /** 4.8.11: the Spar Board's section row; Last fight is dim until there is one. */
    static void boardSections(UltraScreenSpec spec, ServerPlayer player, String current) {
        if (BoardSpar.result(player.m_20148_()) == null) {
            sectionRow(spec, current, BOARD_SECTIONS, "page:result");
        } else {
            sectionRow(spec, current, BOARD_SECTIONS);
        }
    }

    /**
     * 4.7.85: body lines the board may use (notice, heading, 4 posts) to stay within 285 px. 4.8.11 (Addendum 7): the
     * board shows two cards and their divider only within this many lines (seven lines measured 304 px).
     */
    static final int BOARD_BODY_LINES = 6;

    /** Body lines {@code styled} wraps to on a menu page without a player model (0 for null). */
    static int bodyLines(String styled) {
        return styled == null ? 0
                : UltraStyle.wrapBody(styled, UltraStyle.bodyTextFitPx(UltraStyle.MENU_W, -1)).size();
    }

    /** Characters a menu body line holds ({@link UltraStyle#wrapBody}'s budget). */
    static int bodyChars() {
        return Math.max(8, UltraStyle.bodyTextFitPx(UltraStyle.MENU_W, -1) / UltraStyle.BODY_GLYPH_PX);
    }

    /**
     * 4.7.85: one line per post, "1. Wager80 Lv 1, friendly, 1 Emerald, wants TP" (no wait time; a short wager
     * and "wants"; ", for you" in green on a post aimed at you). A name too long for the line is cut with "..";
     * the Accept button carries the full name.
     */
    static String postLine(int n, BoardSpar.Post p, UUID me, ServerPlayer viewer) {
        String stake = p.wager() > 0L && p.wagerKind() != null && !p.wagerKind().isBlank()
                ? ("POINTS".equals(p.wagerKind()) ? p.wager() + " points"
                : com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(p.wager())) : "no wager";
        return postLine(n, p.name(), BoardSpar.levelOf(p.poster(), viewer.m_20194_()), p.ranked(), stake,
                postWant(p.want()), me.equals(p.target()));
    }

    /** {@link #postLine(int, BoardSpar.Post, UUID, ServerPlayer)} from its parts: always one body line. */
    static String postLine(int n, String rawName, int lvl, boolean ranked, String stake, String want, boolean forMe) {
        String head = n + ". ";
        String tail = " Lv " + lvl + ", " + (ranked ? "ranked" : "friendly") + ", " + stake + ", wants " + want;
        String mark = forMe ? ", for you" : "";
        String name = rawName == null ? "?" : rawName;
        int room = bodyChars() - head.length() - tail.length() - mark.length();
        if (name.length() > room) {
            name = name.substring(0, Math.max(1, room - 2)) + "..";
        }
        return UltraStyle.VALUE + head + name + UltraStyle.LABEL + tail + (forMe ? UltraStyle.GREEN + mark : "");
    }

    /** 4.7.85: what a post wants, short enough for one board line: TP, PU (Potential Unlock) or any. */
    static String postWant(BoardSpar.Want w) {
        return w == BoardSpar.Want.POTENTIAL ? "PU" : w == BoardSpar.Want.ANY ? "any" : w.label;
    }

    /**
     * 4.7.84 (SP-2, SP-3): Post a spar. Kind, wager, range and what you're looking for (each button says it changes
     * on a tap), then "Post for 15 min". The ranked lock reads like the other toggles: dim "Kind - Friendly".
     */
    static void openBoardPost(ServerPlayer player, String notice) {
        UltraScreenSpec spec = sub(PAGE_POST, notice);
        UUID me = player.m_20148_();
        if (DojoService.dojoOf(player) == null) {
            spec.line(UltraStyle.LABEL + "You need a dojo to spar. Ask to join one from the dojo list, or found your own"
                    + " (free).").buttonsAfterLines();
            spec.button("page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL).rowGap();
            spec.back();
            spec.send(player);
            return;
        }
        BoardSpar.Draft d = BoardSpar.draft(me);
        boolean unlocked = BoardSpar.rankedUnlocked(me);
        BoardSpar.Post mineUp = BoardSpar.postOf(me);
        spec.line(UltraStyle.header("Post a spar"))
                .line(UltraStyle.LABEL + "Tap a setting to change it. Your post stays on the board for 15 minutes.")
                .line(UltraStyle.LABEL + "Potential Unlock trains only in friendly spars, never in ranked ones.");
        if (!unlocked) {
            int left = DojoCatalog.RANKED_GATE - BoardSpar.unranked(me);
            spec.line(UltraStyle.LABEL + "Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars: " + left
                    + " to go.");
        }
        if (mineUp != null) {
            spec.line(UltraStyle.LABEL + "You have a post up. Take it down on the Spar Board to post a new one.");
        }
        spec.buttonsAfterLines();
        String mode = d.ranked() ? "Ranked" : "Friendly";
        if (!unlocked && !d.ranked()) {
            spec.lockedButton("Kind - Friendly");
        } else {
            spec.buttonLeft("do:" + BoardSpar.ACT_MODE, "Kind - " + mode, UltraStyle.STYLE_NORMAL);
        }
        // 4.7.80: the wager is a sub-menu (kind, then amount).
        spec.buttonRight("page:" + PAGE_WAGER, "Wager - " + shortWager(d), UltraStyle.STYLE_NORMAL).rowGap();
        spec.buttonLeft("do:" + BoardSpar.ACT_RANGE, "Range - " + shortRange(d), UltraStyle.STYLE_NORMAL);
        spec.buttonRight("do:" + BoardSpar.ACT_WANT, "Wants - " + shortWant(d.want()), UltraStyle.STYLE_NORMAL)
                .rowGap();
        if (mineUp != null) {
            // 4.8.8 (B4): taking a post down lives on the board footer only; here Post is dim and the line says where.
            spec.lockedButton("Post for 15 min").rowGap();
        } else {
            spec.button("do:" + BoardSpar.ACT_POST, UltraStyle.confirm("Post for 15 min"), UltraStyle.STYLE_CONFIRM)
                    .rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** "TP", "Potential Unlock" is cut on a half-width button: "PU training". */
    static String shortWant(BoardSpar.Want w) {
        return w == BoardSpar.Want.POTENTIAL ? "PU training" : w.label;
    }

    static final String PAGE_WAGER = "board_wager";
    static final String PAGE_WAGER_COINS = "board_wager_coins";
    static final String PAGE_WAGER_POINTS = "board_wager_points";
    static final String PAGE_ACCEPT = "board_accept:";

    static boolean canWagerPoints(ServerPlayer player) {
        Dojo mine = DojoService.dojoOf(player);
        return mine != null && DojoService.canManage(player.m_20148_(), mine);
    }

    /**
     * 4.8.8 (B4): the wager pages opened from the challenge page carry it as a suffix ({@code board_wager:pick_challenge},
     * {@code board_wager_coins:pick_challenge:1}), and so does the amount tap ({@code do:board_wager_set:3:pick_challenge}),
     * so picking a wager there lands back on the challenge page. Null for the plain page id (from Post a spar).
     */
    static String wagerOrigin(String lower, String page) {
        if (lower == null || !lower.startsWith(page + ":")) {
            return null;
        }
        String o = lower.substring(page.length() + 1);
        return fromChallenge(o) ? o : null;
    }

    /** {@code page} with the challenge origin suffix, or {@code page} alone (no origin). */
    static String wagerPage(String page, String origin) {
        return origin == null ? page : page + ":" + origin;
    }

    static void openWager(ServerPlayer player, String notice) {
        openWager(player, null, notice);
    }

    /**
     * 4.8.11: the Wager page opens on the kind the draft stakes now (Ancient Coins when none): kind and amount are one
     * page ({@link #openWagerAmounts}).
     */
    static void openWager(ServerPlayer player, String origin, String notice) {
        BoardSpar.Draft d = BoardSpar.draft(player.m_20148_());
        openWagerAmounts(player, "POINTS".equals(BoardSpar.wagerKind(d.wager())) ? "POINTS" : "COINS", origin, notice);
    }

    /** {@code 1 Emerald coin}, {@code 3 Netherite coins}: the coin count and kind, said as coins. */
    static String coinLabel(long copper) {
        String cost = com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(copper);
        int sp = cost.indexOf(' ');
        if (sp <= 0) {
            return cost;
        }
        return cost + ("1".equals(cost.substring(0, sp)) ? " coin" : " coins");
    }

    /** 4.7.80 Wager amount for one kind, within the caps (5 Netherite coins, 20 Dojo Points). */
    static void openWagerAmounts(ServerPlayer player, String kind, String notice) {
        openWagerAmounts(player, kind, null, notice);
    }

    /**
     * 4.8.11: the one Wager page. The rules once, what you stake now, then the amounts of one kind and No wager; Ancient
     * Coins and Dojo Points are the page's two sections (its row above the footer). An amount tap sets the draft and goes
     * back to the page that opened the Wager page (Post a spar, or the challenge page).
     */
    static void openWagerAmounts(ServerPlayer player, String kind, String origin, String notice) {
        boolean pts = "POINTS".equals(kind);
        String here = wagerPage(pts ? PAGE_WAGER_POINTS : PAGE_WAGER_COINS, origin);
        UltraScreenSpec spec = sub(here, notice);
        BoardSpar.Draft d = BoardSpar.draft(player.m_20148_());
        boolean points = canWagerPoints(player);
        // 4.8.8 (B4): the wager rules are said here, once; the accept page keeps only the stake line.
        spec.line(UltraStyle.header("Wager"))
                .line(UltraStyle.labelValue(origin == null ? "Your next post" : "Your next challenge",
                        BoardSpar.wagerText(BoardSpar.wagerKind(d.wager()), BoardSpar.wagerAmount(d.wager()))))
                .line(UltraStyle.LABEL + "Whoever accepts stakes exactly the same. The winner takes both stakes, a"
                        + " forfeit and a timeout (more damage wins) too. " + REFUND_LINE)
                .line(UltraStyle.LABEL + (pts ? "Points come from your dojo at the start, up to "
                        + DojoCatalog.MAX_POINT_WAGER + "."
                        : "Coins come off you at the start, up to "
                        + com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.format(DojoCatalog.MAX_COIN_WAGER) + "."));
        String[][] kinds = {{"page:" + wagerPage(PAGE_WAGER_COINS, origin), "Ancient Coins"},
                {"page:" + wagerPage(PAGE_WAGER_POINTS, origin), "Dojo Points"}};
        boolean none = BoardSpar.wagerKind(d.wager()).isBlank();
        String noWager = "do:" + BoardSpar.ACT_WAGER_SET + ":0" + (origin == null ? "" : ":" + origin);
        if (pts && !points) {
            spec.line(UltraStyle.LABEL + "Only a master or an elite can wager Dojo Points.").buttonsAfterLines();
            spec.button(noWager, none ? UltraStyle.confirm("No wager") : "No wager",
                    none ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL).rowGap();
            sectionRow(spec, "page:" + here, kinds);
            spec.back();
            spec.send(player);
            return;
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (int step = 1; step < BoardSpar.wagerSteps(); step++) {
            if (!kind.equals(BoardSpar.wagerKind(step))) {
                continue;
            }
            long amt = BoardSpar.wagerAmount(step);
            String label = pts ? amt + " Dojo Points" : coinLabel(amt);
            boolean cur = d.wager() == step;
            String action = "do:" + BoardSpar.ACT_WAGER_SET + ":" + step + (origin == null ? "" : ":" + origin);
            String text = cur ? UltraStyle.confirm(label) : label;
            String style = cur ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL;
            if (placed % 2 == 0) {
                spec.buttonLeft(action, text, style);
            } else {
                spec.buttonRight(action, text, style).rowGap();
            }
            placed++;
        }
        // 4.8.11: No wager shares the last row (it was on the old kind page).
        String noLabel = none ? UltraStyle.confirm("No wager") : "No wager";
        String noStyle = none ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL;
        if (placed % 2 == 1) {
            spec.buttonRight(noWager, noLabel, noStyle).rowGap();
        } else {
            spec.buttonLeft(noWager, noLabel, noStyle).rowGap();
        }
        sectionRow(spec, "page:" + here, kinds);
        spec.back();
        spec.send(player);
    }

    /** 4.7.80: accepting a wagered post says the stake first (the same kind and amount as the poster's). */
    static void openAcceptAsk(ServerPlayer player, String posterRaw, String notice) {
        UltraScreenSpec spec = sub(PAGE_ACCEPT + posterRaw, notice);
        UUID posterId;
        try {
            posterId = UUID.fromString(posterRaw.trim());
        } catch (IllegalArgumentException e) {
            posterId = null;
        }
        BoardSpar.Post post = posterId == null ? null : BoardSpar.postOf(posterId);
        if (post == null) {
            spec.line(UltraStyle.LABEL + "That post is gone. Pick another one on the Spar Board.").buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        String stake = BoardSpar.wagerText(post.wagerKind(), post.wager());
        String why = BoardSpar.whyNot(player, post);
        spec.line(UltraStyle.header("Accept " + post.name() + "'s spar"))
                .line(UltraStyle.labelValue("Kind", post.ranked() ? "Ranked" : "Friendly"))
                // 4.8.8 (B4): only the stake line; the wager rules are on the Wager page.
                .line(UltraStyle.labelValue("You stake", stake + " (the same as " + post.name() + ")"));
        if (why != null) {
            spec.line(UltraStyle.RED + why);
        }
        spec.buttonsAfterLines();
        if (why == null) {
            spec.button("do:" + BoardSpar.ACT_ACCEPT + ":" + post.poster(), UltraStyle.confirm("Accept and stake"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        } else {
            spec.lockedButton("Accept and stake").rowGap();
            // 4.7.85 (N6): short of the stake: coins, or the dojo's points.
            if (why.contains("in Ancient Coins on you")) {
                spec.offerGetMore(UltraStyle.Shortfall.COINS, null);
            } else if (why.contains("Dojo Points for this wager")) {
                spec.offerGetMore(UltraStyle.Shortfall.DOJO_POINTS, null);
            }
        }
        spec.back();
        spec.send(player);
    }

    static String shortWager(BoardSpar.Draft d) {
        long amt = BoardSpar.wagerAmount(d.wager());
        String kind = BoardSpar.wagerKind(d.wager());
        if (kind.isBlank()) {
            return "none";
        }
        return "POINTS".equals(kind) ? amt + " points"
                : com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(amt);
    }

    static String shortRange(BoardSpar.Draft d) {
        int r = BoardSpar.levelRange(d.range());
        return r <= 0 ? "any level" : "+/- " + r + " Lv";
    }

    static void openResult(ServerPlayer player, String notice) {
        UltraScreenSpec spec = sub("result", notice);
        BoardSpar.Result r = BoardSpar.result(player.m_20148_());
        if (r == null) {
            spec.line(UltraStyle.LABEL + "No finished board spar yet.").buttonsAfterLines();
        } else {
            for (String l : r.lines()) {
                spec.line(l);
            }
            spec.buttonsAfterLines();
            spec.button("do:" + BoardSpar.ACT_REMATCH, UltraStyle.confirm("Rematch " + r.opponentName()),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        }
        boardSections(spec, player, "page:result");
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.6 (D): the challenge page carries the same Kind and Wants buttons as Post a spar (the same draft actions,
     * tagged with this page so the tap re-renders it, {@link #CHALLENGE_ORIGIN}); the line names kind, want and wager.
     * 4.8.8 (B4): and the same Wager button.
     */
    static void openChallengePick(ServerPlayer player, int page, String notice) {
        UUID me = player.m_20148_();
        UltraScreenSpec spec = sub(UltraPickHelper.pageArg(CHALLENGE_ORIGIN, page), notice);
        BoardSpar.Draft d = BoardSpar.draft(me);
        boolean unlocked = BoardSpar.rankedUnlocked(me);
        List<String> text = new ArrayList<>();
        text.add(UltraStyle.LABEL + "Challenge one player to a " + BoardSpar.sparWhat(d.ranked(), d.want(),
                BoardSpar.wagerKind(d.wager()), BoardSpar.wagerAmount(d.wager())) + ".");
        text.add(UltraStyle.LABEL + "Potential Unlock trains only in friendly spars, never in ranked ones.");
        if (!unlocked) {
            int left = DojoCatalog.RANKED_GATE - BoardSpar.unranked(me);
            text.add(UltraStyle.LABEL + "Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars: " + left
                    + " to go.");
        }
        List<ServerPlayer> others = new ArrayList<>();
        for (ServerPlayer o : player.m_20194_().m_6846_().m_11314_()) {
            if (o != player && DojoService.dojoOf(o) != null) {
                others.add(o);
            }
        }
        // 4.8.11 (C): opened from a post's card: that poster first (the same draft, the same challenge).
        UUID focus = CHALLENGE_FOCUS.get(me);
        if (focus != null) {
            ServerPlayer fp = null;
            for (ServerPlayer o : others) {
                if (o.m_20148_().equals(focus)) {
                    fp = o;
                }
            }
            if (fp != null) {
                others.remove(fp);
                others.add(0, fp);
            } else {
                text.add(UltraStyle.LABEL + "That poster isn't online in a dojo now.");
            }
        }
        if (others.isEmpty()) {
            text.add(UltraStyle.LABEL + "Nobody online is in a dojo right now.");
        }
        for (String t : text) {
            spec.line(t);
        }
        spec.buttonsAfterLines();
        String origin = UltraPickHelper.pageArg(CHALLENGE_ORIGIN, Math.max(0, page));
        // 4.8.8 (B4): Kind, Wager and Wants in one row of three (the same draft actions as Post a spar). Wager opens
        // the wager pages tagged with this page, so picking an amount lands back here.
        col3(spec, 0, !unlocked && !d.ranked() ? null : "do:" + BoardSpar.ACT_MODE + ":" + origin,
                "Kind - " + (d.ranked() ? "Ranked" : "Friendly"), UltraStyle.STYLE_NORMAL);
        col3(spec, 1, "page:" + wagerPage(PAGE_WAGER, origin), fitCol3("Wager - " + shortWager(d),
                "Wager: " + shortWager(d), shortWager(d)), UltraStyle.STYLE_NORMAL);
        col3(spec, 2, "do:" + BoardSpar.ACT_WANT + ":" + origin, "Wants - " + shortWant(d.want()),
                UltraStyle.STYLE_NORMAL);
        spec.rowGap();
        // 4.8.11: six buttons at most: Kind, Wager and Wants, then one row of three names (the pager reaches the rest).
        int per = CHALLENGE_SHOWN;
        int pages = Math.max(1, (others.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        int placed = 0;
        for (int i = pg * per; i < Math.min(others.size(), (pg + 1) * per); i++) {
            ServerPlayer o = others.get(i);
            col3(spec, placed, "do:" + BoardSpar.ACT_CHALLENGE + ":" + o.m_20148_(),
                    UltraStyle.clipPlain(o.m_7755_().getString(), COL3_LABEL_PX), UltraStyle.STYLE_NORMAL);
            placed++;
        }
        if (placed > 0) {
            spec.rowGap();
        }
        pager(spec, CHALLENGE_ORIGIN, pg, pages);
        boardSections(spec, player, "page:" + CHALLENGE_ORIGIN);
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.6 (D): the challenge page id; as a Kind / Wants arg it says the tap came from that page. 4.8.8 (B4): also the
     * suffix of the wager pages opened from it and the trailing arg of their amount taps.
     */
    static final String CHALLENGE_ORIGIN = "pick_challenge";
    /** 4.8.11: players a challenge page lists (one row of three; with Kind, Wager and Wants, six buttons). */
    static final int CHALLENGE_SHOWN = 3;

    static boolean fromChallenge(String arg) {
        return arg != null && UltraPickHelper.pageBase(arg.trim().toLowerCase(Locale.ROOT)).equals(CHALLENGE_ORIGIN);
    }

    /** 4.8.11: dojos the Watch spars page lists (with Stop watching, six buttons at most). */
    static final int WATCH_SHOWN = 5;

    static void openWatch(ServerPlayer player, String notice) {
        UltraScreenSpec spec = sub("watch", notice);
        spec.line(UltraStyle.LABEL + "Watch a spar from a dojo's balcony. Dojos without a balcony can't be watched.");
        List<Dojo> withBouts = new ArrayList<>();
        for (BoardSpar.Bout b : BoardSpar.bouts()) {
            Dojo d = DojoService.byMaster(b.host);
            if (d != null && !withBouts.contains(d)) {
                withBouts.add(d);
            }
        }
        // 4.8.8 (B5): a dojo without a balcony gets no row (the line above already says it can't be watched).
        int running = withBouts.size();
        withBouts.removeIf(d -> DojoService.tier(d, DojoCatalog.SPECTATOR) <= 0);
        if (running == 0) {
            spec.line(UltraStyle.LABEL + "No spars are running right now.");
        } else if (withBouts.isEmpty()) {
            spec.line(UltraStyle.LABEL + "The spars running now are all in dojos without a balcony. Check back soon.");
        }
        spec.buttonsAfterLines();
        // Full-width rows: "Watch <24-character dojo>" is cut on a half-width button. 4.8.11: at most five, so with
        // Stop watching the page has six buttons.
        int rows = 0;
        for (Dojo d : withBouts) {
            if (rows++ >= WATCH_SHOWN) {
                break;
            }
            spec.buttonWide("do:dojo_spectate:" + d.masterUuid, "Watch " + d.name, UltraStyle.STYLE_NORMAL, null)
                    .rowGap();
        }
        if (DojoWorld.spectating(player.m_20148_())) {
            spec.button("do:dojo_leave", "Stop watching", UltraStyle.STYLE_NORMAL).rowGap();
        }
        boardSections(spec, player, "page:watch");
        spec.back();
        spec.send(player);
    }

    // ------------------------------------------------------------------ 4.7.88: Your dojos

    /**
     * 4.7.88: the one way into the Dojo system (the hub's Dojo tile, {@code open:dojo}, {@code /lm open dojo},
     * {@code /lm dojo}). In two dojos (your own as master, your master's as disciple): "Your dojos" first, to pick one.
     * In one: straight to its Home. In none: the no-dojo Home (found one or browse).
     */
    public static void openDojoEntry(ServerPlayer player) {
        if (player == null) {
            return;
        }
        if (DojoService.affiliations(player.m_20148_()).size() > 1) {
            openYourDojos(player, null);
            return;
        }
        DojoService.clearView(player.m_20148_());
        openDojo(player, null);
    }

    /** 4.7.88: a dojo's style for a picker line ("Ki style", "no style yet"). */
    static String styleText(Dojo d) {
        DojoCatalog.Style s = DojoCatalog.Style.of(d.style);
        return s == null ? "no style yet" : s.label + " style";
    }

    /** 4.7.88: the first label that fits a half-width button, else the last one. */
    static String fitHalf(String... options) {
        int room = UltraStyle.labelMaxWidth(UltraStyle.BTN_W);
        for (String o : options) {
            if (UltraStyle.textWidthPx(o) <= room) {
                return o;
            }
        }
        return options[options.length - 1];
    }

    /**
     * 4.7.88: "Your dojos": one line per dojo the player belongs to (name, Master or Disciple, style) and, in the same
     * order, a row with Visit (teleport there) and View (open its Home). A player in one dojo or none gets that Home.
     */
    static void openYourDojos(ServerPlayer player, String notice) {
        UUID me = player.m_20148_();
        List<DojoService.Affiliation> mine = DojoService.affiliations(me);
        if (mine.size() < 2) {
            DojoService.clearView(me);
            openDojo(player, notice);
            return;
        }
        Dojo viewed = DojoService.viewedDojo(me);
        UltraScreenSpec spec = dojoSub(PAGE_MINE, notice);
        spec.line(UltraStyle.header("Your dojos"))
                .line(UltraStyle.LABEL + "You belong to " + mine.size() + " dojos. Tap View to open a dojo. What you can"
                        + " change depends on whether you're its master or a disciple.");
        int n = 0;
        for (DojoService.Affiliation a : mine) {
            n++;
            Dojo d = a.dojo();
            spec.line(UltraStyle.VALUE + n + ". " + d.name + UltraStyle.LABEL + " - " + a.role().label + ", "
                    + styleText(d) + (d == viewed ? " (open now)" : ""));
        }
        spec.buttonsAfterLines();
        n = 0;
        for (DojoService.Affiliation a : mine) {
            n++;
            Dojo d = a.dojo();
            spec.buttonLeft("do:dojo_visit:" + d.masterUuid, fitHalf("Visit " + d.name, "Visit dojo " + n),
                    UltraStyle.STYLE_NORMAL);
            spec.buttonRight("do:" + ACT_VIEW + ":" + d.masterUuid,
                    UltraStyle.confirm(fitHalf("View " + d.name, "View dojo " + n)), UltraStyle.STYLE_CONFIRM).rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** 4.7.88: the dojo the Dojo pages show and act on ({@link DojoService#viewedDojo(ServerPlayer)}). */
    static Dojo viewed(ServerPlayer player) {
        return DojoService.viewedDojo(player);
    }

    // ------------------------------------------------------------------ Dojo Home

    static void openDojo(ServerPlayer player, String notice) {
        UltraScreenSpec spec = dojoBase(TAB_DOJO_HOME, TAB_DOJO_HOME, notice);
        UUID me = player.m_20148_();
        Dojo d = viewed(player);
        Dojo own = DojoStore.get().dojos.get(me.toString());
        if (d == null) {
            spec.line(UltraStyle.header("No dojo yet"));
            if (own != null && !own.open) {
                spec.line(UltraStyle.VALUE + own.name + " is closed.")
                        .line(UltraStyle.LABEL + "Reopening keeps your members and style, but every upgrade drops one tier.")
                        .buttonsAfterLines();
                spec.button("do:dojo_reopen", UltraStyle.confirm("Reopen " + own.name), UltraStyle.STYLE_CONFIRM)
                        .rowGap();
            } else {
                spec.line(UltraStyle.VALUE + "A dojo is your team's home: you spar in its rings, fight wars as a team, and"
                                + " train with a master.")
                        .line(UltraStyle.LABEL + "Join one from the dojo list, or found your own for free and become its"
                                + " master.")
                        .line(UltraStyle.LABEL + "To found one you need a name and a fighting style. A banner is optional.");
                DojoFounding.grantLine(spec, player);
                spec.buttonsAfterLines();
                spec.button("page:" + DojoFounding.PAGE_NAME, UltraStyle.confirm("Found a dojo (free)"),
                        UltraStyle.STYLE_CONFIRM).rowGap();
            }
            if (UltraDojoStyleScreens.showKits(player)) {
                // 4.8.11 (Addendum 6, B2): anyone standing in a dojo can open its Combo Kits.
                spec.buttonLeft("do:" + UltraDojoStyleScreens.ACT_KITS, UltraDojoStyleScreens.kitsLabel(player),
                        UltraStyle.STYLE_NORMAL).rowGap();
            }
            // 4.8.8 (B3): the guide replay sits in the middle cell of Home's last row, in every state.
            col3(spec, 0, "page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL);
            guideCell(spec);
            col3(spec, 2, "page:mentor", "Masters & Disciples", UltraStyle.STYLE_NORMAL);
            spec.rowGap();
            // 4.8.11: no section row without a dojo (Members, Trophies and Dojo settings have nothing to show).
            spec.back();
            spec.send(player);
            return;
        }
        boolean master = DojoService.isMaster(me, d);
        DojoCatalog.Style style = DojoCatalog.Style.of(d.style);
        DojoCatalog.Bonus bonus = DojoCatalog.bonus(d.bonus);
        boolean noStyle = style == null;
        boolean noBanner = DojoService.defaultBanner(d);
        // 4.7.84 (DJ-6): a war of this dojo in sign-up shows on Home. 4.8.8 (B4): the Spar Board keeps its slot; the
        // notice line says to join on the Wars tab (its sign-up card has Join the war).
        DojoStore.WarRecord signup = DojoWar.signupFor(d.masterUuid);
        if (signup != null) {
            String vs = signup.fromDojo.equals(d.masterUuid) ? signup.toName : signup.fromName;
            String left = BoardSpar.clock(DojoWar.signupLeftMs(signup.id));
            // 4.8.11: one line (Home has the tab row, two rows of actions and the section row in 300 px)
            spec.line(UltraStyle.noticeLine(DojoWar.signedUp(signup.id, me)
                    ? "War vs " + vs + ": you're in. Sign-up closes in " + left + "."
                    : "War vs " + vs + ": join on Wars, " + left + " left."));
        }
        // 4.7.84 (owner pick b): a disciple's dojo title, shown with their name (display only).
        String title = DojoService.discipleTitle(me, d);
        if (title != null) {
            spec.line(UltraStyle.VALUE + player.m_7755_().getString() + UltraStyle.LABEL + " - " + title);
        }
        // 4.7.85: the name and 5 short stat lines beside the floor plan (6 rows). Style and bonus, points and clout,
        // members and the hall share a line. A master's free first style or banner pick is said in its stat line
        // (4.7.84 DJ-13), and the button below makes it.
        List<String> stats = new ArrayList<>();
        stats.add(UltraStyle.header(d.name));
        stats.add(UltraStyle.labelValue("Master", d.masterName + (master ? " (you)" : "")));
        stats.add(noStyle ? UltraStyle.labelValue("Style", master ? "none yet, first pick free" : "not picked yet")
                : UltraStyle.labelValue("Style", style.label) + UltraStyle.LABEL + " - "
                        + UltraStyle.VALUE + (bonus == null ? "no bonus" : bonus.name()));
        stats.add(UltraStyle.labelValue("Dojo Points", String.valueOf(d.points)) + UltraStyle.LABEL + " - "
                + UltraStyle.labelValue("Clout", d.clout + " this season"));
        int rings = DojoService.arenas(d);
        stats.add(UltraStyle.labelValue("Members", (1 + DojoService.disciples(d).size()) + " of "
                + (1 + DojoCatalog.disciplesAllowed(DojoService.tier(d, DojoCatalog.CAPACITY)))) + UltraStyle.LABEL
                + " - " + UltraStyle.labelValue("Rings", rings + " of " + DojoCatalog.MAX_ARENAS));
        // 4.8.4 (Part F): the hall's look follows the share of every upgrade tier owned, with the next threshold.
        stats.add(UltraStyle.labelValue("Hall", hallPercentLine(d)));
        stats.add(master && noBanner
                ? UltraStyle.labelValue("Banner", DojoFounding.bannerText(d) + ", first pick free")
                : UltraStyle.labelValue("Banner", DojoFounding.bannerText(d)));
        hallPlan(spec, player, d, stats);
        // 4.8.4 (Part A): the six trophies are on their own page (4.8.11: the Trophies section); Home stays in 300 px.
        spec.buttonsAfterLines();
        // 4.8.11: Home is the dojo's stats and six actions in two rows of three, no switchboard. Members, Trophies and
        // Dojo settings are the Home tab's sections (their row above the footer); Upgrades and Wars are the tabs.
        // Row 1: the Spar Board (always slot 0, 4.8.8 B4), Masters & Disciples, Visit dojo (Leave dojo inside it).
        col3(spec, 0, "go:spar|" + TAB_BOARD, UltraStyle.confirm("Spar Board"), UltraStyle.STYLE_CONFIRM);
        col3(spec, 1, "page:mentor", "Masters & Disciples", UltraStyle.STYLE_NORMAL);
        if (DojoWorld.inDojoWorld(player) && DojoWorld.hasSpot(me)) {
            col3(spec, 2, "do:dojo_leave", "Leave dojo", UltraStyle.STYLE_NORMAL);
        } else {
            col3(spec, 2, "do:dojo_visit:" + d.masterUuid, "Visit dojo", UltraStyle.STYLE_NORMAL);
        }
        spec.rowGap();
        // Row 2: Browse dojos, the guide replay in its one fixed cell (the middle of Home's last row, 4.8.8 B3), and the
        // one thing waiting on you: a master's free first style or banner pick, a disciple's Found a dojo (free) or
        // Reopen.
        col3(spec, 0, "page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL);
        guideCell(spec);
        // 4.8.11 (Addendum 7): what is waiting on you outranks Combo Kits: the free style pick, the free banner pick,
        // Reopen, Found a dojo; Combo Kits (Addendum 6, B2: standing in a dojo plot with DUK loaded) fills the cell only
        // when nothing is waiting.
        // 4.8.4 (N1): a disciple may found their own dojo; the bond stays and they belong to both. One whose own dojo is
        // closed reopens it instead (never a second founding).
        boolean disciple = !master && DojoService.affiliation(me, d) != null
                && DojoService.affiliation(me, d).role() == DojoService.Role.DISCIPLE;
        if (master && DojoLook.pending(d)) {
            // 4.8.16: the new look waits for the master's confirm; it outranks everything else waiting.
            col3(spec, 2, "page:" + DojoLook.PAGE, UltraStyle.confirm("See the new look"), UltraStyle.STYLE_CONFIRM);
        } else if (master && noStyle) {
            // 4.7.84 (DJ-1, DJ-13, owner pick d): the free first picks stay on Home until they're made.
            col3(spec, 2, "page:dojo_style", UltraStyle.confirm("Pick a style (free)"), UltraStyle.STYLE_CONFIRM);
        } else if (master && noBanner) {
            col3(spec, 2, "page:" + DojoFounding.PAGE_PICK_BANNER, UltraStyle.confirm("Pick a banner (free)"),
                    UltraStyle.STYLE_CONFIRM);
        } else if (disciple && own != null && !own.open) {
            col3(spec, 2, "page:" + PAGE_REOPEN_ASK, fitCol3("Reopen " + own.name, "Reopen your dojo"),
                    UltraStyle.STYLE_NORMAL);
        } else if (disciple && (own == null || own.open) && DojoService.foundProblem(player) == null) {
            // 4.8.8 (B3): "Found a dojo (free)", the one label for the founding flow.
            col3(spec, 2, "page:" + DojoFounding.PAGE_NAME, UltraStyle.confirm("Found a dojo (free)"),
                    UltraStyle.STYLE_CONFIRM);
        } else if (UltraDojoStyleScreens.showKits(player)) {
            col3(spec, 2, "do:" + UltraDojoStyleScreens.ACT_KITS, UltraDojoStyleScreens.kitsLabel(player),
                    UltraStyle.STYLE_NORMAL);
        }
        spec.rowGap();
        // 4.8.11: on Home, Your dojos takes the footer's empty left slot (Home's footer is a lone Back to main menu).
        if (DojoService.affiliations(me).size() > 1) {
            spec.homeFooterLeft("page:" + PAGE_MINE, "Your dojos");
        }
        sectionRow(spec, null, HOME_SECTIONS);
        spec.back();
        spec.send(player);
    }

    /** 4.8.8 (B3): the one label of the Sparring &amp; Dojo guide replay (Sparring Home and Dojo Home). */
    static final String GUIDE_LABEL = "How sparring works";

    /**
     * 4.8.6 (E): the guide replay on Dojo Home opens the Sparring &amp; Dojo guide's Step 1 and never clears the done
     * mark ({@link SparringTutorial}). 4.8.8 (B3): "How sparring works" (as on Sparring Home), always the middle cell of
     * Home's last row.
     */
    static void guideCell(UltraScreenSpec spec) {
        col3(spec, 1, "page:" + SparringTutorial.PAGE_STEP1, GUIDE_LABEL, UltraStyle.STYLE_NORMAL);
    }

    /**
     * 4.8.4 (Part A on its own page): the six trophies of the viewed dojo, earned with the day or locked with what
     * earns it (and the progress), and the build-the-trophy-hall hint. One tap from Dojo Home (its last row).
     */
    static void openTrophies(ServerPlayer player, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub(PAGE_TROPHIES, notice);
        if (d == null) {
            spec.line(UltraStyle.LABEL + "Join a dojo or found your own to earn trophies.").buttonsAfterLines();
        } else {
            for (String l : com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.homeLines(d)) {
                spec.line(l);
            }
            spec.buttonsAfterLines();
        }
        yourDojosRow(spec, player);
        sectionRow(spec, "page:" + PAGE_TROPHIES, HOME_SECTIONS);
        spec.back();
        spec.send(player);
    }

    /** 4.8.4 (N1): reopen your closed dojo (from a dojo where you are a disciple): the cost first, then the confirm. */
    static void openReopenAsk(ServerPlayer player, String notice) {
        Dojo own = DojoStore.get().dojos.get(player.m_20148_().toString());
        UltraScreenSpec spec = dojoSub(PAGE_REOPEN_ASK, notice);
        if (own == null || own.open) {
            spec.line(UltraStyle.LABEL + "You have no closed dojo to reopen.").buttonsAfterLines();
        } else {
            spec.line(UltraStyle.header("Reopen " + own.name + "?"))
                    .line(UltraStyle.LABEL + "Reopening keeps your members and style, but every upgrade drops one tier.")
                    .line(UltraStyle.LABEL + "You stay a disciple in your master's dojo too.")
                    .buttonsAfterLines();
            spec.button("do:dojo_reopen", UltraStyle.confirm("Reopen " + own.name), UltraStyle.STYLE_CONFIRM).rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.4 (N2): "Your dojos" for a player in more than one dojo, in one fixed place on every Dojo page: the left cell
     * of its own row just above the footer. It opens the picker, whose View makes that dojo the one the pages show and
     * act on. Nothing else takes this row (on Home it shares the last row with the guide replay and Trophies).
     * 4.8.8 (B4): on every dojo sub-page, not only Home, Upgrades, an upgrade, Members, a member, Wars and Settings:
     * also Style, the style and bonus asks, Trophies, Previous members, the promote ask, the war pick, format and view,
     * the dojo list, a dojo's profile and its join ask, the reopen and close asks.
     */
    static void yourDojosRow(UltraScreenSpec spec, ServerPlayer player) {
        if (DojoService.affiliations(player.m_20148_()).size() > 1) {
            spec.buttonLeft("page:" + PAGE_MINE, "Your dojos", UltraStyle.STYLE_NORMAL).rowGap();
        }
    }

    /** The Dojo Home with a result line on top (founding, banner, rename). */
    static void openDojoNotice(ServerPlayer player, String notice) {
        openDojo(player, notice);
    }

    /** 4.7.84 (DJ-1): Dojo settings (master): rename, the banner, and, below a gap, Close dojo. */
    static void openSettings(ServerPlayer player, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub(PAGE_SETTINGS, notice);
        if (d == null || !DojoService.isMaster(player.m_20148_(), d)) {
            spec.line(UltraStyle.header("Dojo settings"))
                    .line(UltraStyle.LABEL + "Only the master can rename the dojo, change its banner or close it.")
                    .buttonsAfterLines();
            yourDojosRow(spec, player);
            sectionRow(spec, "page:" + PAGE_SETTINGS, HOME_SECTIONS);
            spec.back();
            spec.send(player);
            return;
        }
        long cd = DojoService.identityCooldownLeft(d);
        spec.line(UltraStyle.header("Dojo settings"))
                .line(UltraStyle.labelValue("Name", d.name))
                .line(UltraStyle.labelValue("Banner", DojoFounding.bannerText(d)))
                .line(UltraStyle.labelValue("Dojo Points", String.valueOf(d.points)))
                .line(UltraStyle.LABEL + settingsLockLine(d, cd))
                .buttonsAfterLines();
        DojoFounding.identityButtons(spec, player, d, true);
        // 4.8.11 (C): Style and bonus lives here, beside the name and banner (they share the change cooldown); Close
        // dojo keeps its gap below and the right cell.
        spec.setRow(spec.row() + 8);
        spec.buttonLeft("page:" + PAGE_STYLE, "Style and bonus", UltraStyle.STYLE_NORMAL);
        spec.buttonRight("page:dojo_close", UltraStyle.danger("Close dojo"), UltraStyle.STYLE_DANGER).rowGap();
        yourDojosRow(spec, player);
        sectionRow(spec, "page:" + PAGE_SETTINGS, HOME_SECTIONS);
        spec.back();
        spec.send(player);
    }

    /** 4.8.2: the Dojo settings lock line, with the free rename (any time, locks nothing) while it is unused. */
    static String settingsLockLine(Dojo d, long cd) {
        boolean free = DojoService.freeRenameLeft(d);
        if (cd > 0L) {
            return free ? "The style and banner can change again in " + DojoService.cooldownText(cd)
                    + ". Your free rename works now."
                    : "The name, style and banner can change again in " + DojoService.cooldownText(cd) + ".";
        }
        return free ? "Your first rename is free and locks nothing. A paid rename or a new banner locks the name, style"
                + " and banner for 12 hours."
                : "A rename or a new banner locks the name, style and banner for 12 hours.";
    }

    /** 4.8.16: the new dojo look, what rebuilding clears, and the one confirm (master of an old-look dojo). */
    static void openNewLook(ServerPlayer player, String notice) {
        UltraScreenSpec spec = dojoSub(DojoLook.PAGE, notice);
        Dojo d = DojoService.byMaster(player.m_20148_().toString());
        if (d == null) {
            spec.line(UltraStyle.LABEL + "Only a dojo's master can rebuild it with the new look.").buttonsAfterLines();
        } else if (!DojoLook.pending(d)) {
            spec.line(UltraStyle.VALUE + d.name + " already has the new look.").buttonsAfterLines();
        } else {
            for (String line : DojoLook.pageLines(d)) {
                spec.line(line);
            }
            spec.buttonsAfterLines();
            spec.button("do:" + DojoLook.ACTION, UltraStyle.confirm("Rebuild with the new look"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        }
        spec.back();
        spec.send(player);
    }

    static void openCloseConfirm(ServerPlayer player) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub("dojo_close", null);
        if (d == null || !DojoService.isMaster(player.m_20148_(), d)) {
            spec.line(UltraStyle.LABEL + "Only the master can close the dojo.").buttonsAfterLines();
        } else {
            spec.line(UltraStyle.danger("Close " + d.name + "?"))
                    .line(UltraStyle.LABEL + "Members can't spar or fight wars while it is closed.")
                    .line(UltraStyle.LABEL + "Reopening keeps members and style, but every upgrade drops one tier.")
                    .buttonsAfterLines();
            spec.button("do:dojo_close", UltraStyle.danger("Yes, close the dojo"), UltraStyle.STYLE_DANGER).rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.7.84: a page that needs a dojo, for a player in none: what to do, with Browse dojos and Found a dojo. */
    static void noDojo(UltraScreenSpec spec, ServerPlayer player, String line) {
        spec.line(UltraStyle.LABEL + line).buttonsAfterLines();
        spec.buttonLeft("page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL);
        // 4.8.8 (B3): "Found a dojo (free)" everywhere the founding flow opens.
        if (DojoService.foundProblem(player) == null) {
            spec.buttonRight("page:" + DojoFounding.PAGE_NAME, "Found a dojo (free)", UltraStyle.STYLE_NORMAL).rowGap();
        } else {
            spec.lockedButtonRight("Found a dojo (free)").rowGap();
        }
        spec.back();
        spec.send(player);
    }

    // ------------------------------------------------------------------ upgrades

    static void openUpgrades(ServerPlayer player, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoBase(TAB_UPGRADES, TAB_UPGRADES, notice);
        if (d == null) {
            noDojo(spec, player, "You're not in a dojo yet. Join one or found your own on the Dojo Home tab.");
            return;
        }
        // 4.8.11 (C): the buy page is the balance and the rooms; how points are earned is its own section (the ledger
        // unchanged, openEarn). Each room's button says its tier and cost, or that it is maxed.
        String balance = UltraStyle.labelValue("Dojo Points", String.valueOf(d.points));
        List<String> text = List.of(balance, UltraStyle.labelValue("Hall", hallPercentLine(d)));
        hallPlan(spec, player, d, text, UPGRADES_PLAN_ROWS);
        spec.buttonsAfterLines();
        int placed = 0;
        for (String up : UPGRADE_BUTTONS) {
            String label = upgradeCell(up, DojoService.tier(d, up));
            if (placed % 2 == 0) {
                spec.buttonLeft("page:dojo_up:" + up, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight("page:dojo_up:" + up, label, UltraStyle.STYLE_NORMAL).rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        // 4.8.11 (Addendum 7): How to earn points is a full-width button under the upgrades (no section row here).
        spec.button("page:" + PAGE_EARN, EARN_LABEL, UltraStyle.STYLE_NORMAL).rowGap();
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.8.11 (Addendum 7): the Upgrades tab's earn button. */
    static final String EARN_LABEL = "How to earn points";

    /**
     * 4.8.11 (Addendum 7): every upgrade track the Upgrades tab lists as a button with its tier and cost: the rooms in
     * {@link DojoCatalog#UPGRADES} order, then Sparring rings and Disciple capacity (all eight).
     */
    public static final List<String> UPGRADE_BUTTONS = java.util.stream.Stream.concat(DojoCatalog.UPGRADES.stream()
            .filter(u -> !DojoCatalog.ARENA.equals(u) && !DojoCatalog.CAPACITY.equals(u)),
            java.util.stream.Stream.of(DojoCatalog.ARENA, DojoCatalog.CAPACITY)).toList();

    /**
     * 4.8.11 (C): an upgrade's half-width button: its name, the tier it has of the most, and the next tier's cost
     * ("Training hall 1/3 - 60"), or "Training hall - maxed"; a short name when the full one doesn't fit.
     */
    static String upgradeCell(String up, int tier) {
        int max = DojoCatalog.maxTier(up);
        int cost = DojoCatalog.cost(up, tier);
        if (cost < 0) {
            return fitHalf(DojoCatalog.upgradeName(up) + " - maxed", shortUpgradeName(up) + " - maxed");
        }
        String tail = " " + tier + "/" + max + " - " + cost;
        return fitHalf(DojoCatalog.upgradeName(up) + tail, shortUpgradeName(up) + tail);
    }

    /** 4.8.11 (C): How to earn points, the Upgrades tab's section (the ledger, unchanged, off the buy page). */
    static final String PAGE_EARN = "dojo_earn";

    static void openEarn(ServerPlayer player, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub(PAGE_EARN, notice);
        DojoCatalog.Earn host = DojoCatalog.Earn.HOST;
        DojoCatalog.Earn train = DojoCatalog.Earn.TRAINING;
        spec.line(UltraStyle.header("How to earn points"));
        if (d != null) {
            spec.line(UltraStyle.labelValue("Dojo Points", String.valueOf(d.points)));
        }
        spec.line(UltraStyle.labelValue("Host a spar", "+" + host.points + " (" + host.dailyCap + " a day)"))
                .line(UltraStyle.labelValue("Train a disciple", "+" + train.points + " (" + train.dailyCap + " a day)"))
                .line(UltraStyle.labelValue("Disciple milestone", "+" + DojoCatalog.Earn.MILESTONE.points))
                .line(UltraStyle.labelValue("War bout won", "+" + DojoCatalog.Earn.WAR_BOUT.points) + UltraStyle.LABEL
                        + ", " + UltraStyle.labelValue("war won", "+" + DojoCatalog.Earn.WAR_WIN.points))
                .buttonsAfterLines();
        yourDojosRow(spec, player);
        // 4.8.11 (addendum 4): the ledger and nothing else; the section row is on the Upgrades tab page only.
        spec.back();
        spec.send(player);
    }

    /**
     * 4.7.85: an upgrade's label in a three-column cell: "Training hall - 30" ({@code dash}) or "Training hall: 30",
     * "(max)" at the top; a short name when the full one doesn't fit ("Balcony: 120").
     */
    static String upgradeLabel(String up, int cost, boolean dash) {
        String tail = cost < 0 ? " (max)" : (dash ? " - " : ": ") + cost;
        return fitCol3(DojoCatalog.upgradeName(up) + tail, shortUpgradeName(up) + tail);
    }

    /** 4.7.85: a short upgrade name for a narrow button. */
    static String shortUpgradeName(String up) {
        return switch (up == null ? "" : up) {
            case DojoCatalog.SPECTATOR -> "Balcony";
            case DojoCatalog.QUARTERS -> "Quarters";
            case DojoCatalog.CAPACITY -> "Disciples";
            case DojoCatalog.GARDEN -> "Garden";
            case DojoCatalog.MEDITATION -> "Meditation";
            case DojoCatalog.ARENA -> "Rings";
            default -> DojoCatalog.upgradeName(up);
        };
    }

    /**
     * Body rows the upgrade pictures take (Now, After, Where side by side). 4.7.84 (DJ-4): 7, was 10. 4.7.85: 5, on
     * the right 60% of the body ({@link #PICTURE_SIDE}) with the name, Now, After, Cost and the balance on the left;
     * the pictures are as tall as 5 rows allow (about 77 x 64 px each).
     */
    static final int PICTURE_ROWS = 5;
    /** 4.7.85: share of the body width (thousandths) the upgrade pictures take on the right. */
    static final int PICTURE_SIDE = 600;
    /** 4.7.85: body rows the dojo's floor plan takes beside the Home stats and the Upgrades earn list. Was 7. */
    static final int PLAN_ROWS = 6;

    /** One floor of {@link DojoWorld#mapLines}: the upper floor (mezzanine) or the ground floor, with its heading. */
    static List<String> floorOf(List<String> map, boolean upper) {
        int ground = map.size();
        for (int i = 0; i < map.size(); i++) {
            if (UltraStyle.plain(map.get(i)).equals(DojoWorld.GROUND_FLOOR)) {
                ground = i;
                break;
            }
        }
        return upper ? map.subList(0, ground) : map.subList(ground, map.size());
    }

    static String rings(int n) {
        return n == 1 ? "1 ring" : n + " rings";
    }

    /** The hall as it is now, in words: its look and its rings. */
    static String hallLine(Dojo d) {
        int rings = DojoService.arenas(d);
        return DojoCatalog.lookName(com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d).tier) + ", " + rings + " of "
                + DojoCatalog.MAX_ARENAS + " rings";
    }

    /**
     * 4.8.4: the hall's look, the share of all upgrade tiers the dojo owns, and the share the next look needs
     * ("refined, 41% of upgrades - masterwork at 67%").
     */
    static String hallPercentLine(Dojo d) {
        com.dbzlegacy.adaptivedifficulty.dojo.DojoState s = com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d);
        int pct = s.percent();
        int next = DojoCatalog.nextHallPercent(pct);
        return DojoCatalog.lookName(s.tier) + ", " + pct + "% of upgrades - "
                + (next < 0 ? "the top look" : DojoCatalog.lookName(s.tier + 1) + " at " + next + "%");
    }

    /**
     * The dojo's floor plan on the right of {@code text} for LM clients that draw pictures (nothing else changes on
     * the page); KaiPath and older clients get the text lines alone.
     */
    static void hallPlan(UltraScreenSpec spec, ServerPlayer player, Dojo d, List<String> text) {
        hallPlan(spec, player, d, text, PLAN_ROWS);
    }

    /**
     * 4.8.11 (C): the Upgrades plan is shorter than Home's (its text is two lines). Addendum 7: 4 rows, was 5, for the
     * eight upgrade buttons (four rows) and How to earn points within 300 px.
     */
    static final int UPGRADES_PLAN_ROWS = 4;

    static void hallPlan(UltraScreenSpec spec, ServerPlayer player, Dojo d, List<String> text, int rows) {
        com.google.gson.JsonArray plan = com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesPictures(player)
                ? com.dbzlegacy.adaptivedifficulty.dojo.DojoPictures.plan(com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d))
                : new com.google.gson.JsonArray();
        if (plan.size() > 0) {
            spec.pictures(text, rows, 400, plan);
        } else {
            for (String l : text) {
                spec.line(l);
            }
        }
    }

    /**
     * One upgrade: what it builds (Now, After, Where on LM clients; the text map otherwise), the cost, buy, visit.
     * 4.7.84 (DJ-4): LM picture clients get the pictures without the duplicate text map.
     */
    static void openUpgrade(ServerPlayer player, String up, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub("dojo_up:" + up, notice);
        if (d == null || !DojoCatalog.UPGRADES.contains(up)) {
            spec.line(UltraStyle.LABEL + "Pick an upgrade from the list.").buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        int t = DojoService.tier(d, up);
        int cost = DojoCatalog.cost(up, t);
        boolean maxed = cost < 0;
        boolean manage = DojoService.canManage(player.m_20148_(), d);
        // 4.7.85: one line of what it builds, then a short card (name, Now, After, Cost, your balance) that sits
        // beside the pictures on LM clients, then one line: the warning before a buy, or why you can't buy.
        spec.line(UltraStyle.VALUE + DojoCatalog.upgradeWhat(up, t));
        List<String> card = new ArrayList<>();
        card.add(UltraStyle.header(DojoCatalog.upgradeName(up)));
        String refit = null;
        // 4.8.4 (Part F): the hall's look follows the share of all upgrade tiers owned, so any purchase can refit it.
        com.dbzlegacy.adaptivedifficulty.dojo.DojoState hallNow = com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d);
        int hallAfter = maxed ? hallNow.tier : hallNow.next(up).tier;
        if (hallAfter > hallNow.tier) {
            refit = UltraStyle.LABEL + "This upgrade refits the whole hall in the " + DojoCatalog.lookName(hallAfter)
                    + " look.";
        }
        if (DojoCatalog.ARENA.equals(up)) {
            card.add(UltraStyle.labelValue("Now", rings(t) + ", " + DojoCatalog.lookName(hallNow.tier) + " hall"));
            if (!maxed) {
                card.add(UltraStyle.labelValue("After", rings(t + 1) + ", " + DojoCatalog.lookName(hallAfter)
                        + " hall"));
            }
        } else if (DojoCatalog.CAPACITY.equals(up)) {
            card.add(UltraStyle.labelValue("Now", DojoCatalog.disciplesAllowed(t) + " disciples"));
            if (!maxed) {
                card.add(UltraStyle.labelValue("After", DojoCatalog.disciplesAllowed(t + 1) + " disciples"));
            }
        } else {
            card.add(UltraStyle.labelValue("Now", DojoCatalog.lookName(DojoCatalog.lookTier(up, t))));
            if (!maxed) {
                card.add(UltraStyle.labelValue("After", DojoCatalog.lookName(DojoCatalog.lookTier(up, t + 1))
                        + " look"));
            }
        }
        int need = maxed ? 0 : Math.max(0, cost - d.points);
        if (!maxed) {
            card.add(UltraStyle.labelValue("Cost", cost + " points"));
            card.add(UltraStyle.labelValue("You have", String.valueOf(d.points)));
        }
        // 4.8.4 (H): a fully built track shows its part alone at the level it has (one close-up), not the whole hall
        // map; a track with tiers left keeps Now/After/Where. Text clients keep the map; capacity has no picture.
        com.google.gson.JsonArray pics = !com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesPictures(player)
                ? new com.google.gson.JsonArray()
                : maxed ? com.dbzlegacy.adaptivedifficulty.dojo.DojoPictures.maxed(
                        com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d), up)
                : com.dbzlegacy.adaptivedifficulty.dojo.DojoPictures.upgrade(com.dbzlegacy.adaptivedifficulty.dojo.DojoState.of(d), up);
        if (pics.size() > 0) {
            // LM clients: what this builds before and after, and where it goes in the hall (green), beside the card;
            // a maxed track: the built part alone.
            spec.pictures(card, PICTURE_ROWS, PICTURE_SIDE, pics);
        } else {
            for (String l : card) {
                spec.line(l);
            }
            if (!DojoCatalog.CAPACITY.equals(up)) {
                List<String> map = DojoWorld.mapLines(d, up, !maxed);
                if (maxed) {
                    // 4.8.4: nothing left to build, so no star: just the floor this part is on (the page fits 300 px).
                    map = floorOf(map, DojoCatalog.SPECTATOR.equals(up));
                } else {
                    spec.line(UltraStyle.LABEL + "Map: the starred part is the one this builds.");
                }
                for (String l : map) {
                    spec.line(l);
                }
            }
        }
        boolean canBuy = !maxed && manage && d.points >= cost;
        // 4.8.6 (B): the builds this purchase would destroy, before the Buy button (nothing at risk: no line). A
        // whole-hall warning takes the refit line's place and keeps its look.
        String risk = canBuy ? buildWarning(player, d, com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.upgradeKey(up),
                "upgrade") : null;
        if (risk != null && refit != null && risk.startsWith("This upgrade refits the whole hall,")) {
            risk = risk.replace("refits the whole hall,", "refits the whole hall in the " + DojoCatalog.lookName(hallAfter)
                    + " look,");
            refit = null;
        }
        if (refit != null) {
            spec.line(refit);
        }
        if (risk != null) {
            spec.line(UltraStyle.notice(risk));
        }
        if (maxed) {
            spec.line(UltraStyle.LABEL + "Fully built. Nothing more to buy here.");
        } else if (!manage) {
            spec.line(UltraStyle.LABEL + "Only the master or an elite can buy upgrades.");
        } else if (need > 0) {
            int spars = (need + DojoCatalog.Earn.HOST.points - 1) / DojoCatalog.Earn.HOST.points;
            spec.line(UltraStyle.LABEL + "Your dojo needs " + need + " more points: about " + spars
                    + (spars == 1 ? " hosted spar." : " hosted spars."));
        } else {
            spec.line(UltraStyle.LABEL + "Points are spent at once. An upgrade can't be undone.");
        }
        spec.buttonsAfterLines();
        if (canBuy) {
            spec.buttonLeft("do:dojo_buy:" + up, UltraStyle.confirm("Buy for " + cost + " points"),
                    UltraStyle.STYLE_CONFIRM);
        } else {
            spec.lockedButton(maxed ? "Fully upgraded" : "Buy for " + cost + " points");
        }
        spec.buttonRight("do:dojo_visit:" + d.masterUuid, "Visit dojo", UltraStyle.STYLE_NORMAL).rowGap();
        if (!maxed && manage && d.points < cost) {
            spec.offerGetMore(UltraStyle.Shortfall.DOJO_POINTS, null);   // 4.7.85 (N6)
        }
        yourDojosRow(spec, player);
        // 4.8.11 (addendum 2): no section row on an upgrade's page, rings and capacity included; every detail page has
        // the same shape and none links the earn ledger (it lives on How to earn points, the Upgrades tab's section).
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.6 (B): the warning body for buying {@code key} on {@code d} (cached check), or null when none of the
     * master's builds is at risk. What the page shows is stashed for the buy's re-check.
     */
    static String buildWarning(ServerPlayer player, Dojo d, String key, String what) {
        com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.Risk r =
                com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.check(player.m_20194_(), d, key);
        com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.shown(player, d, key, r);
        return com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.warning(r, what,
                DojoService.isMaster(player.m_20148_(), d));
    }

    // ------------------------------------------------------------------ style and bonus

    /** 4.8.11: bonuses a Style and bonus page shows (two, and More bonuses in the row's third cell). */
    static final int BONUS_SHOWN = 2;

    static void openStyle(ServerPlayer player, String notice) {
        openStyle(player, 0, notice);
    }

    /**
     * 4.7.84 (DJ-5): the style and the bonus. 4.8.11: one page for both, no separate style picker. With a style: its
     * bonuses three a page (each opens its Buy ask), then the other styles (each opens its Change style ask); six
     * buttons. Before the first pick: the four styles with what each covers; a tap picks it at once (free, as the old
     * picker did). This page is under Dojo settings (Home tab).
     */
    static void openStyle(ServerPlayer player, int page, String notice) {
        Dojo d = viewed(player);
        if (d == null) {
            noDojo(dojoSub(PAGE_STYLE, notice), player, "You're not in a dojo yet. Join one or found your own on the"
                    + " Dojo Home tab.");
            return;
        }
        boolean master = DojoService.isMaster(player.m_20148_(), d);
        DojoCatalog.Style style = DojoCatalog.Style.of(d.style);
        DojoCatalog.Bonus active = DojoCatalog.bonus(d.bonus);
        long cd = DojoService.bonusCooldownLeft(d);
        List<DojoCatalog.Bonus> all = style == null ? List.of() : DojoCatalog.bonuses(style);
        int pages = UltraPickHelper.pageCount(all.size(), BONUS_SHOWN);
        int pg = UltraPickHelper.clampPage(page, pages);
        UltraScreenSpec spec = dojoSub(UltraPickHelper.pageArg(PAGE_STYLE, pg), notice);
        spec.line(UltraStyle.labelValue("Style", style == null ? "not picked yet" : style.label + " (" + style.covers
                        + ")"))
                .line(UltraStyle.labelValue("Bonus", active == null ? "none" : active.name() + ": " + active.description()));
        if (!master) {
            spec.line(UltraStyle.LABEL + "Only the master picks the style and the bonus.");
        }
        if (style == null) {
            styleFirstPick(spec, player, d, master);
            return;
        }
        long idCd = DojoService.identityCooldownLeft(d);
        if (cd > 0L) {
            spec.line(UltraStyle.LABEL + "You can change the bonus in " + DojoService.daysText(cd) + ".");
        }
        // 4.8.11: what a style change costs and ends is said on its ask page, before the click.
        spec.line(UltraStyle.header("Bonuses for " + style.label + " - " + DojoCatalog.BONUS_COST + " points each"
                + (pages > 1 ? ", " + (pg + 1) + " of " + pages : "")));
        spec.buttonsAfterLines();
        int placed = 0;
        for (DojoCatalog.Bonus b : UltraPickHelper.pageSlice(all, BONUS_SHOWN, pg)) {
            boolean can = master && !b.id().equals(d.bonus) && cd <= 0L && d.points >= DojoCatalog.BONUS_COST;
            String label = b.id().equals(d.bonus)
                    ? fitCol3("Active: " + b.name(), b.name() + " (active)",
                            b.name().replace(" tradition", "").replace(" focus", "") + " (active)")
                    : fitCol3(b.name(), b.name().replace(" tradition", ""));
            col3(spec, placed++, can ? "page:dojo_bonus_ask:" + b.id() : null, label, UltraStyle.STYLE_NORMAL);
        }
        if (pages > 1) {
            // the row's third cell turns the page (wrapping), so the bonuses need no pager row
            col3(spec, 2, "page:" + UltraPickHelper.pageArg(PAGE_STYLE, (pg + 1) % pages), "More bonuses",
                    UltraStyle.STYLE_NORMAL);
        }
        if (placed > 0) {
            spec.rowGap();
        }
        // The other three styles, each to its Change style ask (dim with why when it can't change now). One wording for
        // the row: "Change to X" when every one fits its cell, else "To X".
        boolean longForm = true;
        for (DojoCatalog.Style s : DojoCatalog.Style.values()) {
            longForm &= s == style || UltraStyle.textWidthPx("Change to " + s.label) <= COL3_LABEL_PX;
        }
        int col = 0;
        for (DojoCatalog.Style s : DojoCatalog.Style.values()) {
            if (s == style) {
                continue;
            }
            String why = !master ? null : idCd > 0L ? DojoService.cooldownText(idCd)
                    : d.points < DojoCatalog.STYLE_CHANGE_COST ? "needs " + DojoCatalog.STYLE_CHANGE_COST : null;
            String label = why == null ? fitCol3((longForm ? "Change to " : "To ") + s.label, s.label)
                    : fitCol3(s.label + " - " + why, s.label);
            col3(spec, col++, master && why == null ? "page:dojo_style_ask:" + s.name() : null, label,
                    UltraStyle.STYLE_NORMAL);
        }
        spec.rowGap();
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.11: Style and bonus before the first pick: what each style covers, then the four styles. The first pick is
     * free and applies at once (4.8.6 B: any style rebuilds the whole plot the same way, so one build check covers every
     * button and is stashed for each).
     */
    static void styleFirstPick(UltraScreenSpec spec, ServerPlayer player, Dojo d, boolean master) {
        spec.line(UltraStyle.header("Pick a style (free)"));
        for (DojoCatalog.Style s : DojoCatalog.Style.values()) {
            spec.line(UltraStyle.labelValue(s.label, s.covers));
        }
        if (master) {
            com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.Risk r = com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk
                    .check(player.m_20194_(), d, com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.styleKey(
                            DojoCatalog.Style.values()[0].name()));
            for (DojoCatalog.Style s : DojoCatalog.Style.values()) {
                com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.shown(player, d,
                        com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.styleKey(s.name()), r);
            }
            String risk = com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.warning(r, "style change", true);
            if (risk != null) {
                spec.line(UltraStyle.notice(risk));
            }
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (DojoCatalog.Style s : DojoCatalog.Style.values()) {
            boolean left = placed % 2 == 0;
            if (!master) {
                if (left) {
                    spec.lockedButton(s.label);
                } else {
                    spec.lockedButtonRight(s.label);
                }
            } else if (left) {
                spec.buttonLeft("do:dojo_style:" + s.name(), s.label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight("do:dojo_style:" + s.name(), s.label, UltraStyle.STYLE_NORMAL);
            }
            if (!left) {
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.7.73: changing style ends the paid bonus; 4.7.84 (DJ-5) says the total to switch and get a bonus back. */
    static void openStyleAsk(ServerPlayer player, String styleId, String notice) {
        Dojo d = viewed(player);
        DojoCatalog.Style to = DojoCatalog.Style.of(styleId);
        UltraScreenSpec spec = dojoSub("dojo_style_ask:" + styleId, notice);   // 4.8.6 (B): a refused change says why
        if (d == null || to == null || !DojoService.isMaster(player.m_20148_(), d)) {
            spec.line(UltraStyle.LABEL + "Only your dojo's master can change its style.").buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        DojoCatalog.Bonus active = DojoCatalog.bonus(d.bonus);
        boolean first = d.style == null || d.style.isBlank();
        spec.line(UltraStyle.header("Change style to " + to.label + "?"))
                .line(UltraStyle.labelValue("New style", to.label + " (" + to.covers + ")"));
        if (!first) {
            spec.line(UltraStyle.LABEL + "Changing style costs " + DojoCatalog.STYLE_CHANGE_COST + " Dojo Points.");
        }
        if (active != null) {
            spec.line(UltraStyle.dangerLine("Your " + active.name() + " bonus ends now."))
                    .line(UltraStyle.LABEL + "Its " + DojoCatalog.BONUS_COST + " Dojo Points are not refunded.");
        }
        spec.line(UltraStyle.LABEL + "A new bonus costs " + DojoCatalog.BONUS_COST + " more, and you can buy it right"
                + " away.");
        if (!first) {
            spec.line(UltraStyle.VALUE + "Total to switch and get a bonus back: " + (DojoCatalog.STYLE_CHANGE_COST
                            + DojoCatalog.BONUS_COST) + " Dojo Points (you have " + d.points + ").")
                    .line(UltraStyle.LABEL + "After this, the name, style and banner are locked for 12 hours.");
        }
        String blocked = first ? null : DojoService.identityChangeProblem(d, DojoCatalog.STYLE_CHANGE_COST);
        if (blocked == null) {
            // 4.8.6 (B): a new style rebuilds the whole plot; warn when the master's builds stand in it
            String risk = buildWarning(player, d, com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.styleKey(
                    to.name()), "style change");
            if (risk != null) {
                spec.line(UltraStyle.notice(risk));
            }
        }
        spec.buttonsAfterLines();
        if (blocked != null) {
            long cd = DojoService.identityCooldownLeft(d);
            spec.lockedButton(cd > 0L ? "Changes again in " + DojoService.cooldownText(cd)
                    : "Needs " + DojoCatalog.STYLE_CHANGE_COST + " points").rowGap();
            if (cd <= 0L) {
                spec.offerGetMore(UltraStyle.Shortfall.DOJO_POINTS, null);   // 4.7.85 (N6)
            }
        } else if (first) {
            spec.button("do:dojo_style:" + to.name(), UltraStyle.confirm("Use this style"), UltraStyle.STYLE_CONFIRM)
                    .rowGap();
        } else {
            String label = "Change style for " + DojoCatalog.STYLE_CHANGE_COST + " points";
            spec.button("do:dojo_style:" + to.name(), active != null ? UltraStyle.danger(label) : UltraStyle.confirm(label),
                    active != null ? UltraStyle.STYLE_DANGER : UltraStyle.STYLE_CONFIRM).rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.7.73: a bonus spends Dojo Points and locks the choice for a week; say both before the click. */
    static void openBonusAsk(ServerPlayer player, String bonusId) {
        Dojo d = viewed(player);
        DojoCatalog.Bonus b = DojoCatalog.bonus(bonusId);
        UltraScreenSpec spec = dojoSub("dojo_bonus_ask:" + bonusId, null);
        if (d == null || b == null || !DojoService.isMaster(player.m_20148_(), d)) {
            spec.line(UltraStyle.LABEL + "Only your dojo's master can pick its bonus.").buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        long days = DojoCatalog.BONUS_COOLDOWN_MS / DojoService.DAY_MS;
        DojoCatalog.Bonus active = DojoCatalog.bonus(d.bonus);
        spec.line(UltraStyle.header("Buy " + b.name() + "?"))
                .line(UltraStyle.LABEL + b.description())
                .line(UltraStyle.labelValue("Cost", DojoCatalog.BONUS_COST + " Dojo Points (you have " + d.points + ")"))
                .line(UltraStyle.LABEL + "After this the bonus can't change for " + days + " days.");
        if (active != null) {
            spec.line(UltraStyle.dangerLine("It replaces " + active.name() + "."));
        }
        spec.buttonsAfterLines();
        if (d.points >= DojoCatalog.BONUS_COST) {
            spec.button("do:dojo_bonus:" + b.id(), UltraStyle.confirm("Buy for " + DojoCatalog.BONUS_COST + " points"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        } else {
            spec.lockedButton("Needs " + DojoCatalog.BONUS_COST + " points").rowGap();
            spec.offerGetMore(UltraStyle.Shortfall.DOJO_POINTS, null);   // 4.7.85 (N6)
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    // ------------------------------------------------------------------ members

    /**
     * 4.7.84 (DJ-2): one Members page for "Roster and bonds" and "Members and elites", with a pager. 4.8.8 (B1, B2):
     * the only Members page. The master's name buttons open each member's page (promote, demote and war rights live
     * there); everyone else sees the names dim. Elites are marked; every disciple carries the title "Disciple of X"
     * (owner pick b). Previous members is one tap away.
     */
    static void openMembers(ServerPlayer player, int page, String notice) {
        Dojo d = viewed(player);
        if (d == null) {
            noDojo(dojoSub(PAGE_MEMBERS, notice), player, "You're not in a dojo yet. Join one or found your own on the"
                    + " Dojo Home tab.");
            return;
        }
        boolean master = DojoService.isMaster(player.m_20148_(), d);
        List<String> disciples = DojoService.disciples(d);
        int pages = UltraPickHelper.pageCount(disciples.size(), MEMBERS_SHOWN);
        int pg = UltraPickHelper.clampPage(page, pages);
        UltraScreenSpec spec = dojoSub(UltraPickHelper.pageArg(PAGE_MEMBERS, pg), notice);
        int count = 1 + disciples.size();
        spec.line(UltraStyle.labelValue("Members", count + " of " + (1 + DojoCatalog.disciplesAllowed(
                        DojoService.tier(d, DojoCatalog.CAPACITY))) + " - master " + d.masterName + (master ? " (you)" : "")
                        + (pages > 1 ? " - page " + (pg + 1) + " of " + pages : "")))
                // 4.8.4 (I): the master reads what a name tap does in the same two lines (the page fits 300 px).
                // 4.8.8 (B1): a name tap always opens that member's page; promote and demote live there.
                .line(UltraStyle.LABEL + (master && !disciples.isEmpty()
                        ? "Tap a name to open their page. You make elites and step them down there."
                        : "Elites (" + DojoCatalog.MAX_ELITES + " at most) can buy upgrades and declare wars. Disciples"
                                + " carry the title Disciple of " + d.name + "."));
        if (disciples.isEmpty()) {
            spec.line(UltraStyle.LABEL + (master ? "No disciples yet. Tap Recruit disciples to invite online players."
                    : "No disciples yet."));
        }
        spec.buttonsAfterLines();
        List<String> shown = UltraPickHelper.pageSlice(disciples, MEMBERS_SHOWN, pg);
        // 4.8.8 (B1): two names a row. For the master each name opens the member page (whatever their status); no
        // action sits on the row. Everyone else sees the names dim.
        int placed = 0;
        for (String u : shown) {
            String label = UltraStyle.buttonText(DojoService.nameOf(u) + (d.elites.contains(u) ? " (elite)" : ""));
            boolean left = placed % 2 == 0;
            if (master && left) {
                spec.buttonLeft("page:" + PAGE_MEMBER + u, label, UltraStyle.STYLE_NORMAL);
            } else if (master) {
                spec.buttonRight("page:" + PAGE_MEMBER + u, label, UltraStyle.STYLE_NORMAL);
            } else if (left) {
                spec.lockedButton(label);
            } else {
                spec.lockedButtonRight(label);
            }
            if (!left) {
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        pager(spec, PAGE_MEMBERS, pg, pages);
        // 4.8.11: four names, then Recruit disciples (master) and Previous members: six buttons at most. Masters &
        // Disciples is on Home.
        if (master) {
            // 4.8.4 (N3): straight to Masters & Disciples > Recruit (the invite flow is unchanged).
            spec.buttonLeft("page:pick_apprentice", UltraStyle.confirm("Recruit disciples"), UltraStyle.STYLE_CONFIRM);
            spec.buttonRight("page:" + PAGE_PREVIOUS, "Previous members", UltraStyle.STYLE_NORMAL).rowGap();
        } else {
            spec.button("page:" + PAGE_PREVIOUS, "Previous members", UltraStyle.STYLE_NORMAL).rowGap();
        }
        yourDojosRow(spec, player);
        sectionRow(spec, "page:" + PAGE_MEMBERS, HOME_SECTIONS);
        spec.back();
        spec.send(player);
    }

    /**
     * 4.8.4 (I): "Make X an elite?". Says what an elite can do, and when a rule blocks it (two elites already, the 3-day
     * wait, not your disciple) says why on the page with the confirm dim. The rules are
     * {@link DojoService#promoteProblem}, the same {@link DojoService#promote} applies. 4.8.8 (B1): opened from
     * the member page (the only promote control); Back returns there, and so does a promote that worked.
     */
    static void openPromoteAsk(ServerPlayer player, String uuid, String notice) {
        Dojo d = viewed(player);
        String u = uuid == null ? "" : uuid.trim();
        String why = DojoService.promoteProblem(player, u);
        UltraScreenSpec spec = dojoSub(PAGE_PROMOTE_ASK + u, why != null && why.equals(notice) ? null : notice);
        if (d == null || !DojoService.isMaster(player.m_20148_(), d) || !DojoService.disciples(d).contains(u)) {
            spec.line(UltraStyle.LABEL + "Only the master manages members, and only their own disciples.")
                    .buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        String name = DojoService.nameOf(u);
        spec.line(UltraStyle.header("Make " + name + " an elite?"))
                .line(UltraStyle.labelValue("Elites now", d.elites.size() + " of " + DojoCatalog.MAX_ELITES))
                .line(UltraStyle.LABEL + "An elite can spend the dojo's points on upgrades and declare wars. You can"
                        + " step them down later on their page.");
        if (why != null) {
            spec.line(UltraStyle.dangerLine(why));
        }
        spec.buttonsAfterLines();
        // 4.8.8 (B1, B6): one verb, "Make elite", here and on the member page. Back is the member page, so no "View
        // their page" button.
        if (why == null) {
            spec.buttonLeft("do:" + ACT_PROMOTE_LIST + ":" + u, UltraStyle.confirm("Make elite"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        } else {
            spec.lockedButton(d.elites.size() >= DojoCatalog.MAX_ELITES ? "Make elite - 2 already"
                    : "Make elite - not yet").rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.7.84 (DJ-2): one disciple (master only): elite or not, war rights for an elite, time in the dojo. */
    static void openMember(ServerPlayer player, String uuid, String notice) {
        Dojo d = viewed(player);
        String u = uuid == null ? "" : uuid.trim();
        UltraScreenSpec spec = dojoSub(PAGE_MEMBER + u, notice);
        if (d == null || !DojoService.isMaster(player.m_20148_(), d) || !DojoService.disciples(d).contains(u)) {
            spec.line(UltraStyle.LABEL + "Only the master manages members, and only their own disciples.")
                    .buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        String name = DojoService.nameOf(u);
        boolean elite = d.elites.contains(u);
        Long joined = d.joinedAt.get(u);
        long inDojo = joined == null || joined <= 0L ? -1L : System.currentTimeMillis() - joined;
        spec.line(UltraStyle.header(name + (elite ? " (elite)" : "")))
                .line(UltraStyle.labelValue("Title", "Disciple of " + d.name))
                .line(UltraStyle.labelValue("In the dojo", inDojo < 0L ? "since the dojo began"
                        : DojoService.daysText(Math.max(60_000L, inDojo))));
        if (elite) {
            spec.line(UltraStyle.LABEL + "An elite's war needs your sign-off unless you give them war rights.");
        } else {
            spec.line(UltraStyle.LABEL + "An elite needs " + (DojoCatalog.ELITE_MIN_MS / DojoService.DAY_MS)
                    + " days in the dojo first. Elites can buy upgrades and declare wars.");
        }
        spec.buttonsAfterLines();
        if (elite) {
            spec.buttonLeft("do:dojo_demote:" + u, UltraStyle.danger("Step down"), UltraStyle.STYLE_DANGER);
            spec.buttonRight("do:dojo_warrights:" + u, UltraStyle.toggle("War rights", d.warRights.contains(u)),
                    UltraStyle.STYLE_NORMAL).rowGap();
        } else {
            // 4.8.8 (B1): Make elite opens the confirm page with the rules (the reason shows there when a rule blocks
            // it); a promote that works lands back here.
            spec.buttonLeft("page:" + PAGE_PROMOTE_ASK + u, "Make elite", UltraStyle.STYLE_NORMAL);
            spec.lockedButtonRight("War rights - elites only").rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.8.8 (B2): Previous members rows a page shows (the heading lines come first), so the page fits 300 px. */
    static final int PREVIOUS_SHOWN = 8;

    /**
     * 4.8.8 (B2): who left the viewed dojo this season, with what they earned for it (the list the old "Dojo members"
     * toggle page had), one tap from Members. Replaces the old your-dojo / mentor's-dojo toggle page.
     */
    static void openPreviousMembers(ServerPlayer player, String notice) {
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoSub(PAGE_PREVIOUS, notice);
        if (d == null) {
            noDojo(spec, player, "You're not in a dojo yet. Join one or found your own on the Dojo Home tab.");
            return;
        }
        List<String> lines = com.dbzlegacy.adaptivedifficulty.sparring.DojoRankings.previousMemberLinesOf(d.masterUuid);
        int rows = 0;
        for (String l : lines) {
            if (l == null || l.isBlank()) {
                continue;
            }
            boolean row = UltraStyle.plain(l).startsWith("#");
            if (row && ++rows > PREVIOUS_SHOWN) {
                continue;
            }
            spec.line(l);
        }
        spec.buttonsAfterLines();
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    // ------------------------------------------------------------------ wars

    /** 4.8.15: the Wars tab Record value: wins, losses, and today's counted wins against the daily cap. */
    public static String warRecordValue(DojoStore.Dojo d, long now) {
        return d.warWins + " won, " + d.warLosses + " lost - wins today " + DojoService.warWinsToday(d, now) + "/"
                + DojoCatalog.WAR_WINS_DAILY_CAP;
    }

    static void openWars(ServerPlayer player, String notice) {
        DojoWar.prune();
        Dojo d = viewed(player);
        UltraScreenSpec spec = dojoBase(TAB_WARS, TAB_WARS, notice);
        if (d == null) {
            noDojo(spec, player, "Wars are fought between dojos. Join or found one first.");
            return;
        }
        UUID me = player.m_20148_();
        boolean manage = DojoService.canManage(me, d);
        boolean master = DojoService.isMaster(me, d);
        // 4.7.84 (DJ-6): a war in sign-up is a card at the top: the countdown, who signed up, Join and Refresh.
        DojoStore.WarRecord signup = DojoWar.signupFor(d.masterUuid);
        if (signup != null) {
            boolean ours = signup.fromDojo.equals(d.masterUuid);
            String vs = ours ? signup.toName : signup.fromName;
            spec.line(UltraStyle.header("War starting!"))
                    // 4.8.8: "vs Them - bracket. Sign-up closes in 0:50." on one line (the page fits 300 px).
                    .line(UltraStyle.VALUE + "vs " + vs + UltraStyle.LABEL + " - "
                            + ("GAUNTLET".equals(signup.format) ? "gauntlet" : "bracket") + ". Sign-up closes in "
                            + BoardSpar.clock(DojoWar.signupLeftMs(signup.id)) + ".")
                    // 4.8.8: one line (the page fits 300 px with the card, a past war and Your dojos).
                    .line(UltraStyle.LABEL + "Signed up: " + DojoWar.signedCount(signup.id, d.masterUuid)
                            + " yours, " + DojoWar.signedCount(signup.id, ours ? signup.toDojo : signup.fromDojo)
                            + " theirs. None at all calls it off.");
        }
        // 4.8.8: what a war is only while the page lists no war (the record alone keeps the page in 300 px).
        List<DojoStore.WarRecord> listed = DojoWar.warsOf(d.masterUuid);
        spec.line(UltraStyle.labelValue("Record", warRecordValue(d, System.currentTimeMillis()))
                + (signup == null
                && listed.isEmpty() ? UltraStyle.LABEL + " - a war is a knockout tournament between two dojos, won bout"
                + " by bout by KO or ring-out." : ""));
        // GuiKit 4.7.81: the buttons carry short action labels (a 24-character dojo name cut "Accept vs ..."), so the
        // open wars are named in lines, in the same order as their button rows. 4.7.84: at most 2 open wars and 3 past.
        List<DojoStore.WarRecord> wars = DojoWar.warsOf(d.masterUuid);
        List<DojoStore.WarRecord> open = new ArrayList<>();
        List<DojoStore.WarRecord> past = new ArrayList<>();
        // With the sign-up card on top, one open war and one past war (4.8.8: was two; with Your dojos the page went
        // past 300 px), so the page stays within its height. 4.8.11: six buttons at most: the sign-up card's two, two
        // a war still open, one a past war (up to three), in that order.
        int openCap = signup == null ? 2 : 1;
        for (DojoStore.WarRecord w : wars) {
            if (signup != null && w.id.equals(signup.id)) {
                continue;                                   // the card above shows it
            }
            if (("PENDING_SIGNOFF".equals(w.status) || "CHALLENGED".equals(w.status) || "RUNNING".equals(w.status))
                    && open.size() < openCap) {
                open.add(w);
            }
        }
        int pastCap = Math.min(signup == null ? 3 : 1, WAR_BUTTONS - (signup == null ? 0 : 2) - 2 * open.size());
        for (DojoStore.WarRecord w : wars) {
            boolean isOpen = "PENDING_SIGNOFF".equals(w.status) || "CHALLENGED".equals(w.status)
                    || "RUNNING".equals(w.status);
            if (!isOpen && (signup == null || !w.id.equals(signup.id)) && past.size() < pastCap) {
                past.add(w);
            }
        }
        for (DojoStore.WarRecord w : open) {
            spec.line(UltraStyle.VALUE + openWarLine(w, d, manage, master));
        }
        if (!past.isEmpty()) {
            spec.line(UltraStyle.header("Past wars"));
            int i = 0;
            for (DojoStore.WarRecord w : past) {
                // 4.8.8: one line a war: "1. vs Other Hall - won 2-1" (the score from this dojo's side).
                boolean ours = w.fromDojo.equals(d.masterUuid);
                spec.line(UltraStyle.VALUE + (++i) + ". vs " + (ours ? w.toName : w.fromName) + UltraStyle.LABEL + " - "
                        + ("DONE".equals(w.status) ? (d.masterUuid.equals(w.winnerDojo) ? "won " : "lost ")
                        + (ours ? w.fromScore + "-" + w.toScore : w.toScore + "-" + w.fromScore) : warStatus(w)));
            }
        }
        if (!manage) {
            spec.line(UltraStyle.LABEL + "Only the master or an elite can declare or accept a war.");
        }
        spec.buttonsAfterLines();
        if (signup != null) {
            if (DojoWar.signedUp(signup.id, me)) {
                spec.lockedButton("Signed up");
            } else {
                spec.buttonLeft("do:" + DojoWar.ACT_JOIN + ":" + signup.id, UltraStyle.confirm("Join the war"),
                        UltraStyle.STYLE_CONFIRM);
            }
            spec.buttonRight("page:" + TAB_WARS, "Refresh", UltraStyle.STYLE_NORMAL).rowGap();
        }
        for (DojoStore.WarRecord w : open) {
            if ("RUNNING".equals(w.status)) {
                spec.lockedButton(DojoWar.signedUp(w.id, me) ? "Signed up" : "Sign-up has closed");
                spec.buttonRight("page:dojo_war_view:" + w.id, "View the war", UltraStyle.STYLE_NORMAL).rowGap();
            } else if ("CHALLENGED".equals(w.status) && w.toDojo.equals(d.masterUuid) && manage) {
                spec.buttonLeft("do:" + DojoWar.ACT_ACCEPT + ":" + w.id, UltraStyle.confirm("Accept the war"),
                        UltraStyle.STYLE_CONFIRM);
                spec.buttonRight("do:" + DojoWar.ACT_DECLINE + ":" + w.id, "Turn it down", UltraStyle.STYLE_NORMAL)
                        .rowGap();
            } else if ("PENDING_SIGNOFF".equals(w.status) && master) {
                spec.buttonLeft("do:" + DojoWar.ACT_SIGNOFF + ":" + w.id, UltraStyle.confirm("Sign off the war"),
                        UltraStyle.STYLE_CONFIRM);
                spec.buttonRight("do:" + DojoWar.ACT_CANCEL + ":" + w.id, "Call it off", UltraStyle.STYLE_NORMAL)
                        .rowGap();
            } else {
                spec.lockedButton("PENDING_SIGNOFF".equals(w.status) ? "Awaiting sign-off" : "Waiting on them");
                if (manage && w.fromDojo.equals(d.masterUuid)) {
                    spec.buttonRight("do:" + DojoWar.ACT_CANCEL + ":" + w.id, "Call it off", UltraStyle.STYLE_NORMAL);
                }
                spec.rowGap();
            }
        }
        // 4.7.84 (DJ-7): past wars open their own page (the bracket and the winner), in the same order as the lines.
        // 4.8.8 (B3): "View the war", the one label for a war's page; the number matches the "1." / "2." of the
        // Past wars lines, so two past wars stay apart.
        int placed = 0;
        for (DojoStore.WarRecord w : past) {
            String action = "page:dojo_war_view:" + w.id;
            String label = past.size() > 1 ? "View the war - " + (placed + 1) : "View the war";
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(action, label, UltraStyle.STYLE_NORMAL).rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        // 4.8.11: Declare a war (dim unless you may) and Dojos by war wins are the Wars tab's sections.
        yourDojosRow(spec, player);
        warSections(spec, player, d, null);
        spec.back();
        spec.send(player);
    }

    /** 4.8.11: buttons the Wars page itself has at most (the sign-up card, open wars, past wars). */
    static final int WAR_BUTTONS = 6;

    /** 4.8.11: the Wars tab's section row; Declare a war is dim for a member who can't declare. */
    static void warSections(UltraScreenSpec spec, ServerPlayer player, Dojo d, String current) {
        if (d == null || !DojoService.canManage(player.m_20148_(), d)) {
            sectionRow(spec, current, WAR_SECTIONS, "page:dojo_war_pick");
        } else {
            sectionRow(spec, current, WAR_SECTIONS);
        }
    }

    /** One line for an open war: who it is against and what its button row does (same branches as openWars). */
    static String openWarLine(DojoStore.WarRecord w, Dojo d, boolean manage, boolean master) {
        boolean ours = w.fromDojo.equals(d.masterUuid);
        String vs = ours ? w.toName : w.fromName;
        if ("RUNNING".equals(w.status)) {
            return "In progress: " + vs + " - " + ("GAUNTLET".equals(w.format) ? "gauntlet" : "bracket");
        }
        if ("CHALLENGED".equals(w.status) && !ours) {
            return "Invite from " + vs + (manage ? " - accept or turn it down" : " - the master or an elite answers");
        }
        if ("PENDING_SIGNOFF".equals(w.status)) {
            return (master ? "Your elite declared on " + vs + " - needs your sign-off"
                    : "Declared on " + vs + " - waiting on the master's sign-off");
        }
        return "Declared on " + vs + " - waiting on them";
    }

    static String warStatus(DojoStore.WarRecord w) {
        return switch (w.status) {
            case "DONE" -> w.winnerName + " won " + w.fromScore + "-" + w.toScore;
            case "DECLINED" -> "turned down";
            case "EXPIRED" -> "expired";
            case "CANCELLED" -> "called off";
            default -> w.status.toLowerCase(Locale.ROOT);
        };
    }

    static void openWarPick(ServerPlayer player, int page, String notice) {
        Dojo mine = viewed(player);
        UltraScreenSpec spec = dojoSub(UltraPickHelper.pageArg("dojo_war_pick", page), notice);
        spec.line(UltraStyle.header("Declare a war"))
                .line(UltraStyle.LABEL + "Pick the dojo to declare war on. You choose the format on the next page.");
        List<Dojo> all = DojoService.byClout();
        all.remove(mine);
        if (all.isEmpty()) {
            spec.line(UltraStyle.LABEL + "No other dojos are open right now, so there's nobody to fight yet.");
        }
        // 4.8.2: each dojo's banner (its picked design, or its style's default): a line with the text, and the icon on
        // its button. 6 a page so the lines and buttons fit 300 px.
        int per = 6;
        int pages = Math.max(1, (all.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        for (int i = pg * per; i < Math.min(all.size(), (pg + 1) * per); i++) {
            Dojo d = all.get(i);
            String row = (i + 1) + ". " + d.name;
            spec.line(UltraStyle.VALUE + row + UltraStyle.LABEL + bannerTail(row, d));
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (int i = pg * per; i < Math.min(all.size(), (pg + 1) * per); i++) {
            Dojo d = all.get(i);
            String action = "page:dojo_war_fmt:" + d.masterUuid;
            String label = UltraStyle.clipPlain((i + 1) + ". " + d.name, UltraStyle.labelMaxWidth(UltraStyle.BTN_W) - 12);
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, UltraStyle.STYLE_NORMAL).icon(DojoFounding.bannerIcon(d));
            } else {
                spec.buttonRight(action, label, UltraStyle.STYLE_NORMAL).icon(DojoFounding.bannerIcon(d)).rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        pager(spec, "dojo_war_pick", pg, pages);
        yourDojosRow(spec, player);
        warSections(spec, player, mine, "page:dojo_war_pick");
        spec.back();
        spec.send(player);
    }

    static void openWarFormat(ServerPlayer player, String target, String notice) {
        Dojo them = DojoService.byMaster(target);
        UltraScreenSpec spec = dojoSub("dojo_war_fmt:" + target, notice);
        if (them == null) {
            spec.line(UltraStyle.header("War on a dojo"));
        } else {
            // 4.8.2: their banner (picked design or style default) as a picture beside the heading, and in words.
            spec.pictures(List.of(UltraStyle.header("War on " + them.name),
                    UltraStyle.labelValue("Their banner", DojoFounding.bannerText(them, 30))), 3, BANNER_SIDE,
                    DojoBannerEditor.preview(DojoFounding.bannerIcon(them)));
        }
        spec.line(UltraStyle.labelValue("Bracket", "single elimination; winners advance to the final"))
                .line(UltraStyle.labelValue("Gauntlet", "the winner stays on and faces the next fighter"))
                .line(UltraStyle.LABEL + "Once they accept, members of both dojos have " + (DojoWar.SIGNUP_MS / 1000L)
                        + " seconds to sign up on the Wars tab. With one fighter each, the war is a single bout.")
                .buttonsAfterLines();
        spec.buttonLeft("do:" + DojoWar.ACT_DECLARE + ":" + target + ":BRACKET", UltraStyle.confirm("Declare: bracket"),
                UltraStyle.STYLE_CONFIRM);
        spec.buttonRight("do:" + DojoWar.ACT_DECLARE + ":" + target + ":GAUNTLET",
                UltraStyle.confirm("Declare: gauntlet"), UltraStyle.STYLE_CONFIRM).rowGap();
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    static void openWarView(ServerPlayer player, String warId, String notice) {
        UltraScreenSpec spec = dojoSub("dojo_war_view:" + warId, notice);
        DojoStore.WarRecord w = DojoWar.byId(warId);
        if (w == null) {
            spec.line(UltraStyle.LABEL + "That war is gone.");
        } else {
            for (String l : DojoWar.bracketLines(w)) {
                spec.line(l);
            }
            // 4.8.2: each side's banner in words; the buttons below carry the banners and open each dojo.
            spec.line(warBannerLine(w.fromName, DojoService.byMaster(w.fromDojo)));
            spec.line(warBannerLine(w.toName, DojoService.byMaster(w.toDojo)));
        }
        spec.buttonsAfterLines();
        if (w == null) {
            spec.button("page:dojo_war_view:" + warId, "Refresh", UltraStyle.STYLE_NORMAL).rowGap();
        } else {
            warSide(spec, 0, w.fromDojo, w.fromName);
            warSide(spec, 1, w.toDojo, w.toName);
            col3(spec, 2, "page:dojo_war_view:" + warId, "Refresh", UltraStyle.STYLE_NORMAL);
            spec.rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** "Dragon Fist: Red with Cross (white)" for a side of a war (its picked banner or style default). */
    static String warBannerLine(String name, Dojo d) {
        String n = name == null ? "?" : name;
        int room = Math.max(12, LIST_LINE_CHARS - n.length() - 2);
        return UltraStyle.VALUE + n + ": " + UltraStyle.LABEL + (d == null ? "no banner" : DojoFounding.bannerText(d,
                room));
    }

    /** A war side's button: its name with its banner icon, opening that dojo's profile. */
    static void warSide(UltraScreenSpec spec, int col, String master, String name) {
        Dojo d = DojoService.byMaster(master);
        String label = UltraStyle.clipPlain(name == null ? "?" : name, COL3_LABEL_PX - 12);
        col3(spec, col, "page:" + PAGE_VIEW + master, label, UltraStyle.STYLE_NORMAL);
        spec.icon(DojoFounding.bannerIcon(d));
    }

    /** 4.8.2: dojos a list page shows (the pager row reaches the rest; the page fits 300 px). */
    static final int LIST_SHOWN = 4;

    /**
     * " - master - score - members" after a list row's name, dropping the members and then the master when the row
     * would wrap (one line a dojo keeps the page inside 300 px; the dojo's profile shows everything).
     */
    static String listRest(String row, String master, String score, String members) {
        String all = " - " + master + " - " + score + " - " + members;
        if (row.length() + all.length() <= LIST_LINE_CHARS) {
            return all;
        }
        String noMembers = " - " + master + " - " + score;
        if (row.length() + noMembers.length() <= LIST_LINE_CHARS) {
            return noMembers;
        }
        return " - " + score;
    }

    /** Characters a body line holds before it wraps (the menu body at 7 px a glyph). */
    static final int LIST_LINE_CHARS = 56;
    /** Share of the width a banner picture takes beside its card (thousandths). */
    static final int BANNER_SIDE = 200;

    /**
     * 4.8.2: " - Red with Cross (white)" (or "Red, 3 layers") to end a list row that starts with {@code row}, when it
     * still fits one line; "" when it does not (the row's button carries the banner icon either way).
     */
    static String bannerTail(String row, Dojo d) {
        int room = LIST_LINE_CHARS - row.length() - 3;
        if (room < 10) {
            return "";
        }
        String text = DojoFounding.bannerText(d, room);
        return text.length() <= room ? " - " + text : "";
    }

    // ------------------------------------------------------------------ the dojo list and a dojo's profile

    static void openList(ServerPlayer player, int page, String notice) {
        openList(player, page, notice, false);
    }

    /**
     * The dojo list: by clout this season, or (4.7.77) by war wins. 4.7.84 (DJ-3): each row names the master and says
     * if they're online; the buttons are the dojos' names (2 a row, same order) and open the dojo's profile, where a
     * player can ask to join.
     */
    static void openList(ServerPlayer player, int page, String notice, boolean wars) {
        String base = wars ? "dojo_list_wars" : "dojo_list";
        UltraScreenSpec spec = dojoSub(UltraPickHelper.pageArg(base, page), notice);
        List<Dojo> all = wars ? DojoService.byWarWins() : DojoService.byClout();
        // 4.8.2: 4 a page (with the pager row the page fits 300 px), each row one line.
        int per = LIST_SHOWN;
        int pages = Math.max(1, (all.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        // 4.8.11: the heading is the button's label (Browse dojos, Dojos by war wins).
        spec.line(UltraStyle.header((wars ? "Dojos by war wins" : "Browse dojos - by clout this season")
                + (pages > 1 ? " - page " + (pg + 1) + " of " + pages : "")));
        if (all.isEmpty()) {
            spec.line(UltraStyle.LABEL + "No dojos yet. Be the first: found one for free.");
        } else {
            spec.line(UltraStyle.LABEL + "Tap a dojo to see it and ask to join.");
        }
        for (int i = pg * per; i < Math.min(all.size(), (pg + 1) * per); i++) {
            Dojo d = all.get(i);
            String score = wars ? d.warWins + (d.warWins == 1 ? " war win" : " war wins") : d.clout + " clout";
            int members = 1 + DojoService.disciples(d).size();
            String rest = listRest((i + 1) + ". " + d.name, d.masterName + (masterOnline(player, d) ? " (online)" : ""),
                    score, members + (members == 1 ? " member" : " members"));
            // 4.8.2: the row ends with the dojo's banner when it fits; its button below always carries the icon.
            spec.line(UltraStyle.VALUE + (i + 1) + ". " + d.name + UltraStyle.LABEL + rest
                    + bannerTail((i + 1) + ". " + d.name + rest, d));
        }
        spec.buttonsAfterLines();
        if (all.isEmpty()) {
            if (DojoService.foundProblem(player) == null) {
                spec.button("page:" + DojoFounding.PAGE_NAME, UltraStyle.confirm("Found a dojo (free)"),
                        UltraStyle.STYLE_CONFIRM).rowGap();
            } else {
                spec.lockedButton("Found a dojo (free)").rowGap();
            }
        }
        // 4.8.11: Dojos by war wins is a Wars section; the clout list (Browse dojos) is on Home. Each links the other.
        if (wars) {
            spec.button("page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL).rowGap();
        } else {
            spec.button("page:dojo_list_wars", "Dojos by war wins", UltraStyle.STYLE_NORMAL).rowGap();
        }
        // Two dojo buttons a row (GuiKit 4.7.81), in list order.
        int placed = 0;
        for (int i = pg * per; i < Math.min(all.size(), (pg + 1) * per); i++) {
            Dojo d = all.get(i);
            String action = "page:" + PAGE_VIEW + d.masterUuid;
            String label = UltraStyle.clipPlain((i + 1) + ". " + d.name, UltraStyle.labelMaxWidth(UltraStyle.BTN_W) - 12);
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, UltraStyle.STYLE_NORMAL).icon(DojoFounding.bannerIcon(d));
            } else {
                spec.buttonRight(action, label, UltraStyle.STYLE_NORMAL).icon(DojoFounding.bannerIcon(d)).rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        pager(spec, base, pg, pages);
        yourDojosRow(spec, player);
        if (wars) {
            warSections(spec, player, viewed(player), "page:dojo_list_wars");
        }
        spec.back();
        spec.send(player);
    }

    static ServerPlayer masterPlayer(ServerPlayer viewer, Dojo d) {
        if (d == null || viewer == null || viewer.m_20194_() == null) {
            return null;
        }
        try {
            return viewer.m_20194_().m_6846_().m_11259_(UUID.fromString(d.masterUuid));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static boolean masterOnline(ServerPlayer viewer, Dojo d) {
        return masterPlayer(viewer, d) != null;
    }

    /**
     * 4.7.84 (DJ-3): a dojo's profile: the master (online or offline), style, members, clout and war record, then Ask to
     * join (dim with the reason when you can't), Visit dojo, and Declare war for a master or elite of another dojo.
     */
    static void openDojoView(ServerPlayer player, String master, String notice) {
        String m = master == null ? "" : master.trim();
        UltraScreenSpec spec = dojoSub(PAGE_VIEW + m, notice);
        Dojo d = DojoService.byMaster(m);
        if (d == null || !d.open) {
            spec.line(UltraStyle.LABEL + "That dojo is closed. Pick another one from the dojo list.").buttonsAfterLines();
            spec.button("page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL).rowGap();
            spec.back();
            spec.send(player);
            return;
        }
        boolean online = masterOnline(player, d);
        DojoCatalog.Style style = DojoCatalog.Style.of(d.style);
        DojoCatalog.Bonus bonus = DojoCatalog.bonus(d.bonus);
        int members = 1 + DojoService.disciples(d).size();
        // 4.8.2: the Banner line after Wars (as on your own Dojo Home), with the banner drawn beside the card.
        List<String> card = new ArrayList<>();
        card.add(UltraStyle.header(d.name));
        card.add(UltraStyle.labelValue("Master", d.masterName + (online ? " - online" : " - offline")));
        card.add(UltraStyle.labelValue("Style", (style == null ? "not picked yet" : style.label)
                + (bonus == null ? "" : " - bonus " + bonus.name())));
        card.add(UltraStyle.labelValue("Members", members + " of " + (1 + DojoCatalog.disciplesAllowed(
                DojoService.tier(d, DojoCatalog.CAPACITY)))));
        card.add(UltraStyle.labelValue("Clout", d.clout + " this season"));
        card.add(UltraStyle.labelValue("Wars", d.warWins + " won, " + d.warLosses + " lost"));
        card.add(UltraStyle.labelValue("Banner", DojoFounding.bannerText(d, 40)));
        spec.pictures(card, card.size(), BANNER_SIDE, DojoBannerEditor.preview(DojoFounding.bannerIcon(d)));
        String why = DojoService.joinProblem(player, d, online);
        Dojo mine = viewed(player);
        // 4.7.88: a dojo the player already belongs to (either of their two) shows no Ask to join.
        boolean member = DojoService.affiliation(player.m_20148_(), d) != null;
        if (why == null && !online) {
            // 4.8.11 (C): an offline master's request waits for them (the join ask says the rest before the click).
            spec.line(UltraStyle.LABEL + d.masterName + " is offline: a request waits for them.");
        } else if (com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.waiting(d, player.m_20148_())) {
            spec.line(UltraStyle.LABEL + "Your request to join is waiting for " + d.masterName + ".");
        }
        spec.buttonsAfterLines();
        if (why == null) {
            spec.buttonWide("page:" + PAGE_JOIN_ASK + d.masterUuid, UltraStyle.confirm("Ask to join"),
                    UltraStyle.STYLE_CONFIRM, null).rowGap();
        } else if (!member) {
            spec.buttonWide(UltraGuiActions.NO_ACTION, UltraStyle.dim("Ask to join - " + why), UltraStyle.STYLE_DIM,
                    null).rowGap();
        }
        spec.buttonLeft("do:dojo_visit:" + d.masterUuid, "Visit dojo", UltraStyle.STYLE_NORMAL);
        if (mine != null && mine != d && !member) {
            if (DojoService.canManage(player.m_20148_(), mine)) {
                spec.buttonRight("page:dojo_war_fmt:" + d.masterUuid, "Declare war", UltraStyle.STYLE_NORMAL);
            } else {
                spec.lockedButtonRight("Declare war");
            }
        }
        spec.rowGap();
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /** 4.7.84 (DJ-3): the ask before "Ask to join" sends the bond invite (the existing apprentice invite). */
    static void openJoinAsk(ServerPlayer player, String master, String notice) {
        String m = master == null ? "" : master.trim();
        UltraScreenSpec spec = dojoSub(PAGE_JOIN_ASK + m, notice);
        Dojo d = DojoService.byMaster(m);
        String why = d == null ? "dojo closed" : DojoService.joinProblem(player, d, masterOnline(player, d));
        if (d == null) {
            spec.line(UltraStyle.LABEL + "That dojo is closed. Pick another one from the dojo list.").buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        spec.line(UltraStyle.header("Ask to join " + d.name + "?"))
                .line(UltraStyle.VALUE + "Ask " + d.masterName + " to take you as an apprentice? Their dojo becomes"
                        + " yours.")
                .line(UltraStyle.LABEL + (masterOnline(player, d) ? "The invite lasts 1 hour."
                        : d.masterName + " is offline: your request waits up to 7 days.")
                        + " They answer on Masters & Disciples.")
                .line(UltraStyle.LABEL + "Leaving a master later starts a 12-hour wait before you can ask another.")
                .buttonsAfterLines();
        if (why == null) {
            spec.button("do:" + ACT_JOIN + ":" + d.masterUuid, UltraStyle.confirm("Ask " + d.masterName),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        } else {
            spec.buttonWide(UltraGuiActions.NO_ACTION, UltraStyle.dim("Ask to join - " + why), UltraStyle.STYLE_DIM,
                    null).rowGap();
        }
        yourDojosRow(spec, player);
        spec.back();
        spec.send(player);
    }

    /**
     * 4.7.85: a three-column cell on the legacy grid (98 px at 16 / 122 / 228), which the menu reflow widens to about
     * 129 px (above the 80 px minimum). {@code span} 2 takes this column and the next. A null {@code action} is the
     * dim, inert button for something the player can't do yet (shown, never hidden).
     */
    static void col3(UltraScreenSpec spec, int col, int span, String action, String label, String style) {
        int x = UltraStyle.COL_L + col * (COL3_W + UltraStyle.BTN_PAD);
        int w = COL3_W * span + UltraStyle.BTN_PAD * (span - 1);
        if (action == null) {
            spec.button(UltraGuiActions.NO_ACTION, UltraStyle.dim(UltraStyle.plain(label)), UltraStyle.STYLE_DIM, x,
                    spec.row(), w);
        } else {
            spec.button(action, label, style, x, spec.row(), w);
        }
    }

    /** 4.8.11 (Addendum 5): a four-column cell (the Home section row); the menu widens it past 80 px. */
    static final int COL4_W = 73;

    static void col4(UltraScreenSpec spec, int col, String action, String label, String style) {
        int x = UltraStyle.COL_L + col * (COL4_W + UltraStyle.BTN_PAD);
        if (action == null) {
            spec.button(UltraGuiActions.NO_ACTION, UltraStyle.dim(UltraStyle.plain(label)), UltraStyle.STYLE_DIM, x,
                    spec.row(), COL4_W);
        } else {
            spec.button(action, label, style, x, spec.row(), COL4_W);
        }
    }

    static void col3(UltraScreenSpec spec, int col, String action, String label, String style) {
        col3(spec, col, 1, action, label, style);
    }

    /** Legacy width of a three-column cell. */
    static final int COL3_W = 98;
    /** Text room in a widened three-column cell (129 px less the button padding). */
    static final int COL3_LABEL_PX = UltraStyle.labelMaxWidth(129);

    /** The first label that fits a three-column cell, else the last one. */
    static String fitCol3(String... options) {
        for (String o : options) {
            if (UltraStyle.textWidthPx(o) <= COL3_LABEL_PX) {
                return o;
            }
        }
        return options[options.length - 1];
    }

    static void pager(UltraScreenSpec spec, String base, int pg, int pages) {
        if (pages <= 1) {
            return;
        }
        if (pg > 0) {
            spec.buttonLeft("page:" + UltraPickHelper.pageArg(base, pg - 1), "Previous", UltraStyle.STYLE_NORMAL);
        } else {
            spec.lockedButton("Previous");
        }
        if (pg + 1 < pages) {
            spec.buttonRight("page:" + UltraPickHelper.pageArg(base, pg + 1), "Next", UltraStyle.STYLE_NORMAL);
        } else {
            spec.lockedButtonRight("Next");
        }
        spec.rowGap();
    }

    // ------------------------------------------------------------------ actions

    /**
     * A dojo, Spar Board or war button. Applies it and reopens the right page with the result as a notice (menu
     * first). True when {@code action} was one of these.
     */
    public static boolean handle(ServerPlayer p, String action, String arg) {
        if (p == null || action == null) {
            return false;
        }
        String a = arg == null ? "" : arg.trim();
        if (BoardSpar.ACT_WAGER.equals(action)) {
            // 4.7.80: the old cycling Wager button opens the wager sub-menu.
            openWager(p, null);
            return true;
        }
        if (BoardSpar.ACT_WAGER_SET.equals(action) && a.indexOf(':') > 0
                && fromChallenge(a.substring(a.indexOf(':') + 1))) {
            // 4.8.8 (B4): an amount picked on the wager pages opened from the challenge page ("3:pick_challenge[:n]")
            // sets the same draft, then lands back on the challenge page.
            String origin = a.substring(a.indexOf(':') + 1);
            String msg = BoardSpar.apply(p, action, a.substring(0, a.indexOf(':')));
            openChallengePick(p, UltraPickHelper.pageIndex(origin),
                    msg == null ? null : msg.replace("Wager for your next post", "Wager for your next challenge"));
            return true;
        }
        String board = BoardSpar.apply(p, action, a);
        if (board != null) {
            // 4.7.84 (SP-2): the post settings and the wager reopen Post a spar; a post that failed stays there with
            // the reason; everything else (posted, accepted, a challenge, a forfeit) goes to the board's first page.
            // 4.8.6 (D): Kind and Wants tapped on the challenge page re-render the challenge page (its arg names it).
            if ((BoardSpar.ACT_MODE.equals(action) || BoardSpar.ACT_WANT.equals(action)) && fromChallenge(a)) {
                openChallengePick(p, UltraPickHelper.pageIndex(a), board);
                return true;
            }
            boolean compose = BoardSpar.ACT_MODE.equals(action) || BoardSpar.ACT_RANGE.equals(action)
                    || BoardSpar.ACT_WANT.equals(action) || BoardSpar.ACT_WAGER_SET.equals(action)
                    || (BoardSpar.ACT_POST.equals(action) && BoardSpar.postOf(p.m_20148_()) == null);
            if (compose) {
                openBoardPost(p, board);
            } else {
                openBoard(p, 0, board);
            }
            return true;
        }
        Dojo warDojo = DojoWar.ACT_DECLARE.equals(action) ? DojoService.viewedDojo(p) : null;
        int warsBefore = warDojo == null ? 0 : DojoWar.warsOf(warDojo.masterUuid).size();
        String war = DojoWar.apply(p, action, a);
        if (war != null) {
            if (DojoWar.ACT_DECLARE.equals(action)) {
                // 4.8.11 (the landing rule): a declared war goes back to the page that opened the format page (Declare
                // a war, or the dojo's profile); a refused one stays on the format page with the reason.
                int c = a.lastIndexOf(':');
                String target = c < 0 ? a : a.substring(0, c);
                boolean declared = warDojo != null && DojoWar.warsOf(warDojo.masterUuid).size() > warsBefore;
                String[] from = NavHistory.previous(p.m_20148_(), DOJO, "dojo_war_fmt:" + target);
                if (!declared) {
                    openWarFormat(p, target, war);
                } else if (from == null || !DOJO.equals(from[0]) || !open(p, from[1], war)) {
                    openWarPick(p, 0, war);
                }
                return true;
            }
            openWars(p, war);
            return true;
        }
        String msg;
        String page;
        switch (action) {
            case "dojo_found" -> {
                // 4.7.78: founding is a flow (name, style, banner); the old one-tap action starts it.
                msg = null;
                page = DojoFounding.PAGE_NAME;
            }
            case "dojo_close" -> {
                msg = DojoService.close(p);
                page = "dojo";
            }
            case DojoLook.ACTION -> {
                msg = DojoLook.confirm(p);                      // 4.8.16: the whole plot rebuilds once
                page = "dojo";
            }
            case "dojo_reopen" -> {
                msg = DojoService.reopen(p);
                DojoService.view(p.m_20148_(), p.m_20148_().toString());   // 4.8.4 (N1): land on the reopened dojo
                page = "dojo";
            }
            case "dojo_buy" -> {
                msg = DojoService.buy(p, a);
                page = "dojo_up:" + a;
            }
            case "dojo_style" -> {
                Dojo before = DojoService.viewedDojo(p);
                boolean firstPick = before != null && (before.style == null || before.style.isBlank());
                msg = DojoService.setStyle(p, a);
                // 4.8.6 (B): builds changed since the page opened: back to that page with the fresh warning
                page = com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.STALE.equals(msg)
                        ? (firstPick ? PAGE_STYLE : "dojo_style_ask:" + a) : PAGE_STYLE;
            }
            case "dojo_bonus" -> {
                msg = DojoService.pickBonus(p, a);
                page = "dojo_style";
            }
            case "dojo_promote" -> {
                msg = DojoService.promote(p, a);
                page = PAGE_MEMBER + a;
            }
            case ACT_PROMOTE_LIST -> {
                // 4.8.4 (I): the promote confirm. 4.8.8 (B1, the landing rule): back where the tap happened, the member
                // page (its Make elite opened the confirm), when it worked; else the confirm page says why.
                msg = DojoService.promote(p, a);
                Dojo d = DojoService.viewedDojo(p);
                page = d != null && d.elites.contains(a) ? PAGE_MEMBER + a : PAGE_PROMOTE_ASK + a;
            }
            case "dojo_demote" -> {
                msg = DojoService.demote(p, a);
                page = PAGE_MEMBER + a;
            }
            case "dojo_warrights" -> {
                msg = DojoService.toggleWarRights(p, a);
                page = PAGE_MEMBER + a;
            }
            case ACT_JOIN -> {
                // 4.7.84 (DJ-3): the existing apprentice invite to the dojo's master (online only).
                // 4.8.11 (C): an offline master's request waits for them (DojoJoinRequests); online, the live invite.
                Dojo d = DojoService.byMaster(a);
                ServerPlayer m = masterPlayer(p, d);
                String why = d == null ? "dojo closed" : DojoService.joinProblem(p, d, m != null);
                msg = why != null ? "You can't ask to join right now: " + why + "."
                        : m == null ? com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.record(p, d)
                        : UltraStyle.plain(SparringSystem.apprenticeInvite(p, m));
                page = PAGE_VIEW + a;
            }
            case ACT_JOIN_ACCEPT, ACT_JOIN_DECLINE -> {
                // 4.8.11 (C): the master answers a waiting Ask to join on Masters & Disciples, and lands there.
                String m = ACT_JOIN_ACCEPT.equals(action)
                        ? com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.accept(p, a)
                        : com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.decline(p, a);
                UltraSparScreens.openMentor(p, 0, m);
                return true;
            }
            case "dojo_visit" -> {
                // 4.7.88: visiting one of your own dojos also makes it the one the Dojo pages show.
                DojoService.view(p.m_20148_(), a);
                msg = DojoWorld.visit(p, DojoService.byMaster(a));
                page = "dojo";
            }
            case ACT_VIEW -> {
                // 4.7.88: only a dojo the player belongs to; anything else stays on Your dojos with the reason.
                if (DojoService.view(p.m_20148_(), a)) {
                    msg = null;
                    page = "dojo";
                } else {
                    msg = "You're not in that dojo any more. Pick one from the list.";
                    page = PAGE_MINE;
                }
            }
            case "dojo_spectate" -> {
                msg = DojoWorld.spectate(p, DojoService.byMaster(a));
                page = "watch";
            }
            case "dojo_leave" -> {
                msg = DojoWorld.leave(p);
                page = "dojo";
            }
            default -> {
                return false;
            }
        }
        open(p, page, msg);
        return true;
    }
}
