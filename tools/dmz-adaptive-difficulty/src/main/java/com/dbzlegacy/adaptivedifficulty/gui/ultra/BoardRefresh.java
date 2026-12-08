package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmGuiNetwork;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import com.dbzlegacy.adaptivedifficulty.net.gui.MenuRefresh;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.6 (Part F): a post that leaves the Spar Board (poster logout, the 15-minute expiry, accept, unpost, staff
 * removal) leaves every board that is open right now, not just the next one opened. LM menus render once, so
 * {@code BoardSpar} calls {@link #postGone} at each removal and the board is sent again to the players whose current
 * page is the Spar Board tab ({@link NavHistory#viewing}), on the page they were on ({@code openBoard} clamps a page that
 * emptied to the last one). Nobody else is touched: a player on the accept-ask page, the post page or any other page
 * is not re-rendered.
 *
 * <p>Cheap: it runs only when a post really disappeared, once on the next server tick however many posts went at
 * once, and only for board viewers (the board is an in-memory scan). The re-sent page is marked
 * {@link MenuRefresh#KEY}, so a client that closed the menu (the server cannot tell) drops it instead of popping the
 * board back open.
 */
public final class BoardRefresh {
    private BoardRefresh() {}

    private static final AtomicBoolean QUEUED = new AtomicBoolean();
    /** Test rig: what the last refresh sent, per viewer (page id + body lines), in send order. */
    private static volatile Map<UUID, GuiOpenPacket> last = Map.of();
    private static volatile int runs;

    /** A post left the board: re-send the board to its viewers on the next tick (several removals, one refresh). */
    public static void postGone() {
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || !QUEUED.compareAndSet(false, true)) {
            return;
        }
        // tell (never execute): execute runs at once on the server thread, inside the removal (e.g. mid-render).
        server.m_6937_(new net.minecraft.server.TickTask(server.m_129921_(), () -> {
            QUEUED.set(false);
            refreshNow(server);
        }));
    }

    /** Re-send the board to every online player whose current page is the Spar Board. Returns how many. */
    public static int refreshNow(MinecraftServer server) {
        if (server == null) {
            return 0;
        }
        Map<UUID, GuiOpenPacket> sent = new LinkedHashMap<>();
        // 4.8.11 (C): a board shown with a filter (sparboard_f:<f>) refreshes with that filter.
        Map<UUID, String> viewers = new LinkedHashMap<>(NavHistory.viewing("spar", UltraDojoScreens.TAB_BOARD));
        for (String f : UltraDojoScreens.FILTERS) {
            viewers.putAll(NavHistory.viewing("spar", UltraDojoScreens.PAGE_BOARD_F + f));
        }
        for (Map.Entry<UUID, String> e : viewers.entrySet()) {
            ServerPlayer v = server.m_6846_().m_11259_(e.getKey());
            if (v == null) {
                continue;
            }
            try {
                int page = UltraPickHelper.pageIndex(e.getValue());
                String base = UltraPickHelper.pageBase(e.getValue());
                String filter = base.startsWith(UltraDojoScreens.PAGE_BOARD_F)
                        ? base.substring(UltraDojoScreens.PAGE_BOARD_F.length()) : "all";
                List<GuiOpenPacket> built = UltraScreenSpec.captureSends(
                        () -> UltraDojoScreens.openBoard(v, filter, page, null));
                if (built.isEmpty()) {
                    continue;
                }
                GuiOpenPacket packet = MenuRefresh.mark(built.get(built.size() - 1));
                sent.put(v.m_20148_(), packet);
                // Only an LM client gets it: a player without one (a server-side fake player) has no open menu.
                if (LmNativeNetwork.hasNativeClient(v)) {
                    LmGuiNetwork.sendOpen(v, packet);
                }
            } catch (Throwable t) {
                AdaptiveDifficultyMod.LOGGER.debug("[{}] spar board refresh failed for {}: {}",
                        AdaptiveDifficultyMod.MOD_ID, v.m_7755_().getString(), t.toString());
            }
        }
        last = sent;
        runs++;
        return sent.size();
    }

    /** Test rig: the packets the last refresh built, per viewer. */
    public static Map<UUID, GuiOpenPacket> lastSent() {
        return last;
    }

    /** Test rig: how many refreshes have run (a removal queues one; no removal, no refresh). */
    public static int runs() {
        return runs;
    }

    /** Test rig: forget the last refresh. */
    public static void resetForTest() {
        last = Map.of();
    }

    /** Boot self-test: the refresh rule on the wire. Returns problems (empty when fine). */
    public static List<String> selfTest() {
        return new ArrayList<>(MenuRefresh.selfTest());
    }
}
