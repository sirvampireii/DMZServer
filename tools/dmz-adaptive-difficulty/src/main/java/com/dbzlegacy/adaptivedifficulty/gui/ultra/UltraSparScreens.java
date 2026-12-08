package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.gui.RivalGuiApi;
import com.dbzlegacy.adaptivedifficulty.gui.SparGuiApi;
import com.dbzlegacy.adaptivedifficulty.sparring.SparBoard;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/**
 * Sparring Ultra UI (Home / Leaderboard) and the training-bond pages drawn on the Dojo screen.
 * Home (4.7.84): how many players are looking for a spar, Open the Spar Board, then Training weights and Spar TP
 * chat. Leaderboard (4.7.84): the Hall of Infamy top 5 itself, More rankings, Your stats.
 * Dojo side: Masters & Disciples and its pickers (4.8.8: the old roster and members pages are gone). Wars, the Spar Board and the rest
 * of the Dojo tab live in {@link UltraDojoScreens}.
 */
public final class UltraSparScreens {
    private UltraSparScreens() {}

    /**
     * Spar card rows from {@link SparGuiApi} / SparringSystem are tab-encoded
     * ({@code uuid\tname\tIN|OUT\t...}). Splitting on {@code |} left the whole row as the
     * picker arg, so mentor Accept failed {@code matchesInviteFrom}.
     */
    static String[] splitCard(String card) {
        if (card == null || card.isBlank()) {
            return new String[0];
        }
        if (card.indexOf('\t') >= 0) {
            return card.split("\t", -1);
        }
        return card.split("\\|", -1);
    }

    public static void open(ServerPlayer player, String page) {
        if (player == null) {
            return;
        }
        String raw = page == null || page.isBlank() ? "main" : page.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        // 4.8.6 (E): the Sparring & Dojo guide shows once per account. Not done: Home opens Step 1. The guide's own ids
        // always open their step (replay). Nothing else is rerouted: the board and challenge links open as they are.
        if (SparringTutorial.openStep(player, SparringTutorial.route(lower, SparringTutorial.done(player)))) {
            return;
        }
        // 4.7.68: the Spar Board tab, results, and the Dojo tab (upgrades, style, elites, wars) live in
        // UltraDojoScreens. The 4.7.64 dojo-challenge pages are gone: wars are declared from the Dojo tab.
        if (lower.startsWith("dojo_war_pending") || lower.startsWith("pick_dojo_challenge")) {
            UltraDojoScreens.open(player, "dojo_wars", null);
            return;
        }
        // 4.8.8 (A): the practice spar page and its result.
        if (PracticeSparScreen.open(player, raw, null)) {
            return;
        }
        // 4.7.84 (DJ-2): "Roster and bonds" became the one Members page (UltraDojoScreens.open reads dojo_roster).
        // 4.8.8 (B2): the old roster and members toggle pages are gone; UltraDojoScreens.open sends their old ids to
        // Members and Previous members.
        if (UltraDojoScreens.open(player, raw, null)) {
            return;
        }
        if (lower.startsWith("pending_decide:")) {
            // 4.8.11: bond invites are answered on Masters & Disciples itself.
            openMentor(player, 0, null);
            return;
        }
        if (lower.startsWith("pick_confirm:")) {
            openPickConfirm(player, raw.substring("pick_confirm:".length()).trim());
            return;
        }
        if (lower.startsWith("top_")) {
            openTop(player, lower.substring(4).trim());
            return;
        }
        if (lower.startsWith("dojo_top_")) {
            openTop(player, lower.substring("dojo_top_".length()).trim());
            return;
        }
        if (lower.startsWith("weights_input:")) {
            UltraWeightShopScreens.openInput(player, raw.substring("weights_input:".length()).trim());
            return;
        }
        if (lower.startsWith("weights_confirm:")) {
            openWeightsConfirm(player, raw.substring("weights_confirm:".length()).trim());
            return;
        }
        if (lower.startsWith("fight_report:")) {
            openFightReport(player, raw.substring("fight_report:".length()).trim());
            return;
        }
        // Pickers page: "pick_release:2" reopens the third page of that picker.
        int pickPage = UltraPickHelper.pageIndex(lower);
        lower = UltraPickHelper.pageBase(lower);
        switch (lower) {
            case "stats" -> openStats(player);
            case "leaderboard" -> openLeaderboard(player);
            case "top", "infamy", "hof", "hall_of_infamy" -> openTop(player, "tp");
            case "dojo_rank", "dojo_rankings" -> openTop(player, "rp");
            case "mentor", "actions" -> openMentor(player, pickPage, null);
            // 4.8.11: the Bond invites page is gone; its invites are on Masters & Disciples, one at a time.
            case "pending", "invites" -> openMentor(player, pickPage, null);
            case "settings" -> openSettings(player);
            case "admin" -> openAdmin(player);
            case "pick_apprentice" -> openOnlinePick(
                    player, "Recruit disciples", "mentor_invite", "pick_apprentice", "mentor", pickPage);
            case "pick_mentor" -> openOnlinePick(
                    player, "Request a master", "apprentice_invite", "pick_mentor", "mentor", pickPage);
            case "pick_release" -> openReleasePick(player, pickPage);
            case "weights", "weight", "weight_shop" -> UltraWeightShopScreens.openShop(player);
            default -> openHome(player);
        }
    }

