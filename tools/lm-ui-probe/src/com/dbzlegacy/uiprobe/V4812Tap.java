package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.client.MenuSlide;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.12 Part D probe (test only): a tap the server drops is never silent, and a click during the 160 ms page-open
 * slide lands where the button is drawn.
 *
 * <p>Drops: {@link UltraGuiActions#dispatch} with a blank action id records the reason, screen id and raw action id
 * ({@link UltraGuiActions#lastDropped}, the same text as the warn log) and messages the player
 * {@link UltraGuiActions#DROPPED_LINE}. The qualify-null guard can't be reached (qualify always returns a value), so
 * the audit checks it in the source. Slide: {@link MenuSlide}, the formula the client's click and hover both use.
 *
 * <p>Lines: {@code V4812 TAP <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V4812Tap {
    private V4812Tap() {}

    public static void run(ServerPlayer player, Consumer<String> note) {
        try {
            UltraGuiActions.lastDropped = "";
            UltraGuiActions.dispatch(player, "character", "", "{\"page\":\"saga_confirm:probe\"}");
            String blank = UltraGuiActions.lastDropped;
            UltraGuiActions.lastDropped = "";
            UltraGuiActions.dispatch(player, "prestige", "   ", "{}");
            String spaces = UltraGuiActions.lastDropped;
            line(note, "DROP", "a blank action id is a visible drop: reason, screen id and raw action id recorded",
                    blank.equals("missing actionId|character|") && spaces.equals("missing actionId|prestige|   "),
                    "'" + blank + "' / '" + spaces + "'");
            line(note, "DROP", "the player is told the standard line (same as the dispatch catch)",
                    "Something went wrong. Try again, or ask staff if it keeps happening.".equals(UltraGuiActions.DROPPED_LINE),
                    UltraGuiActions.DROPPED_LINE);
            UltraGuiActions.lastDropped = "";
            List<GuiOpenPacket> ok = UltraScreenSpec.captureSends(
                    () -> UltraGuiActions.dispatch(player, "prestige", "page:shop", "{\"screen\":\"prestige\"}"));
            line(note, "DROP", "a normal tap still dispatches (no drop, a page opens)",
                    UltraGuiActions.lastDropped.isEmpty() && !ok.isEmpty(),
                    ok.isEmpty() ? "no page" : ok.get(ok.size() - 1).pageId());

            // ---- SLIDE: a 16 px button at design y 100, origin 0, scale 1.
            float d0 = MenuSlide.offset(0L, false);
            float dHalf = MenuSlide.offset(MenuSlide.TRANSITION_NS / 2, false);
            float dEnd = MenuSlide.offset(MenuSlide.TRANSITION_NS, false);
            line(note, "SLIDE", "the drawn page starts 6 px low and settles by 160 ms (Lite never slides)",
                    d0 == 6f && dHalf > 0f && dHalf < 6f && dEnd == 0f && MenuSlide.offset(0L, true) == 0f,
                    "0ms=" + d0 + " 80ms=" + dHalf + " 160ms=" + dEnd);
            // Drawn at screen 106..122 when the page just opened.
            boolean inBottom = MenuSlide.hits(121.0, d0, 0, 1, 100, 16);
            boolean inTop = MenuSlide.hits(106.5, d0, 0, 1, 100, 16);
            boolean oldBottom = MenuSlide.hits(121.0, 0f, 0, 1, 100, 16);
            line(note, "SLIDE", "right after opening, a click inside the drawn button registers (the old hit rect missed"
                            + " its bottom 6 px)",
                    inBottom && inTop && !oldBottom, "bottom=" + inBottom + " top=" + inTop + " oldBottom=" + oldBottom);
            boolean above = MenuSlide.hits(104.0, d0, 0, 1, 100, 16);
            boolean oldAbove = MenuSlide.hits(104.0, 0f, 0, 1, 100, 16);
            line(note, "SLIDE", "right after opening, a click above the drawn button does not register (the old rect"
                            + " took it)",
                    !above && oldAbove, "above=" + above + " oldAbove=" + oldAbove);
            boolean midIn = MenuSlide.hits(100 + dHalf + 15.5, dHalf, 0, 1, 100, 16);
            boolean midOut = MenuSlide.hits(100 + dHalf + 16.5, dHalf, 0, 1, 100, 16);
            boolean settledIn = MenuSlide.hits(115.0, dEnd, 0, 1, 100, 16);
            boolean settledOut = MenuSlide.hits(116.5, dEnd, 0, 1, 100, 16);
            line(note, "SLIDE", "mid-slide and settled, the hit rect tracks the drawn button exactly",
                    midIn && !midOut && settledIn && !settledOut,
                    "mid " + midIn + "/" + midOut + " settled " + settledIn + "/" + settledOut);
            boolean scaled = MenuSlide.hits(2 * 121.0 + 10, d0 * 1f, 10, 2, 100, 16)
                    == MenuSlide.hits(2 * 121.0 + 10 - d0, 0f, 10, 2, 100, 16);
            line(note, "SLIDE", "the shift is taken off in screen pixels before scaling (matches hover)", scaled,
                    "scale 2, origin 10");
        } catch (Throwable t) {
            line(note, "RUN", "probe ran to the end", false, t.toString());
        }
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4812 TAP " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
