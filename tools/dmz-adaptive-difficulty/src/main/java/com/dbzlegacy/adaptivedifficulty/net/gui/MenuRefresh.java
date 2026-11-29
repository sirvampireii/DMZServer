package com.dbzlegacy.adaptivedifficulty.net.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/**
 * LM 4.8.6 (Part F): a menu page the server re-sends on its own (not because the player clicked), today the Spar Board
 * when a post leaves it. The server only knows the last page it sent; the player may have closed the menu since. So a
 * re-sent page carries {@code "refreshOnly": true} in its layoutJson, and the client draws it only over the same page
 * (same screen, same page id apart from a trailing {@code :<n>} page index). Closed menu or another page: dropped, so a
 * refresh never pops a menu open on someone who walked away from it.
 */
public final class MenuRefresh {
    private MenuRefresh() {}

    /** layoutJson key: draw this packet only over the same page. */
    public static final String KEY = "refreshOnly";

    /** {@code p} as a refresh: the same packet with {@code refreshOnly} set in its layoutJson. */
    public static GuiOpenPacket mark(GuiOpenPacket p) {
        if (p == null) {
            return null;
        }
        JsonObject o;
        try {
            o = JsonParser.parseString(p.layoutJson()).getAsJsonObject();
        } catch (Throwable t) {
            o = new JsonObject();
        }
        o.addProperty(KEY, true);
        return new GuiOpenPacket(p.screenId(), p.title(), p.pageId(), p.tabsJson(), p.activeTab(), p.linesJson(),
                p.buttonsJson(), p.panelWidth(), p.panelHeight(), o.toString(), p.inputsJson());
    }

    /** True when {@code p} is a server-side refresh. */
    public static boolean isRefresh(GuiOpenPacket p) {
        if (p == null || p.layoutJson() == null || !p.layoutJson().contains(KEY)) {
            return false;
        }
        try {
            JsonObject o = JsonParser.parseString(p.layoutJson()).getAsJsonObject();
            return o.has(KEY) && o.get(KEY).getAsBoolean();
        } catch (Throwable t) {
            return false;
        }
    }

    /** {@code page:2} -> {@code page}; no trailing index: unchanged. */
    static String pageBase(String page) {
        if (page == null) {
            return "";
        }
        int colon = page.lastIndexOf(':');
        if (colon <= 0 || colon == page.length() - 1) {
            return page;
        }
        for (int i = colon + 1; i < page.length(); i++) {
            if (!Character.isDigit(page.charAt(i))) {
                return page;
            }
        }
        return page.substring(0, colon);
    }

    /**
     * Client side: show {@code incoming} over {@code shown} (null = no LM menu open)? A normal open always shows; a
     * refresh only over the same page (its page index may change: a page that emptied clamps to the last one).
     */
    public static boolean keep(GuiOpenPacket shown, GuiOpenPacket incoming) {
        if (!isRefresh(incoming)) {
            return true;
        }
        return shown != null && shown.screenId().equals(incoming.screenId())
                && pageBase(shown.pageId()).equals(pageBase(incoming.pageId()));
    }

    /** Boot self-test of the pure rule. Returns problems (empty when fine). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        GuiOpenPacket board = new GuiOpenPacket("spar", "Sparring", "sparboard:1", "[]", "sparboard", "[]", "[]", 300,
                200, "{\"center\":true}");
        GuiOpenPacket board0 = new GuiOpenPacket("spar", "Sparring", "sparboard", "[]", "sparboard", "[]", "[]", 300,
                200, "{\"center\":true}");
        GuiOpenPacket accept = new GuiOpenPacket("spar", "Sparring", "board_accept:ab", "[]", "", "[]", "[]", 300,
                200, "{\"center\":true}");
        GuiOpenPacket refresh = mark(board);
        if (isRefresh(board) || !isRefresh(refresh) || !refresh.pageId().equals("sparboard:1")
                || !refresh.linesJson().equals(board.linesJson())) {
            bad.add("menu refresh: the re-sent page is the same page, marked refreshOnly");
        }
        if (!keep(null, board) || !keep(accept, board)) {
            bad.add("menu refresh: a normal open always shows");
        }
        if (keep(null, refresh) || keep(accept, refresh) || !keep(board, refresh) || !keep(board0, refresh)
                || !keep(board, mark(board0))) {
            bad.add("menu refresh: a refresh shows only over the same page (closed menu or another page: dropped)");
        }
        if (!"sparboard".equals(pageBase("sparboard:12")) || !"board_accept:ab".equals(pageBase("board_accept:ab"))
                || !"x:".equals(pageBase("x:"))) {
            bad.add("menu refresh: the page index is the trailing :<digits> only");
        }
        return bad;
    }
}