    private static void openWeightsConfirm(ServerPlayer player, String rest) {
        if (rest == null || rest.isBlank()) {
            UltraWeightShopScreens.openShop(player);
            return;
        }
        int colon = rest.lastIndexOf(':');
        if (colon <= 0 || colon >= rest.length() - 1) {
            UltraWeightShopScreens.openShop(player);
            return;
        }
        String typeId = rest.substring(0, colon).trim();
        Integer value = UltraWeightShopScreens.parseWeightValue(rest.substring(colon + 1));
        if (value == null) {
            UltraWeightShopScreens.openShop(player);
            return;
        }
        UltraWeightShopScreens.openConfirm(player, typeId, value);
    }

    private static UltraScreenSpec base(String page, String tab) {
        return UltraScreenSpec.of("spar")
                .fitMenu()
                .title("Sparring")
                .page(page)
                .activeTab(tab)
                .tabs("home|Home", "leaderboard|Leaderboard", "sparboard|Spar Board");
    }

    /**
     * 4.7.78: the dojo-side pages kept in this class (Masters &amp; Disciples and its pickers) draw on the Dojo screen.
     * 4.8.11: with the Dojo tab row (Home lit), like every Dojo page.
     */
    private static UltraScreenSpec dsub(String page) {
        return UltraScreenSpec.of("dojo").fitMenu().title("Dojo").page(page)
                .tabs("home|Home", "dojo_upgrades|Upgrades", "dojo_wars|Wars")
                .underTab("home");
    }

    /**
     * A Sparring page below a tab, with the Back + Main menu footer. 4.8.11: it shows the Sparring tab row with its tab
     * lit (Leaderboard for your stats, the fight reports and the rankings; Home for the rest).
     */
    static UltraScreenSpec sub(String page) {
        String p = page == null ? "" : page;
        String tab = p.startsWith("stats") || p.startsWith("fight_report") || p.startsWith("top_")
                || p.startsWith("dojo_top_") ? "leaderboard" : "home";
        return UltraScreenSpec.of("spar")
                .fitMenu()
                .title("Sparring")
                .page(page)
                .tabs("home|Home", "leaderboard|Leaderboard", "sparboard|Spar Board")
                .underTab(tab);
    }


    /**
     * Home hub: Hall of Infamy, stats (last three fights), Weights, chat, staff.
     * Mentor bonds live under Dojo > Masters & Disciples. Session/partner text is staff-only.
     */
    private static void openHome(ServerPlayer player) {
        openHome(player, null);
    }

