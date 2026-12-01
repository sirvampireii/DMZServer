package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.data.LmPlayerStore;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.6 (E): the 4-step Sparring &amp; Dojo guide shows once per account, built the way the 4.7.63 Difficulty
 * guide is ({@link DifficultyTutorial}).
 *
 * <p>Completion lives in the player's LM record ({@link LmPlayerStore}, key {@value #KEY}), keyed by the account UUID
 * (not the character id). Every character slot shares it, and a slot switch, race change or DMZ reset never touches
 * it. Missing key = not done, so every player sees the guide on their first Sparring or Dojo open, once.
 *
 * <p>Steps 1 to 3 draw on the Sparring screen (tabs Home | Leaderboard | Spar Board), Step 4 on the Dojo screen (tabs
 * Home | Upgrades | Wars). Finishing ("Got it" on Step 4) and Skip (every step) both mark it done and land on the Home
 * of the system the step is in. "How sparring works" (Sparring Home) and "How sparring and dojos work" (Dojo Home)
 * replay it by the guide's own page ids and never clear the mark. Routing is server side
 * ({@link UltraSparScreens#open}, {@link UltraDojoScreens#openSystem}), so every client behaves the same; only the
 * two Homes are ever rerouted, never the Spar Board, the challenge page or any Dojo page.
 *
 * <p>Every number in the copy comes from the code that owns it: the ranked gate ({@link DojoCatalog#RANKED_GATE}),
 * the bout clock ({@link DojoCatalog#BOUT_TIMEOUT_MS}), Friendly Fist saves ({@link BoardSpar#FF_SAVES}), the war
 * sign-up window ({@link DojoWar#SIGNUP_MS}) and the founding grant ({@link DojoCatalog#FOUNDING_GRANT}).
 */
public final class SparringTutorial {
    private SparringTutorial() {}

    public static final String KEY = "lm_sparring_tutorial";

    /** The guide's own page ids: always their step (replay), whatever the player's state. */
    public static final String PAGE_STEP1 = "spar_guide";
    public static final String PAGE_STEP2 = "spar_guide_first";
    public static final String PAGE_STEP3 = "spar_guide_ring";
    public static final String PAGE_STEP4 = "dojo_guide";
    /** Do-action on Skip (every step) and on "Got it" (Step 4): mark done, land on that system's Home. */
    public static final String ACT_DONE = "spar_guide_done";

    public static final int STEPS = 4;

    /** Where a Sparring or Dojo page id lands. */
    public enum View { STEP1, STEP2, STEP3, STEP4, HOME, OTHER }

    public static boolean done(ServerPlayer player) {
        return player != null && done(player.m_20148_());
    }

    public static boolean done(UUID account) {
        if (account == null) {
            return false;
        }
        CompoundTag root = LmPlayerStore.root(account);
        return root.m_128441_(KEY) && root.m_128469_(KEY).m_128471_("done");
    }

    /** Mark the guide done for the account and write the record now (survives a crash or relog right after). */
    public static void markDone(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.m_20148_();
        CompoundTag t = new CompoundTag();
        t.m_128379_("done", true);
        t.m_128356_("at", System.currentTimeMillis());
        LmPlayerStore.root(id).m_128365_(KEY, t);
        LmPlayerStore.flush(id);
    }

    /**
     * Pure routing rule. The four guide ids always open their step (replay). The Sparring Home ids ({@code main},
     * {@code home}, blank) and the Dojo Home ids ({@code main}, {@code home}, {@code dojo}, {@code dojo_home}) open
     * Step 1 until the guide is done, then Home. Every other page id is never rerouted.
     */
    public static View route(String page, boolean done) {
        String p = page == null ? "" : page.trim().toLowerCase(Locale.ROOT);
        switch (p) {
            case PAGE_STEP1:
                return View.STEP1;
            case PAGE_STEP2:
                return View.STEP2;
            case PAGE_STEP3:
                return View.STEP3;
            case PAGE_STEP4:
                return View.STEP4;
            case "", "main", "home", "dojo", "dojo_home":
                return done ? View.HOME : View.STEP1;
            default:
                return View.OTHER;
        }
    }

    /**
     * Open the step {@code view} names. False for {@link View#HOME} and {@link View#OTHER} (the caller opens its own
     * page).
     */
    public static boolean openStep(ServerPlayer player, View view) {
        if (player == null || view == null) {
            return false;
        }
        switch (view) {
            case STEP1 -> openStep1(player);
            case STEP2 -> openStep2(player);
            case STEP3 -> openStep3(player);
            case STEP4 -> openStep4(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Skip guide / Got it ({@code do:spar_guide_done}): mark the guide done and open the Home of the system the step
     * sits in (Dojo Home from Step 4, Sparring Home from Steps 1 to 3). False for any other action.
     */
    public static boolean handle(ServerPlayer viewer, ServerPlayer data, String screen, String action) {
        if (!ACT_DONE.equals(action) || viewer == null) {
            return false;
        }
        markDone(data == null ? viewer : data);
        if ("dojo".equals(screen)) {
            UltraGui.open(viewer, "dojo", "home");
        } else {
            UltraGui.open(viewer, "spar", "main");
        }
        return true;
    }

    // ------------------------------------------------------------------ copy

    /** One step: title, the opening sentence, the label/value rows, an optional closing line. */
    record Step(String title, String intro, String[][] rows, String closing) {}

    /** "1 spar", "3 spars". */
    static String count(long n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    static Step step(int n) {
        long gate = DojoCatalog.RANKED_GATE;
        long boutMin = Math.max(1L, DojoCatalog.BOUT_TIMEOUT_MS / 60_000L);
        long saves = BoardSpar.FF_SAVES;
        long signupSec = Math.max(1L, DojoWar.SIGNUP_MS / 1000L);
        long grant = DojoCatalog.FOUNDING_GRANT;
        return switch (n) {
            case 1 -> new Step("What is sparring",
                    "Sparring is how you fight other players for real stakes - in a ring, with rules.",
                    new String[][] {
                            {"Friendly:", "practice. No TP, no cost, nothing lost."},
                            {"Ranked:", "pays spar TP and counts on the leaderboard."},
                            {"The gate:", "ranked opens after " + count(gate, "friendly spar", "friendly spars")
                                    + " that count."},
                            {"Where:", "a dojo ring. No dojo, no spar - join or found one."}},
                    "You only see this guide once. Replay it any time from Sparring Home or Dojo Home.");
            case 2 -> new Step("Your first spar",
                    "Post on the board, or challenge one player. Four choices on the post:",
                    new String[][] {
                            // 4.8.8 (B6): the gate in words (the row fits one line: 57 characters)
                            {"Kind:", "friendly, or ranked after "
                                    + count(gate, "counted friendly spar", "counted friendly spars") + "."},
                            {"Wager:", "optional, coins or Dojo Points. Winner takes both."},
                            {"Looking for:", "TP, Potential Unlock (friendly) or anything."},
                            {"Accepting:", "check the kind and stake. You match the wager."},
                            {"Solo:", "a practice spar on Sparring Home counts too."}},
                    "When they accept, you're both sent to the poster's ring.");
            case 3 -> new Step("In the ring",
                    "You're in the poster's ring. " + count(boutMin, "minute", "minutes")
                            + " on the clock, most damage wins.",
                    new String[][] {
                            {"Keep fighting:", "hit early, keep hitting, or the bout ends."},
                            {"Friendly Fist:", count(saves, "save", "saves") + " a bout, then a knockdown is a KO."},
                            {"Step out:", "you're put back. Warp away and you lose."},
                            {"Give up:", "forfeit on the Spar Board. They win the wager."},
                            {"Afterwards:", "see what you earned, and ask for a rematch."}},
                    null);
            default -> new Step("Your dojo",
                    "A dojo is your team's home. You spar in its rings, fight wars as a team, and train with a master.",
                    new String[][] {
                            {"Found or join:", "it's free. Your first dojo gets " + count(grant, "point", "points")
                                    + "."},
                            {"Points:", "host spars, train, win wars. Spend on upgrades."},
                            {"Wars:", "master or elite declares. Join within " + count(signupSec, "second",
                                    "seconds") + "."},
                            {"Build:", "master only. An upgrade can destroy your builds."},
                            {"Rooms:", "meditate for mastery, train for TP, more per tier."}},
                    null);
        };
    }

    /** Header text: {@code Step 2 of 4 - Your first spar}. */
    static String headerText(int n) {
        return DifficultyGuide.stepLabel(n, STEPS) + " - " + step(n).title();
    }

    /** Step {@code n}'s header and label rows as plain text ("Friendly: practice. ..."), for the UI probe's fit check. */
    public static List<String> plainRows(int n) {
        List<String> out = new ArrayList<>();
        out.add(headerText(n));
        for (String[] row : step(n).rows()) {
            out.add(row[0] + " " + row[1]);
        }
        return out;
    }

    // ------------------------------------------------------------------ pages

    /** Skip (every step) and Got it (Step 4). */
    static final String GUIDE_DONE = "do:" + ACT_DONE;

    /** Steps 1 to 3: the Sparring screen, tabs Home | Leaderboard | Spar Board, Home active. */
    private static UltraScreenSpec sparBase(String page) {
        return UltraScreenSpec.of("spar")
                .fitMenu()
                .title("Sparring")
                .page(page)
                .activeTab("home")
                .tabs("home|Home", "leaderboard|Leaderboard", "sparboard|Spar Board");
    }

    /** Step 4: the Dojo screen, tabs Home | Upgrades | Wars, Home active. */
    private static UltraScreenSpec dojoBase(String page) {
        return UltraScreenSpec.of("dojo")
                .fitMenu()
                .title("Dojo")
                .page(page)
                .activeTab("home")
                .tabs("home|Home", "dojo_upgrades|Upgrades", "dojo_wars|Wars");
    }

    /** Header (gold bold), progress dots, then the step's body: the sentence, the rows, the closing line. */
    private static void body(UltraScreenSpec spec, int n) {
        Step s = step(n);
        spec.line(UltraStyle.header(headerText(n)))
                .line(UltraStyle.LABEL + "Progress " + DifficultyGuide.dots(n, STEPS))
                .line(UltraStyle.VALUE + s.intro());
        for (String[] row : s.rows()) {
            spec.labelValue(row[0], row[1]);
        }
        if (s.closing() != null) {
            spec.line(UltraStyle.LABEL + s.closing());
        }
        spec.buttonsAfterLines();
    }

    /** Step 1: what sparring is. Back goes to the main menu. */
    static void openStep1(ServerPlayer player) {
        UltraScreenSpec spec = sparBase(PAGE_STEP1);
        body(spec, 1);
        spec.button("page:" + PAGE_STEP2, UltraStyle.confirm("Next: Your first spar"), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.footerGuide("nav:hub", "main menu", GUIDE_DONE);
        spec.send(player);
    }

    /** Step 2: posting and accepting. "Open the Spar Board" is live and does not finish the guide. */
    static void openStep2(ServerPlayer player) {
        UltraScreenSpec spec = sparBase(PAGE_STEP2);
        body(spec, 2);
        spec.buttonLeft("page:" + PAGE_STEP3, UltraStyle.confirm("Next: In the ring"), UltraStyle.STYLE_CONFIRM);
        spec.buttonRight("page:sparboard", UltraStyle.confirm("Open the Spar Board"), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.footerGuide("page:" + PAGE_STEP1, "Step 1", GUIDE_DONE);
        spec.send(player);
    }

    /** Step 3: the in-ring rules. Next crosses into the Dojo system (Step 4). */
    static void openStep3(ServerPlayer player) {
        UltraScreenSpec spec = sparBase(PAGE_STEP3);
        body(spec, 3);
        spec.button("go:dojo|" + PAGE_STEP4, UltraStyle.confirm("Next: Your dojo"), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.footerGuide("page:" + PAGE_STEP2, "Step 2", GUIDE_DONE);
        spec.send(player);
    }

    /** Step 4: the dojo. Got it finishes the guide on Dojo Home; Back returns to Step 3 on the Sparring screen. */
    static void openStep4(ServerPlayer player) {
        UltraScreenSpec spec = dojoBase(PAGE_STEP4);
        body(spec, 4);
        spec.button(GUIDE_DONE, UltraStyle.confirm("Got it - take me to Dojo Home"), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.footerGuide("go:spar|" + PAGE_STEP3, "Step 3", GUIDE_DONE);
        spec.send(player);
    }

    // ------------------------------------------------------------------ self-test

    /** Body lines a step may wrap to (12 with the header and dots: about 294 px with the buttons and footer). */
    static final int MAX_BODY_LINES = 10;

    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        for (boolean done : new boolean[] {false, true}) {
            if (route(PAGE_STEP1, done) != View.STEP1 || route(PAGE_STEP2, done) != View.STEP2
                    || route(PAGE_STEP3, done) != View.STEP3 || route(PAGE_STEP4, done) != View.STEP4
                    || route("SPAR_GUIDE", done) != View.STEP1) {
                bad.add("the four guide ids always open their step (done=" + done + ")");
            }
        }
        // Sparring Home (main, home, blank) and Dojo Home (main, home, dojo, dojo_home).
        for (String home : new String[] {"main", "home", "", null, "dojo", "dojo_home"}) {
            if (route(home, false) != View.STEP1) {
                bad.add("a player who has not finished the guide opens Step 1 from Home (" + home + ")");
            }
            if (route(home, true) != View.HOME) {
                bad.add("a player who finished or skipped the guide opens Home, never the guide (" + home + ")");
            }
        }
        // Replay never clears the mark: route is pure and nothing in this class writes done=false.
        if (route(PAGE_STEP1, true) != View.STEP1 || route("main", true) != View.HOME) {
            bad.add("replay opens Step 1 and Home stays Home afterwards");
        }
        // The board, the challenge page, posting, accepting, results and every Dojo page are never rerouted.
        for (String other : new String[] {"sparboard", "sparboard:1", "board", "pick_challenge", "pick_challenge:2",
                "board_post", "board_accept:x", "result", "leaderboard", "weights", "settings", "dojo_upgrades",
                "upgrades", "dojo_wars", "wars", "dojo_members", "dojo_settings", "dojo_list", "dojo_view:x",
                "found", "dojo_mine", "guide", "guide_done"}) {
            for (boolean done : new boolean[] {false, true}) {
                if (route(other, done) != View.OTHER) {
                    bad.add("other pages are never rerouted (" + other + ")");
                }
            }
        }
        // Copy: every label row on one line, every step within the line budget, ASCII only, numbers from the code.
        int fit = UltraStyle.bodyTextFitPx(UltraStyle.MENU_W, -1);
        for (int n = 1; n <= STEPS; n++) {
            Step s = step(n);
            int lines = UltraStyle.wrapBody(UltraStyle.VALUE + s.intro(), fit).size();
            if (lines > 2) {
                bad.add("Step " + n + " opening sentence is over two lines");
            }
            for (String[] row : s.rows()) {
                int w = UltraStyle.wrapBody(UltraStyle.labelValue(row[0], row[1]), fit).size();
                if (w != 1) {
                    bad.add("Step " + n + " row wraps: " + row[0]);
                }
                lines += w;
            }
            if (s.closing() != null) {
                lines += UltraStyle.wrapBody(UltraStyle.LABEL + s.closing(), fit).size();
            }
            if (lines > MAX_BODY_LINES || s.rows().length + 2 > 7) {
                bad.add("Step " + n + " body is " + lines + " lines (max " + MAX_BODY_LINES + ")");
            }
            StringBuilder all = new StringBuilder(headerText(n)).append(s.intro());
            for (String[] row : s.rows()) {
                all.append(row[0]).append(row[1]);
            }
            for (char ch : all.toString().toCharArray()) {
                if (ch > 0x7F) {
                    bad.add("non-ASCII in Step " + n);
                    break;
                }
            }
        }
        if (!headerText(1).equals("Step 1 of 4 - What is sparring") || !headerText(4).equals("Step 4 of 4 - Your dojo")) {
            bad.add("step headers read Step N of 4");
        }
        if (!step(1).rows()[2][1].contains(String.valueOf(DojoCatalog.RANKED_GATE))
                || !step(3).rows()[1][1].startsWith(BoardSpar.FF_SAVES + " ")
                || !step(4).rows()[2][1].contains(String.valueOf(DojoWar.SIGNUP_MS / 1000L))
                || !step(4).rows()[0][1].contains(String.valueOf(DojoCatalog.FOUNDING_GRANT))) {
            bad.add("guide numbers come from the gate, Friendly Fist, war sign-up and founding constants");
        }
        return bad;
    }
}
