package com.dbzlegacy.adaptivedifficulty.progression.shop;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * 4.8.9 (C): the starter kit fires once per account, not once per DMZ Ultra character slot.
 *
 * <p>CustomStartingGear ({@code ModEventHandler.playerLogin}) and Capsule ({@code StarterLoot.playerLogin}) grant their
 * starter kit at {@code PlayerLoggedInEvent} LOWEST when the player's {@code getPersistentData().PlayerPersisted} lacks
 * their flag ({@link #CSG}, {@link #CAPSULE}). CSG clears the whole inventory first (the live config grants only a
 * wallet and has no wipe blacklist). Ultra keeps {@code PlayerPersisted} per slot ({@code ForgeDataPart}; neither flag
 * is an {@code AccountKeys} key), so a slot that never had the kit wipes the inventory at its first real login. The
 * switch itself never fires the grants: {@code SwitchEngine.request} applies the slot in place and
 * {@code ListenerReplay} replays only {@code com.dmzultra.*} listeners.
 *
 * <p>The fix: at login ({@code DifficultyEvents.onStarterKitSlots}, priority LOW) LM stamps each flag that is missing
 * live but set on any of the player's other slots. LOW runs after Ultra's only login listener
 * ({@code SlotService.login}, HIGHEST: it reconciles the index and stamp and applies no slot record, so live
 * {@code PlayerPersisted} at login is the player file's) and before CSG and Capsule (LOWEST). A player with no flagged
 * slot anywhere is left alone, so a new player's first login still gets the kit once. {@link SlotRecordCapture} saves
 * live {@code PlayerPersisted} into the active slot at logout, so the stamp heals the slot by itself. DUK agents are
 * skipped. Without Ultra's slots nothing happens.
 */
public final class StarterKitSlots {
    private StarterKitSlots() {}

    public static final String PERSISTED = "PlayerPersisted";
    /** CustomStartingGear's flag. */
    public static final String CSG = "csg:receivedInventory";
    /** Capsule's flag. */
    public static final String CAPSULE = "capsule:receivedStarter";
    /** The two starter-kit flags, each stamped on its own. No other mod's flag is touched. */
    public static final List<String> FLAGS = List.of(CSG, CAPSULE);

    private static volatile Boolean slotsPresent;

    /** The flags {@code persisted} (a live or slot {@code PlayerPersisted}) does not carry. */
    public static List<String> missing(CompoundTag persisted) {
        List<String> out = new ArrayList<>();
        for (String f : FLAGS) {
            if (persisted == null || !persisted.m_128471_(f)) {
                out.add(f);
            }
        }
        return out;
    }

    /**
     * The flags to stamp: each one missing live that any sibling slot carries. The siblings are read only when a flag
     * is missing live.
     */
    public static List<String> toStamp(CompoundTag livePersisted, Supplier<List<CompoundTag>> siblings) {
        List<String> gone = missing(livePersisted);
        List<String> out = new ArrayList<>();
        if (gone.isEmpty()) {
            return out;
        }
        List<CompoundTag> others = siblings == null ? null : siblings.get();
        if (others == null) {
            return out;
        }
        for (String f : gone) {
            for (CompoundTag o : others) {
                if (o != null && o.m_128471_(f)) {
                    out.add(f);
                    break;
                }
            }
        }
        return out;
    }

    /** Stamps {@code flags} into {@code forgeData}'s {@code PlayerPersisted} (made if absent), as CSG and Capsule read it. */
    public static void stamp(CompoundTag forgeData, List<String> flags) {
        if (forgeData == null || flags == null || flags.isEmpty()) {
            return;
        }
        CompoundTag pp = forgeData.m_128425_(PERSISTED, 10) ? forgeData.m_128469_(PERSISTED) : new CompoundTag();
        for (String f : flags) {
            pp.m_128379_(f, true);
        }
        forgeData.m_128365_(PERSISTED, pp);
    }

    /** CSG's and Capsule's own test: the kit fires when {@code PlayerPersisted} lacks the flag. */
    static boolean wouldGrant(CompoundTag forgeData, String flag) {
        CompoundTag pp = forgeData != null && forgeData.m_128425_(PERSISTED, 10) ? forgeData.m_128469_(PERSISTED)
                : new CompoundTag();
        return !pp.m_128471_(flag);
    }

    /** PlayerLoggedInEvent, priority LOW (after Ultra's HIGHEST, before CSG's and Capsule's LOWEST). */
    public static void onLogin(ServerPlayer player) {
        if (player == null || player instanceof FakePlayer || player.m_20194_() == null) {
            return;
        }
        try {
            // 4.8.7 (D) exemption: an agent login neither stamps nor is stamped.
            if (com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.isDukAgent(player) || !slotsPresent()) {
                return;
            }
            CompoundTag data = com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.get(player);
            if (!com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.isWritable(data)) {
                return;
            }
            CompoundTag live = data.m_128425_(PERSISTED, 10) ? data.m_128469_(PERSISTED) : new CompoundTag();
            List<String> stamp = toStamp(live, () -> StarterKitSlotScan.siblings(player));
            if (stamp.isEmpty()) {
                return;
            }
            stamp(data, stamp);
            AdaptiveDifficultyMod.LOGGER.info("[{}] starter kit already given on another character of {}: set {} so it"
                    + " doesn't fire again on slot {}", AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(),
                    stamp, StarterKitSlotScan.activeSlot(player));
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] starter kit slot check failed for {}: {}", AdaptiveDifficultyMod.MOD_ID,
                    player.m_7755_().getString(), t.toString());
        }
    }

    /** True when DMZ Ultra's character slots are installed and not standing aside. */
    static boolean slotsPresent() {
        Boolean b = slotsPresent;
        if (b == null) {
            try {
                Class.forName("com.dmzultra.slots.SlotStore", false, StarterKitSlots.class.getClassLoader());
                b = Boolean.TRUE;
            } catch (Throwable t) {
                b = Boolean.FALSE;
            }
            slotsPresent = b;
        }
        return b && !StarterKitSlotScan.standingAside();
    }

    // ------------------------------------------------------------------ self-test

    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (!FLAGS.equals(List.of("csg:receivedInventory", "capsule:receivedStarter"))) {
            bad.add("starter kit slots: only CustomStartingGear's and Capsule's flags are stamped");
        }
        // A flagged sibling slot and a flag-less active slot: both flags set live, no grant fires.
        CompoundTag sibling = new CompoundTag();
        stamp(sibling, FLAGS);
        CompoundTag liveData = new CompoundTag();
        List<String> s = toStamp(new CompoundTag(), () -> List.of(new CompoundTag(), sibling.m_128469_(PERSISTED)));
        stamp(liveData, s);
        if (!s.equals(FLAGS) || wouldGrant(liveData, CSG) || wouldGrant(liveData, CAPSULE)) {
            bad.add("starter kit slots: a flagged sibling slot stamps both flags on a flag-less slot, and no kit fires");
        }
        // No flagged slot anywhere: nothing stamped, the kit still fires once.
        CompoundTag fresh = new CompoundTag();
        List<String> none = toStamp(new CompoundTag(), () -> List.of(new CompoundTag()));
        List<String> alone = toStamp(new CompoundTag(), List::of);
        stamp(fresh, none);
        if (!none.isEmpty() || !alone.isEmpty() || !wouldGrant(fresh, CSG) || !wouldGrant(fresh, CAPSULE)) {
            bad.add("starter kit slots: with no flagged slot anywhere nothing is stamped and the kit fires as before");
        }
        // Each flag on its own: a sibling with only CSG's flag stamps only that one.
        CompoundTag onlyCsg = new CompoundTag();
        onlyCsg.m_128379_(CSG, true);
        if (!toStamp(new CompoundTag(), () -> List.of(onlyCsg)).equals(List.of(CSG))) {
            bad.add("starter kit slots: each flag is stamped only when some slot carries it");
        }
        // Flags already live: the siblings are never read.
        CompoundTag both = new CompoundTag();
        both.m_128379_(CSG, true);
        both.m_128379_(CAPSULE, true);
        boolean[] read = {false};
        if (!toStamp(both, () -> {
            read[0] = true;
            return List.of(sibling);
        }).isEmpty() || read[0]) {
            bad.add("starter kit slots: a login that already has both flags leaves them alone and scans nothing");
        }
        return bad;
    }
}
