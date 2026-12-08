package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.PracticeSpar;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;

/**
 * 4.8.8 (A): the practice spar pages on the Sparring screen. Sparring Home's "Practice spar" button opens
 * {@link #PAGE}: what a practice spar is, the friendly spar count, the strength picker (one row of four: 25, 50, 75,
 * 100%) and Start. While a practice runs the same page shows the fight and a Stop button. A finished practice opens
 * {@link #PAGE_RESULT}.
 */
public final class PracticeSparScreen {
    private PracticeSparScreen() {}

    public static final String PAGE = "spar_practice";
    public static final String PAGE_RESULT = "spar_practice_result";
    /** Sparring Home's page button for the practice page ({@link UltraPickHelper#placePageButtons} pair). */
    public static final String HOME_BUTTON = PAGE + "|Practice spar";

    /** 4.8.9: the practice page's line about the shadow that can't be knocked out. */
    public static final String SHADOW_STAYS_UP = "Your shadow won't go down. Spar it until the 5-minute clock runs out.";

    /** Four cells on one row: 80 px buttons, 78 px apart on the 350-wide grid (the menu reflows it to 426). */
    private static final int COL4_W = UltraStyle.BTN_MIN_W;
    private static final int COL4_STEP = 78;

    /** The strength picker's actions, in order (one per share). */
    public static List<String> shareActions() {
        List<String> out = new ArrayList<>();
        for (int s : PracticeSpar.SHARES) {
            out.add("do:" + PracticeSpar.ACT_SHARE + ":" + s);
        }
        return out;
    }

    /** Route a practice page. True when it opened one. */
    public static boolean open(ServerPlayer player, String raw, String notice) {
        String lower = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (lower.equals(PAGE)) {
            openPractice(player, notice);
            return true;
        }
        if (lower.equals(PAGE_RESULT)) {
            openResult(player, notice);
            return true;
        }
        return false;
    }

    /** A practice button: apply it and reopen the practice page with the result as a notice. */
    public static boolean handle(ServerPlayer p, String action, String arg) {
        String msg = PracticeSpar.apply(p, action, arg);
        if (msg == null) {
            return false;
        }
        if (PracticeSpar.ACT_FORFEIT.equals(action) && PracticeSpar.result(p.m_20148_()) != null) {
            openResult(p, msg);
        } else {
            openPractice(p, msg);
        }
        return true;
    }

    static UltraScreenSpec sub(String page, String notice) {
        // 4.8.11: with the Sparring tab row (Home lit), like every Sparring page.
        UltraScreenSpec spec = UltraSparScreens.sub(page);
        if (notice != null && !notice.isBlank()) {
            spec.notice(notice);
        }
        return spec;
    }

    static void openPractice(ServerPlayer player, String notice) {
        UltraScreenSpec spec = sub(PAGE, notice);
        PracticeSpar.Practice running = PracticeSpar.practice(player.m_20148_());
        spec.line(UltraStyle.header("Practice spar"));
        if (running != null) {
            long left = com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog.BOUT_TIMEOUT_MS
                    - (System.currentTimeMillis() - running.startAt);
            spec.line(UltraStyle.VALUE + "You're fighting your shadow at " + running.share + "%.");
            spec.line(UltraStyle.labelValue("Time left", BoardSpar.clock(Math.max(0L, left))));
            spec.line(UltraStyle.LABEL + SHADOW_STAYS_UP);
            spec.line(UltraStyle.labelValue("Damage", "you " + (long) running.playerDmg + ", shadow "
                    + (long) running.dummyDmg));
            spec.buttonsAfterLines();
            spec.button("do:" + PracticeSpar.ACT_FORFEIT, UltraStyle.danger("Stop (won't count)"),
                    UltraStyle.STYLE_DANGER).rowGap();
            spec.back();
            spec.send(player);
            return;
        }
        int share = PracticeSpar.share(player.m_20148_());
        boolean dojo = DojoService.dojoOf(player) != null;
        spec.line(UltraStyle.LABEL + "Fight a shadow copy of yourself in your dojo's ring. No other player needed.");
        // 4.8.9: the shadow can't go down, so a counted practice runs to the clock.
        spec.line(UltraStyle.LABEL + SHADOW_STAYS_UP);
        spec.line(UltraStyle.LABEL + "With hits both ways, it counts toward ranked like a friendly spar.");
        spec.line(UltraStyle.LABEL + "No TP or Potential Unlock from practice.");
        spec.line(PracticeSpar.gateLine(player.m_20148_()));
        spec.line(UltraStyle.labelValue("Shadow strength", share + "% of yours"));
        if (!dojo) {
            spec.line(UltraStyle.YELLOW + "Join a dojo first. Practice spars happen in your dojo's ring.");
        }
        spec.buttonsAfterLines();
        int col = 0;
        for (int s : PracticeSpar.SHARES) {
            boolean picked = s == share;
            spec.button("do:" + PracticeSpar.ACT_SHARE + ":" + s,
                    picked ? UltraStyle.confirm(s + "%") : UltraStyle.plain(s + "%"),
                    picked ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL,
                    UltraStyle.COL_L + col * COL4_STEP, spec.row(), COL4_W);
            col++;
        }
        spec.rowGap();
        if (dojo) {
            spec.button("do:" + PracticeSpar.ACT_START, UltraStyle.confirm("Start practice"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        } else {
            spec.buttonLeft("page:dojo_list", "Browse dojos", UltraStyle.STYLE_NORMAL);
            spec.lockedButtonRight("Start practice").rowGap();
        }
        spec.back();
        spec.send(player);
    }

    static void openResult(ServerPlayer player, String notice) {
        UltraScreenSpec spec = sub(PAGE_RESULT, notice);
        PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
        if (r == null) {
            spec.line(UltraStyle.LABEL + "No finished practice spar yet.").buttonsAfterLines();
        } else {
            for (String l : r.lines()) {
                spec.line(l);
            }
            spec.buttonsAfterLines();
            spec.button("do:" + PracticeSpar.ACT_START, UltraStyle.confirm("Practice again at " + r.share() + "%"),
                    UltraStyle.STYLE_CONFIRM).rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** Pins: the Home button opens this page, and the picker offers exactly the four shares in order. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (!HOME_BUTTON.startsWith(PAGE + "|") || !HOME_BUTTON.endsWith("|Practice spar")) {
            bad.add("practice spar: Sparring Home's Practice spar button opens the practice page");
        }
        List<String> want = List.of("do:practice_share:25", "do:practice_share:50", "do:practice_share:75",
                "do:practice_share:100");
        if (!want.equals(shareActions())) {
            bad.add("practice spar: the strength picker's four buttons are 25, 50, 75 and 100%");
        }
        if (UltraStyle.textWidthPx("100%") > UltraStyle.labelMaxWidth(COL4_W)
                || UltraStyle.textWidthPx("Practice spar") > UltraStyle.labelMaxWidth(UltraStyle.BTN_W)) {
            bad.add("practice spar: the picker and Home button labels fit their buttons");
        }
        bad.addAll(PracticeSpar.selfTest());
        return bad;
    }
}
