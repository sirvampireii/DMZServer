package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLook;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/**
 * LM 4.8.16 probe (test only): the new dojo look waits for the master (DojoLook).
 *
 * <p>A probe dojo is built as today's hall, then its built signature is put back one hall shape (an old-look dojo, as
 * every live dojo is when 4.8.16 lands) with a "master build" (a gold block) in the hall. Lines:
 * {@code V4816 LOOK <AREA> <what>: PASS|FAIL | detail}. The probe dojo is removed afterwards.
 */
public final class V4816Look {
    private V4816Look() {}

    private static Consumer<String> note;

    public static void run(ServerPlayer player, Consumer<String> out,
            java.util.function.BiConsumer<String, java.util.List<GuiOpenPacket>> keep) {
        note = out;
        MinecraftServer server = player.m_20194_();
        ServerLevel lvl = DojoWorld.level(server);
        DojoLayout l = DojoLayout.get();
        if (lvl == null || l == null) {
            line("SETUP", "dojo world and layout loaded", false, "level " + lvl + " layout " + l);
            return;
        }
        // The probe player is the master, so Dojo Home and the new-look page go to a real client (menu check).
        ServerPlayer m = player;
        String name = player.m_7755_().getString();
        DojoStore store = DojoStore.get();
        DojoStore.Dojo had = store.dojos.get(player.m_20148_().toString());
        if (had != null) {
            line("SETUP", "the probe player has no dojo of their own yet (run with -Duiprobe.only=v4816look)", false,
                    had.name);
            return;
        }
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = m.m_20148_().toString();
        d.masterName = name;
        d.name = "Probe Look Dojo";
        d.open = true;
        d.style = "KI";
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 2);
        store.dojos.put(d.masterUuid, d);
        String escrowKey = "probe-look-" + UUID.randomUUID();
        try {
            int current = l.hallVersion;
            line("SETUP", "the shipped hall shape is 5 (the new look)", current == 5, "hallVersion " + current);
            line("NEW", "a dojo never built has no new look waiting (it builds as the new look)", !DojoLook.pending(d),
                    "pending " + DojoLook.pending(d));
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            line("NEW", "a new dojo is built as hall " + current, d.builtSignature.endsWith("|h=" + current)
                    && !DojoLook.pending(d), d.builtSignature);

            // An old-look dojo: built signature one shape back, a master build in the hall, records to keep.
            String oldSig = d.builtSignature.replace("|h=" + current, "|h=" + (current - 1));
            d.builtSignature = oldSig;
            d.points = 4321;
            d.clout = 77;
            DojoStore.Escrow esc = new DojoStore.Escrow();
            esc.boutId = escrowKey;
            esc.kind = "POINTS";
            esc.amount = 55;
            esc.aDojo = d.masterUuid;
            store.escrow.put(escrowKey, esc);
            BlockPos mark = markCell(lvl, l, DojoWorld.plotCorner(d.plot));
            lvl.m_46597_(mark, Blocks.f_50074_.m_49966_());   // gold block
            line("WAIT", "an old-look dojo has the new look waiting; its shape stays the old one",
                    DojoLook.pending(d) && DojoState.of(d).hall == current - 1, "hall " + DojoState.of(d).hall);
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            line("WAIT", "a build check while waiting rebuilds nothing (master build intact, signature unchanged)",
                    oldSig.equals(d.builtSignature) && lvl.m_8055_(mark).m_60713_(Blocks.f_50074_),
                    d.builtSignature + " | " + lvl.m_8055_(mark));
            String held = DojoLook.holdText(d, DojoBuildRisk.upgradeKey(DojoCatalog.TRAINING));
            line("HOLD", "a room purchase that would rebuild a part is held, with the plain reason",
                    held != null && held.contains("new look waiting") && held.contains("Nothing was spent"), held);
            String heldStyle = DojoLook.holdText(d, DojoBuildRisk.styleKey("MELEE"));
            line("HOLD", "a style change is held too", heldStyle != null, String.valueOf(heldStyle));
            DojoService.view(player.m_20148_(), d.masterUuid);
            GuiOpenPacket home = last(click(player, "dojo", "page:dojo", "dojo"));
            if (home != null) {
                keep.accept("v4816look home", java.util.List.of(home));
            }
            line("MENU", "Dojo Home offers \"See the new look\" in the waiting-on-you slot",
                    home != null && home.buttonsJson().contains("page:" + DojoLook.PAGE)
                            && home.buttonsJson().contains("See the new look"), home == null ? "no page" : home.pageId());
            GuiOpenPacket look = last(click(player, "dojo", "page:" + DojoLook.PAGE, "dojo"));
            if (look != null) {
                keep.accept("v4816look new look page", java.util.List.of(look));
            }
            line("MENU", "the new-look page shows the warning and the one confirm button",
                    look != null && look.linesJson().contains("is cleared")
                            && look.buttonsJson().contains("do:" + DojoLook.ACTION)
                            && look.buttonsJson().contains("Rebuild with the new look"),
                    look == null ? "no page" : look.pageId());
            String page = String.join(" / ", DojoLook.pageLines(d));
            line("PAGE", "the new-look page warns that builds inside the hall and rooms are cleared, and what stays",
                    page.contains("is cleared") && page.contains("pick up what you want to keep first")
                            && page.contains("trophies and wagers all stay"), page);

            // Confirm: the whole plot rebuilds once as the new look; records stay.
            GuiOpenPacket after0 = last(click(player, "dojo", "do:" + DojoLook.ACTION, DojoLook.PAGE));
            String msg = after0 == null ? "no page" : after0.pageId();
            DojoPlacer.finishNow();
            line("CONFIRM", "confirming rebuilds the whole plot once as the new look",
                    d.builtSignature.endsWith("|h=" + current) && !DojoLook.pending(d) && d.lookHall == current,
                    msg + " | " + d.builtSignature);
            line("CONFIRM", "the rebuild cleared the build inside the hall (as the page warned)",
                    !lvl.m_8055_(mark).m_60713_(Blocks.f_50074_), String.valueOf(lvl.m_8055_(mark)));
            DojoStore.Escrow after = store.escrow.get(escrowKey);
            line("KEEP", "points, clout, upgrades and wager escrow are untouched by the rebuild",
                    d.points == 4321 && d.clout == 77 && DojoService.arenas(d) == 2 && after != null
                            && after.amount == 55, "points " + d.points + " clout " + d.clout + " escrow " + after);
            line("HOLD", "after confirming, purchases are not held",
                    DojoLook.holdText(d, DojoBuildRisk.upgradeKey(DojoCatalog.TRAINING)) == null, "");
            DojoWorld.ensureBuilt(server, d);
            DojoPlacer.finishNow();
            line("ONCE", "a later build check does not rebuild again", d.builtSignature.endsWith("|h=" + current),
                    d.builtSignature);

            // Staff rebuild of an old-look dojo builds the new look straight away.
            d.builtSignature = oldSig;
            d.lookHall = 0;
            boolean ok = DojoWorld.rebuild(server, d);
            DojoPlacer.finishNow();
            line("STAFF", "a staff rebuild builds the new look", ok && d.builtSignature.endsWith("|h=" + current)
                    && !DojoLook.pending(d), d.builtSignature);
        } catch (Throwable t) {
            line("RUN", "probe ran", false, t.toString());
        } finally {
            store.escrow.remove(escrowKey);
            store.dojos.remove(d.masterUuid);
            store.markDirty();
        }
    }

    private static java.util.List<GuiOpenPacket> click(ServerPlayer p, String screen, String action, String page) {
        com.google.gson.JsonObject args = new com.google.gson.JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        return com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec.captureSends(
                () -> com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions.dispatch(p, screen, action,
                        args.toString()));
    }

    private static GuiOpenPacket last(java.util.List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    /** An air cell inside the hall, above the floor (where a master might put something). */
    private static BlockPos markCell(ServerLevel lvl, DojoLayout l, BlockPos corner) {
        for (int dx = 0; dx < 30; dx++) {
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos p = corner.m_7918_(40 + dx, l.floorY + dy, 30);
                if (lvl.m_8055_(p).m_60795_()) {
                    return p;
                }
            }
        }
        return corner.m_7918_(40, l.floorY + 1, 30);
    }

    private static void line(String area, String what, boolean pass, String detail) {
        note.accept("V4816 LOOK " + area + " " + what + ": " + (pass ? "PASS" : "FAIL") + " | " + detail);
    }
}
