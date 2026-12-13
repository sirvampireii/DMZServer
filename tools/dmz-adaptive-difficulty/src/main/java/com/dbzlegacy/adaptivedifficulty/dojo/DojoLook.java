package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.16: the new dojo look (pagoda shell and furnished rooms, one {@link DojoLayout#hallVersion} bump) waits for the
 * master. A rebuild writes every cell of its boxes, so a whole-plot rebuild clears whatever the master built inside the
 * hall and rooms, and nothing records those blocks: the build-risk scan ({@link DojoBuildRisk}) can only read a plot
 * against today's structure files, which no longer match an old-look plot.
 *
 * <p>So a dojo built as an older hall shape keeps that shape ({@link DojoState#hall}) until its master confirms on the
 * new-look page (Dojo Home). Until then: the master is told at each login; the plot is never rebuilt automatically; and a
 * purchase that would rebuild any part (a room, ring or capacity step that changes the hall tier, a style, a banner) is
 * held with a plain message, so no part rebuild can clear builds without the warning. Confirming rebuilds the whole plot
 * once. The dojo record, points, clout, upgrades, trophies (record and displays) and wager escrow are untouched, as in
 * every rebuild. Staff rebuilds, reopening and a new dojo build as the new look straight away.
 */
public final class DojoLook {
    private DojoLook() {}

    /** The page that explains the new look and holds the confirm button. */
    public static final String PAGE = "dojo_new_look";
    /** The confirm action ({@code do:} prefix in menus). */
    public static final String ACTION = "dojo_new_look";

    /** The hall shape {@code d}'s plot is built as, or 0 when it has no readable build. */
    static int builtHall(Dojo d) {
        DojoState was = d == null ? null : DojoState.parse(d.builtSignature);
        return was == null ? 0 : was.hall;
    }

    /** True when {@code d} is built as an older hall shape and its master has not confirmed the new look yet. */
    public static boolean pending(Dojo d) {
        if (d == null) {
            return false;
        }
        int built = builtHall(d);
        int current = DojoState.currentHall();
        return built > 0 && built < current && d.lookHall < current;
    }

    /** The hall shape {@code d} should be built as now: its built shape while the new look waits, else today's. */
    static int targetHall(Dojo d) {
        return pending(d) ? builtHall(d) : DojoState.currentHall();
    }

    /**
     * The message a purchase gets while the new look waits and the purchase would rebuild part of the plot (null to go
     * ahead). {@code key} is a {@link DojoBuildRisk} purchase key.
     */
    public static String holdText(Dojo d, String key) {
        if (!pending(d)) {
            return null;
        }
        DojoState after = DojoBuildRisk.after(d, key);
        if (after == null || DojoPlacer.plan(DojoState.of(d), after).isEmpty()) {
            return null;
        }
        return "Your dojo has a new look waiting. Rebuild with the new look on Dojo Home first (it clears anything you"
                + " built inside the hall and rooms), then try this again. Nothing was spent.";
    }

    /** The lines the new-look page shows above its button. */
    public static List<String> pageLines(Dojo d) {
        List<String> out = new ArrayList<>();
        out.add(UltraStyle.header("A new look for " + d.name));
        out.add(UltraStyle.VALUE + "Dojos have a new look inside and out: stacked roofs, deep eaves and lanterns, and"
                + " rooms with tatami, screens and a focal wall.");
        out.add(UltraStyle.danger("Rebuilding replaces the whole dojo. Anything you built inside the hall or the rooms"
                + " is cleared, so pick up what you want to keep first."));
        out.add(UltraStyle.LABEL + "Members, points, clout, upgrades, trophies and wagers all stay. Until you rebuild,"
                + " upgrades, style and banner changes wait.");
        return out;
    }

    /** The master confirms: the whole plot rebuilds once with the new look. */
    public static String confirm(ServerPlayer p) {
        Dojo d = DojoService.byMaster(p.m_20148_().toString());
        if (d == null) {
            return "Only a dojo's master can rebuild it with the new look.";
        }
        if (!pending(d)) {
            return d.name + " already has the new look.";
        }
        d.lookHall = DojoState.currentHall();
        DojoStore.get().markDirty();
        AdaptiveDifficultyMod.LOGGER.info("[{}] {} confirmed the new dojo look for {} (hall {} -> {})",
                AdaptiveDifficultyMod.MOD_ID, p.m_7755_().getString(), d.name, builtHall(d), d.lookHall);
        DojoWorld.ensureBuilt(p.m_20194_(), d);
        return "Rebuilding " + d.name + " with the new look. It takes a moment.";
    }

    /** A master whose dojo waits for the new look hears about it when they log in (each login until they confirm). */
    public static void onLogin(ServerPlayer master) {
        Dojo d = DojoService.byMaster(master.m_20148_().toString());
        if (pending(d)) {
            master.m_213846_(Component.m_237113_(UltraStyle.noticeLine(d.name + " has a new look waiting. Open Dojo"
                    + " Home to see it and rebuild when you're ready: anything you built inside the hall or rooms will be"
                    + " cleared, so pick it up first. Nothing changes until you confirm.")));
        }
    }
}