    /**
     * Sparring Home (4.7.64): the spar board, then what a spar is worth to this player, then the Sparring pages.
     * The board lists who is looking (closest match first) with the TP a spar with each would pay this player
     * per hit at the start; one tap asks, and an asked player says yes here. {@code notice} is the result of the
     * board button just pressed (menu first), or null.
     */
    public static void openHome(ServerPlayer player, String notice) {
        UltraScreenSpec spec = base("main", "home");
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        // 4.7.84 (SP-1): Home leads to the board. A live summary (who is looking, your own post), one tap to the
        // Spar Board, then what a spar is worth. Training weights and Spar TP chat sit below. The tabs are unchanged.
        spec.line(UltraStyle.header("Sparring"));
        spec.line(UltraStyle.LABEL + "Fight other players in a dojo ring for TP and dojo clout.");
        spec.line(UltraStyle.VALUE + boardSummary(player));
        String mine = ownPostLine(player);
        if (mine != null) {
            spec.line(UltraStyle.LABEL + mine);
        }
        spec.line(UltraStyle.LABEL + HubDashboard.sparWinLine(player));
        // 4.8.8 (A): the same friendly spar count the board shows, so a counted practice spar moves it here too.
        spec.line(com.dbzlegacy.adaptivedifficulty.dojo.PracticeSpar.gateLine(player.m_20148_()));
        // 4.7.68: spar sessions train Potential Unlock only when you look for it on a friendly spar.
        spec.line(UltraStyle.LABEL
                + "Want to train Potential Unlock? Set 'Wants' to 'PU training' on a friendly spar.");
        String streak = HubDashboard.streakLine(player);
        if (streak != null) {
            spec.line(UltraStyle.VALUE + streak);
        }
        spec.buttonsAfterLines();
        spec.button("page:sparboard", UltraStyle.confirm("Open the Spar Board"), UltraStyle.STYLE_CONFIRM);
        // 4.8.6 (E): replay the Sparring & Dojo guide on demand (paired with the board); never clears the done mark.
        spec.buttonRight("page:" + SparringTutorial.PAGE_STEP1, UltraStyle.plain("How sparring works"),
                UltraStyle.STYLE_NORMAL).rowGap();
        // 4.7.78: Hall of Infamy and Your stats moved to the Leaderboard tab.
        // 4.8.8 (A): Practice spar (a shadow dummy, no second player) leads the page buttons.
        UltraPickHelper.placePageButtons(
                spec,
                PracticeSparScreen.HOME_BUTTON,
                "weights|Training weights");
        // 4.8.8 (A): Staff Admin shares the Spar TP chat row, so the added Practice row keeps Home within 300 px.
        spec.buttonLeft("page:settings", "Spar TP chat", UltraStyle.STYLE_NORMAL);
        if (StaffAccess.isStaff(player)) {
            spec.buttonRight("page:admin", UltraStyle.danger("Staff Admin"), UltraStyle.STYLE_DANGER);
        }
        spec.rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * "N players are looking for a spar right now." (4.7.84, SP-1). Counts the live Spar Board posts this player can
     * see, their own post left out; read only ({@link BoardSpar#board} is the list the Spar Board itself draws).
     */
    private static String boardSummary(ServerPlayer player) {
        int n = 0;
        try {
            for (BoardSpar.Post post : BoardSpar.board(player)) {
                if (post != null && !player.m_20148_().equals(post.poster())) {
                    n++;
                }
            }
        } catch (RuntimeException ignored) {
            n = 0;
        }
        if (n <= 0) {
            return "Nobody is posting right now.";
        }
        return n == 1 ? "1 player is looking for a spar right now." : n + " players are looking for a spar right now.";
    }

    /** "Your post: friendly, no wager - 12:40 left.", or null when this player has no post up. */
    private static String ownPostLine(ServerPlayer player) {
        BoardSpar.Post post = BoardSpar.postOf(player.m_20148_());
        if (post == null) {
            return null;
        }
        long left = BoardSpar.POST_MS - (System.currentTimeMillis() - post.at());
        if (left <= 0L) {
            return null;
        }
        return "Your post: " + (post.ranked() ? "ranked" : "friendly") + ", "
                + BoardSpar.wagerText(post.wagerKind(), post.wager()) + " - " + BoardSpar.clock(left) + " left.";
    }

    /** Hall of Infamy rows shown on the Leaderboard tab itself (4.7.84, SP-6). */
    private static final int LEADERBOARD_TOP = 5;

    /**
     * 4.7.84 (SP-6): the Leaderboard tab is the board, not a menu of boards: the Hall of Infamy top 5 by TP, then
     * More rankings (sessions, perfect spars, combo, time) and Your stats.
     */
    private static void openLeaderboard(ServerPlayer player) {
        UltraScreenSpec spec = base("leaderboard", "leaderboard");
        spec.line(UltraStyle.header("Hall of Infamy - top " + LEADERBOARD_TOP + " by TP"));
        List<String> lines = SparGuiApi.topLines(player, "tp");
        // The source's first line is its own "Hall of Infamy - Training points" heading; the tab draws its own.
        int from = lines != null && lines.size() > 1 ? 1 : 0;
        int shown = 0;
        if (lines != null) {
            for (int i = from; i < lines.size() && shown < LEADERBOARD_TOP; i++) {
                String line = lines.get(i);
                if (line != null && !line.isBlank()) {
                    spec.line(line);
                    shown++;
                }
            }
        }
        spec.buttonsAfterLines();
        UltraPickHelper.placePageButtons(spec, "infamy|More rankings", "stats|Your stats");
        spec.back();
        spec.send(player);
    }

    private static void openStats(ServerPlayer player) {
        UltraScreenSpec spec = sub("stats").line(UltraStyle.header("Your stats"));
        for (String line : SparGuiApi.statsOverviewLines(player)) {
            if (line != null && !line.isBlank()) {
                spec.line(line);
            }
        }
        List<String> fights = SparGuiApi.recentFightCards(player);
        if (fights == null || fights.isEmpty()) {
            spec.line(UltraStyle.dim("No finished spars yet. Fight someone, then check back."));
        } else {
            spec.line(UltraStyle.LABEL + "Last three fights:");
        }
        spec.buttonsAfterLines();
        if (fights != null && !fights.isEmpty()) {
            for (String card : fights) {
                if (card == null || card.isBlank()) {
                    continue;
                }
                String[] p = card.split("\t", 2);
                String idx = p[0] == null ? "" : p[0].trim();
                String label = p.length > 1 && p[1] != null && !p[1].isBlank() ? p[1].trim() : ("Fight " + idx);
                int paren = label.indexOf(" (");
                if (paren > 0) {
                    label = label.substring(0, paren);
                }
                label = UltraStyle.buttonText(label);
                if (idx.isBlank()) {
                    continue;
                }
                // A list of reports to open: normal style, plain label.
                spec.button("page:fight_report:" + idx, label, UltraStyle.STYLE_NORMAL).rowGap();
            }
        }
        spec.back();
        spec.send(player);
    }

    private static void openFightReport(ServerPlayer player, String indexRaw) {
        int index = 1;
        try {
            index = Integer.parseInt(indexRaw == null ? "1" : indexRaw.trim());
        } catch (NumberFormatException ignored) {
            index = 1;
        }
        UltraScreenSpec spec = sub("fight_report:" + index)
                .line(UltraStyle.header("Fight report"));
        for (String line : SparGuiApi.recentReportLines(player, index)) {
            if (line != null && !line.isBlank()) {
                spec.line(line);
            }
        }
        spec.buttonsAfterLines();
        spec.back();
        spec.send(player);
    }

    private static void openTop(ServerPlayer player, String category) {
        String cat = category == null || category.isBlank() ? "tp" : category;
        if ("wins".equalsIgnoreCase(cat)
                || "win".equalsIgnoreCase(cat)
                || "streak".equalsIgnoreCase(cat)) {
            cat = "tp";
        }
        if ("reputation".equalsIgnoreCase(cat)) {
            cat = "rp";
        } else if ("war".equalsIgnoreCase(cat)) {
            cat = "wars";
        }
        boolean dojoBoard = "rp".equalsIgnoreCase(cat) || "wars".equalsIgnoreCase(cat);
        List<String> lines = dojoBoard
                ? SparGuiApi.dojoTopLines(player, cat)
                : SparGuiApi.topLines(player, cat);
        // The board's first line is its own heading ("Hall of Infamy - ...", "Dojo Top - ..."); the page adds none.
        // 4.7.84: the heading and the top 8, so the page and its five board buttons fit in 300 px.
        UltraScreenSpec spec = sub(dojoBoard ? "dojo_top_" + cat : "top_" + cat);
        if (lines != null) {
            int shown = 0;
            for (String line : lines) {
                if (line != null && !line.isBlank() && shown < TOP_LINES) {
                    spec.line(line);
                    shown++;
                }
            }
        }
        spec.buttonsAfterLines();
        if (dojoBoard) {
            UltraPickHelper.placePageButtons(
                    spec, "dojo_top_rp|Reputation", "dojo_top_wars|War wins");
        } else {
            UltraPickHelper.placePageButtons(
                    spec,
                    "top_tp|Training points",
                    "top_sessions|Sessions",
                    "top_perfect|Perfect spars",
                    "top_combo|Combo",
                    "top_time|Time");
        }
        spec.back();
        spec.send(player);
    }

    /** A ranking page's heading plus its top 8 rows (4.7.84 height budget). */
    private static final int TOP_LINES = 9;

    private static String boardLabel(String cat) {
        return switch (cat == null ? "" : cat.toLowerCase(Locale.ROOT)) {
            case "sessions" -> "Sessions";
            case "perfect" -> "Perfect spars";
            case "combo" -> "Combo";
            case "time" -> "Time";
            case "rp" -> "Reputation";
            case "wars" -> "War wins";
            default -> "Training points";
        };
    }

    /**
     * 4.8.11: Masters &amp; Disciples is the whole training-bond flow on one page: the bond lines, then one bond invite
     * at a time with its answer right there (Accept and Decline, or Withdraw for one you sent; Previous / Next reach
     * the others), then Recruit disciples and Request a master (pickers; a name opens its one confirm), Release an
     * apprentice and Leave your master. Six buttons at most. {@code invite} is the invite shown.
     */
    static void openMentor(ServerPlayer player, int invite, String notice) {
        // mentorLines opens with the "Masters & Disciples" heading (the page's registry title).
        List<String> cards = actionableCards(SparGuiApi.pendingMentorInviteCards(player));
        // 4.8.11 (C): Ask to join requests that waited for this master come first, then the bond invites.
        List<String[]> joins = com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.pending(
                com.dbzlegacy.adaptivedifficulty.dojo.DojoService.byMaster(player.m_20148_().toString()));
        int total = joins.size() + cards.size();
        int pg = UltraPickHelper.clampPage(invite, Math.max(1, total));
        String[] join = pg < joins.size() ? joins.get(pg) : null;
        UltraScreenSpec spec = dsub(UltraPickHelper.pageArg("mentor", pg));
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        for (String line : SparGuiApi.mentorLines(player)) {
            if (line != null && !line.isBlank()) {
                spec.line(line);
            }
        }
        String card = join != null || pg - joins.size() >= cards.size() ? null : cards.get(pg - joins.size());
        String count = total > 1 ? UltraStyle.LABEL + " (" + (pg + 1) + " of " + total + ")" : "";
        if (join != null) {
            spec.line(UltraStyle.VALUE + join[1] + UltraStyle.LABEL + " asked to join your dojo while you were away"
                    + count);
        }
        String[] parts = card == null ? new String[0] : splitCard(card);
        String picker = null;
        boolean outgoing = false;
        String who = null;
        if (card != null) {
            String arg = parts[0].trim();
            outgoing = parts.length > 2 && "OUT".equalsIgnoreCase(parts[2].trim());
            picker = arg.contains(":") ? arg : "uuid:" + arg;
            who = parts.length > 1 && !parts[1].isBlank() ? parts[1].trim() : RivalGuiApi.displayPickerArg(player, picker);
            // 4.8.11: the invite in one line (with "1 of N" when there are more), its answer just below.
            String line = SparGuiApi.pendingMentorLine(card);
            if (line != null) {
                spec.line(line + count);
            }
        }
        spec.buttonsAfterLines();
        // 4.7.84 (DJ-7): what you can't do is dim, with the reason on the page (no apprentice to release, no mentor
        // to leave).
        com.dbzlegacy.adaptivedifficulty.sparring.SparStore.MentorBond bond =
                com.dbzlegacy.adaptivedifficulty.sparring.SparStore.get().bond(player.m_20148_());
        boolean hasMentor = bond != null && bond.mentorUuid != null && !bond.mentorUuid.isBlank();
        boolean hasApprentice = bond != null && bond.apprenticeCount() > 0;
        if (join != null) {
            spec.buttonLeft("do:dojo_join_accept:" + join[0], UltraStyle.confirm(UltraDojoScreens.fitHalf(
                    "Accept " + join[1], "Accept")), UltraStyle.STYLE_CONFIRM);
            spec.buttonRight("do:dojo_join_decline:" + join[0], UltraStyle.danger("Decline"), UltraStyle.STYLE_DANGER)
                    .rowGap();
        }
        if (card != null) {
            String shown = who == null || who.isBlank() ? "-" : UltraStyle.plain(who);
            if (outgoing) {
                spec.button("do:mentor:cancel:" + picker, UltraStyle.danger(UltraDojoScreens.fitHalf(
                        "Withdraw invite to " + shown, "Withdraw invite")), UltraStyle.STYLE_DANGER).rowGap();
            } else {
                // Accept and Decline on one row, Decline on the right: the invite's own answer, where it is read.
                spec.buttonLeft("do:mentor_accept:" + picker, UltraStyle.confirm(UltraDojoScreens.fitHalf("Accept " + shown,
                        "Accept")), UltraStyle.STYLE_CONFIRM);
                spec.buttonRight("do:mentor_decline:" + picker, UltraStyle.danger("Decline"), UltraStyle.STYLE_DANGER)
                        .rowGap();
            }
        }
        if (total > 1) {
            UltraPickHelper.placePrevNext(spec, "mentor", pg, total);
        }
        UltraPickHelper.placePageButtons(spec, "pick_apprentice|Recruit disciples", "pick_mentor|Request a master");
        if (hasApprentice) {
            spec.buttonLeft("page:pick_release", "Release an apprentice", UltraStyle.STYLE_NORMAL);
        } else {
            spec.lockedButton(UltraDojoScreens.fitHalf("Release - no apprentice", "Release - none"));
        }
        if (hasMentor) {
            spec.buttonRight("page:pick_confirm:mentor|mentor|leave", UltraStyle.danger("Leave your master"),
                    UltraStyle.STYLE_DANGER);
        } else {
            spec.lockedButtonRight(UltraDojoScreens.fitHalf("Leave - no master", "Leave - none"));
        }
        spec.rowGap();
        spec.back();
        spec.send(player);
    }

    /** Cards per picker page — the old hard cap, so each page keeps its layout. */
    private static final int CARDS_PER_PAGE = 6;
    /**
     * Online-player picker page size: 8 a page since 4.7.84 (DJ-7, X5), so the picker fits the 300 px height
     * budget instead of shrinking (it was 20 since 4.7.55).
     */
    private static final int NAMES_PER_PAGE = 6;

    /** Card rows with a usable first field, in source order — what a picker can act on. */
    private static List<String> actionableCards(List<String> cards) {
        List<String> out = new java.util.ArrayList<>();
        if (cards == null) {
            return out;
        }
        for (String card : cards) {
            if (card == null || card.isBlank()) {
                continue;
            }
            String[] parts = splitCard(card);
            if (parts.length > 0 && !parts[0].trim().isBlank()) {
                out.add(card);
            }
        }
        return out;
    }

    /**
     * 4.8.11: the picker page a {@code pick_confirm:action|picker|target} page was opened from (where its confirm lands),
     * or Masters &amp; Disciples when the page id carries none.
     */
    public static String pickConfirmLauncher(String page) {
        String p = page == null ? "" : page.trim();
        if (p.regionMatches(true, 0, "pick_confirm:", 0, "pick_confirm:".length())) {
            String[] parts = p.substring("pick_confirm:".length()).split("\\|", 3);
            if (parts.length >= 2 && !parts[1].isBlank()) {
                return parts[1].trim();
            }
        }
        return "mentor";
    }

    private static void openPickConfirm(ServerPlayer player, String payload) {
        String[] parts = payload.split("\\|", 3);
        if (parts.length < 3) {
            openMentor(player, 0, null);
            return;
        }
        String action = parts[0];
        String returnPage = parts[1];
        String targetArg = parts[2];
        String[] copy = confirmCopy(action);
        String who = "mentor".equals(action) && "leave".equalsIgnoreCase(targetArg)
                ? "Your master"
                : RivalGuiApi.displayPickerArg(player, targetArg);
        String plain = who == null || who.isBlank() ? "-" : UltraStyle.plain(who);
        UltraScreenSpec spec = dsub("pick_confirm:" + payload)
                .line(UltraStyle.header(copy[0]))
                .labelValue("Target", plain)
                .line(UltraStyle.LABEL + askLine(action, plain))
                .buttonsAfterLines();
        boolean destructive = isDestructiveConfirm(action);
        spec.button(
                        "do:" + action + ":" + targetArg,
                        destructive ? UltraStyle.danger(confirmVerb(action, plain)) : UltraStyle.confirm(confirmVerb(action, plain)),
                        destructive ? UltraStyle.STYLE_DANGER : UltraStyle.STYLE_CONFIRM)
                .rowGap();
        // Back is named and routed by UltraScreenSpec.back() (page registry / history).
        spec.back();
        spec.send(player);
    }

    /** The confirm button names its action (4.7.56); a long name falls back to the verb alone. */
    private static String confirmVerb(String action, String who) {
        String full = switch (action == null ? "" : action) {
            case "mentor_invite" -> "Invite " + who;
            case "apprentice_invite" -> "Ask " + who;
            case "mentor_release" -> "Release " + who;
            case "mentor" -> "Leave your master";
            case "mentor_accept" -> "Accept invite";
            case "mentor_decline" -> "Decline invite";
            case "dojo_challenge" -> "Challenge dojo";
            default -> "Confirm";
        };
        if (UltraStyle.fitsButton(full)) {
            return full;
        }
        int sp = full.indexOf(' ');
        return sp > 0 ? full.substring(0, sp) : "Confirm";
    }

    /** Leave / release / decline are irreversible or dismissive - wire danger, not confirm. */
    private static boolean isDestructiveConfirm(String action) {
        return switch (action == null ? "" : action) {
            case "mentor", "mentor_release", "mentor_decline" -> true;
            default -> false;
        };
    }

    /** The ask-page question: names the action and who it is for (4.7.31). */
    private static String askLine(String action, String who) {
        return switch (action == null ? "" : action) {
            case "mentor_invite" -> "Invite " + who + " to train under you?";
            case "apprentice_invite" -> "Ask " + who + " to be your master?";
            case "mentor_release" -> "Release " + who + " as your apprentice? A 12-hour cooldown starts.";
            case "mentor" -> "Leave your master? A 12-hour cooldown starts.";
            case "mentor_accept" -> "Accept " + who + "'s invite and form a training bond?";
            case "mentor_decline" -> "Decline " + who + "'s mentor invite?";
            case "dojo_challenge" -> "Challenge " + who + " to a dojo war?";
            default -> confirmCopy(action)[1];
        };
    }

    private static String[] confirmCopy(String action) {
        return switch (action == null ? "" : action) {
            // 4.8.11: each heading is the label of the button that led here (Recruit disciples, Request a master,
            // Release an apprentice, Leave your master).
            case "mentor_invite" -> new String[] {"Recruit disciples", "Invite this player to train under you."};
            case "apprentice_invite" -> new String[] {"Request a master", "Ask this player to be your master."};
            case "mentor_release" -> new String[] {
                "Release an apprentice", "Release this apprentice. A 12-hour cooldown starts."
            };
            case "mentor" -> new String[] {"Leave your master", "Leave your master. A 12-hour cooldown starts."};
            case "mentor_accept" -> new String[] {"Accept mentor invite", "Accept to form this training bond."};
            case "mentor_decline" -> new String[] {"Decline mentor invite", "Decline to dismiss the invite."};
            case "dojo_challenge" -> new String[] {"Challenge rival dojo", "Challenge this dojo to a war."};
            default -> new String[] {"Sparring action", "Check the target above, then confirm."};
        };
    }

    private static void openSettings(ServerPlayer player) {
        Map<String, String> ph = SparGuiApi.placeholders(player);
        boolean tpOn = "true".equalsIgnoreCase(ph.get("tpMsg"));
        boolean mentorTpOn = "true".equalsIgnoreCase(ph.get("mentorTpMsg"));
        // 4.7.84 (SP-5, X7): "Spar TP chat" is Sparring's one name for this setting (Rivals has "Rival TP chat"),
        // and each line says what its toggle does.
        UltraScreenSpec spec = sub("settings")
                .line(UltraStyle.header("Spar TP chat"))
                .line(UltraStyle.LABEL + "Spar TP chat: a chat line each time a spar pays you TP.")
                .line(UltraStyle.LABEL + "Mentor TP chat: a chat line when your apprentices' spars pay you a share.")
                .buttonsAfterLines();
        // An OFF toggle still works: normal style, not the dim locked look (as on the Rival TP chat page).
        spec.buttonLeft(
                        "do:tpmsg:toggle",
                        tpOn ? UltraStyle.confirm("Spar TP chat - ON") : "Spar TP chat - OFF",
                        tpOn ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL)
                .buttonRight(
                        "do:mentor_tpmsg:toggle",
                        mentorTpOn
                                ? UltraStyle.confirm("Mentor TP chat - ON")
                                : "Mentor TP chat - OFF",
                        mentorTpOn ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    private static void openOnlinePick(
            ServerPlayer player, String heading, String action, String page, String back, int pageIndex) {
        List<String> names = new java.util.ArrayList<>();
        // 4.7.84 (DJ-7): "Request master" lists masters only (online players with an open dojo), not everyone.
        boolean mastersOnly = "apprentice_invite".equals(action);
        List<String> online = mastersOnly ? onlineMasterNames(player) : RivalGuiApi.onlinePlayerNames(player);
        if (online != null) {
            for (String name : online) {
                if (name != null && !name.isBlank()) {
                    names.add(name);
                }
            }
        }
        int pages = UltraPickHelper.pageCount(names.size(), NAMES_PER_PAGE);
        int pg = UltraPickHelper.clampPage(pageIndex, pages);
        String here = UltraPickHelper.pageArg(page, pg);
        UltraScreenSpec spec = dsub(here)
                .line(UltraStyle.header(heading))
                .line(UltraStyle.LABEL + (mastersOnly
                        ? "Choose a dojo master who is online. You confirm on the next page."
                        : "Choose an online player. You confirm on the next page."));
        if (names.isEmpty()) {
            spec.line(UltraStyle.dim(mastersOnly
                    ? "No dojo master is online right now. Find a dojo on the dojo list - you ask to join from"
                            + " its profile."
                    : "Nobody else is online right now - try again when other players are on."));
        }
        UltraPickHelper.pageLabel(spec, pg, pages);
        spec.buttonsAfterLines();
        int placed = 0;
        for (String name : UltraPickHelper.pageSlice(names, NAMES_PER_PAGE, pg)) {
            String nav = "page:pick_confirm:" + action + "|" + here + "|" + name;
            // A picker: normal style, plain name.
            if (placed % 2 == 0) {
                spec.buttonLeft(nav, name, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(nav, name, UltraStyle.STYLE_NORMAL);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        UltraPickHelper.placePrevNext(spec, page, pg, pages);
        spec.back();
        spec.send(player);
    }

    /** 4.7.84 (DJ-7): online players (not {@code self}) who are the master of an open dojo, sorted by name. */
    static List<String> onlineMasterNames(ServerPlayer self) {
        List<String> names = new java.util.ArrayList<>();
        net.minecraft.server.MinecraftServer server = self == null ? null : self.m_20194_();
        if (server == null) {
            return names;
        }
        for (ServerPlayer p : server.m_6846_().m_11314_()) {
            if (p == null || p.m_20148_().equals(self.m_20148_())) {
                continue;
            }
            com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo d =
                    com.dbzlegacy.adaptivedifficulty.dojo.DojoService.byMaster(p.m_20148_().toString());
            String name = p.m_7755_().getString();
            if (d != null && d.open && name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private static void openReleasePick(ServerPlayer player, int page) {
        List<String> cards = actionableCards(SparGuiApi.apprenticeCards(player));
        int pages = UltraPickHelper.pageCount(cards.size(), CARDS_PER_PAGE);
        int pg = UltraPickHelper.clampPage(page, pages);
        String back = UltraPickHelper.pageArg("pick_release", pg);
        UltraScreenSpec spec = dsub(back)
                .line(UltraStyle.header("Release an apprentice"))
                .line(UltraStyle.LABEL + "Choose an apprentice. You confirm on the next page.");
        if (cards.isEmpty()) {
            spec.line(UltraStyle.dim("No apprentices to release. Recruit one from Masters & Disciples first."));
        }
        UltraPickHelper.pageLabel(spec, pg, pages);
        spec.buttonsAfterLines();
        int placed = 0;
        for (String card : UltraPickHelper.pageSlice(cards, CARDS_PER_PAGE, pg)) {
            String[] parts = splitCard(card);
            String arg = parts[0].trim();
            String label = parts.length > 1 && !parts[1].isBlank() ? parts[1].trim() : arg;
            String nav = "page:pick_confirm:mentor_release|" + back + "|" + arg;
            // A picker: normal style, plain name.
            if (placed % 2 == 0) {
                spec.buttonLeft(nav, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(nav, label, UltraStyle.STYLE_NORMAL);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        UltraPickHelper.placePrevNext(spec, "pick_release", pg, pages);
        spec.back();
        spec.send(player);
    }

    private static void openAdmin(ServerPlayer player) {
        if (!StaffAccess.isStaff(player)) {
            openHome(player);
            return;
        }
        Map<String, String> ph = SparGuiApi.placeholders(player);
        boolean active = "true".equalsIgnoreCase(ph.get("session_active"));
        String partner = ph.getOrDefault("partner", "");
        UltraScreenSpec spec = sub("admin")
                .line(UltraStyle.header("Staff spar tools"))
                .labelValue("Session", active ? "in progress" : "not running")
                .labelValue("Partner", partner == null || partner.isBlank() ? "none" : partner)
                .buttonsAfterLines();
        spec.buttonLeft("do:admin:save", UltraStyle.confirm("Save data"), UltraStyle.STYLE_CONFIRM)
                .buttonRight("do:admin:status", UltraStyle.LABEL + "Show status", UltraStyle.STYLE_NORMAL)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }
}
