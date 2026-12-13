package com.dbzlegacy.adaptivedifficulty.progression.shop;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.telemetry.SystemTelemetry;
import com.dbzlegacy.adaptivedifficulty.util.DmzRewards;
import com.dbzlegacy.adaptivedifficulty.util.LmChat;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import com.dragonminez.common.stats.StatsData;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * Port of {@code Prestige NPC.js} purchase logic as {@code /lm prestige} chat GUI.
 * <p>
 * The requirement ({@link #requiredLevel(ServerPlayer)}) follows held prestige (4.7.15): 50k at 0
 * held, +15k per held, 150k from 7 held ({@code LmOverhaulCapMath.prestigeRequirement}). The level
 * cap stays flat 150k (dmzrevamp 2.2.4). The most you can hold is 20 ({@link #maxHeld()}).
 *
 * <p><b>Lifetime completed</b> never drops when held prestige is turned in.
 */
public final class PrestigeSystem {
    private static final long CONFIRM_MS = 10_000L;
    /** Live Prestige NPC.js — held tokens live on CNPC faction 4. */
    private static final int FACTION_HELD_ID = 4;

    static final String KEY_TOTAL = "prestige_total_completed";
    /**
     * When set, {@link #getCompleted} returns stored {@link #KEY_TOTAL} only — staff
     * {@code /lm admin prestige completed set 0} is not bumped by DMZ skill or shop inference.
     */
    static final String KEY_TOTAL_STAFF_OVERRIDE = "prestige_total_staff_override";
    static final String KEY_HELD = "lm_prestige_held";
    static final String KEY_CONFIRM_UNTIL = "lm_prestige_confirm_until";

    private static final Map<UUID, Long> CONFIRM_UNTIL = new ConcurrentHashMap<>();
    /**
     * 4.8.15 (fix 10): one-shot confirm tokens for the menu's Confirm button, per character. The confirm page issues one
     * ({@link #armGuiConfirm}); {@link #confirmFromGui} consumes it before anything else, so a repeated or stale click
     * never runs a second prestige.
     */
    private static final Map<UUID, GuiToken> GUI_TOKENS = new ConcurrentHashMap<>();
    /** How long a confirm page's token stays valid. */
    private static final long GUI_TOKEN_MS = 5 * 60_000L;
    /** 4.8.15: characters whose prestige is running right now (no second one can start inside it). */
    private static final java.util.Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    /** 4.8.15: test rig only (no command or menu calls it): the next stat reset fails as if DMZ threw. */
    private static final java.util.concurrent.atomic.AtomicBoolean TEST_FAIL_NEXT_RESET =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.security.SecureRandom TOKEN_RANDOM = new java.security.SecureRandom();

    private record GuiToken(String value, long until) {}

    private PrestigeSystem() {}

    public static void open(ServerPlayer player) {
        if (!DifficultyConfig.get().enablePrestigeSystem || player == null) {
            return;
        }
        showStatus(player);
    }

    public static String confirmOrPrompt(ServerPlayer player) {
        if (!DifficultyConfig.get().enablePrestigeSystem || player == null) {
            return "§cPrestige system is disabled.";
        }
        StatsData data = DmzProgression.stats(player);
        if (data == null) {
            return reply(player, "§cCould not read your Dragon Mine Z stats.");
        }
        int level;
        try {
            level = Math.max(0, data.getLevel());
        } catch (Throwable t) {
            return reply(player, "§cCould not determine your Dragon Mine Z level.");
        }

        int completed = getCompleted(player);
        int held = getHeld(player);
        int required = requiredLevel(player);
        int next = completed + 1;

        if (held >= maxHeld()) {
            return replyCap(player, held);
        }
        if (!meetsRequirement(level, required)) {
            return replyRequirement(player, completed, next, required, level);
        }

        long now = System.currentTimeMillis();
        Long until = CONFIRM_UNTIL.get(PrestigeCharacter.id(player));
        CompoundTag tag = PrestigeCharacter.root(player);
        if (until == null && PersistentDataAccess.isWritable(tag) && tag.m_128441_(KEY_CONFIRM_UNTIL)) {
            until = tag.m_128454_(KEY_CONFIRM_UNTIL);
        }

        if (until != null && until > now) {
            return purchase(player, data, completed, required, level);
        }

        long confirmUntil = now + CONFIRM_MS;
        CONFIRM_UNTIL.put(PrestigeCharacter.id(player), confirmUntil);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128356_(KEY_CONFIRM_UNTIL, confirmUntil);
        }
        return replyConfirm(player, completed, next, required, level, held);
    }

    /**
     * Ultra GUI confirm subpage - run the prestige purchase when eligible.
     * Skips the chat double-click prompt (confirmation already happened in the GUI).
     */
    public static String confirmFromGui(ServerPlayer player, String token) {
        if (!DifficultyConfig.get().enablePrestigeSystem || player == null) {
            return "§cPrestige system is disabled.";
        }
        // 4.8.15 (fix 10): the confirm page's one-shot token is used up first, whatever happens next.
        if (!consumeGuiToken(player, token)) {
            return UltraStyle.DANGER + "That confirm page has expired.\n"
                    + UltraStyle.LABEL + "Nothing was changed. Open Prestige again and confirm from there.";
        }
        StatsData data = DmzProgression.stats(player);
        if (data == null) {
            return "§cCould not read your Dragon Mine Z stats.";
        }
        int level;
        try {
            level = Math.max(0, data.getLevel());
        } catch (Throwable t) {
            return "§cCould not determine your Dragon Mine Z level.";
        }
        int completed = getCompleted(player);
        int held = getHeld(player);
        int required = requiredLevel(player);
        if (held >= maxHeld()) {
            return replyCap(player, held);
        }
        if (!meetsRequirement(level, required)) {
            return replyRequirement(player, completed, completed + 1, required, level);
        }
        return purchase(player, data, completed, required, level);
    }

    private static String purchase(
            ServerPlayer player, StatsData data, int completed, int required, int level
    ) {
        CONFIRM_UNTIL.remove(PrestigeCharacter.id(player));
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128473_(KEY_CONFIRM_UNTIL);
        }

        int held = getHeld(player);
        if (held >= maxHeld()) {
            return replyCap(player, held);
        }
        if (!meetsRequirement(level, required)) {
            return replyRequirement(player, completed, completed + 1, required, level);
        }

        UUID id = PrestigeCharacter.id(player);
        if (!IN_FLIGHT.add(id)) {
            return reply(player, UltraStyle.LABEL + "Your prestige is already going through. Wait a moment.");
        }
        int newHeld = held + 1;
        int newCompleted = completed + 1;
        try {
            // 4.8.15 (fix 10): reset first, grant after. The stat reset runs and is checked before any prestige is
            // added; if it fails, the stats go back to the snapshot and nothing is granted, so the player is exactly
            // where they were and the next confirm is a fresh attempt.
            if (!resetStatsOrRollBack(player, data, required)) {
                return replyResetFailed(player);
            }
            setHeld(player, newHeld);
            setCompleted(player, newCompleted);
            resetPrestigeProgress(player);
        } finally {
            IN_FLIGHT.remove(id);
        }
        // Prestige-point skill floors + Permanent Majin/Mutant must survive dmzstats reset.
        PrestigePointsSystem.scheduleReapplyAfterPrestige(player);
        try {
            com.dbzlegacy.adaptivedifficulty.progression.PrestigeResourceRecovery.afterDmzStatsReset(player);
        } catch (Throwable ignored) {
        }
        try {
            com.dbzlegacy.adaptivedifficulty.progression.bridge.DmzRevampPrestigeBridge
                    .scheduleSyncAfterStatsReset(player);
        } catch (Throwable ignored) {
        }

        int nextRequired = requiredLevel(player);
        String summary = "§aLifetime prestiges §f" + newCompleted + "§a.\n"
                + "§7Current prestige amount §6" + newHeld + "§7/§f" + maxHeld() + ".\n"
                + UltraStyle.LABEL + "Your next prestige needs level " + UltraStyle.YELLOW
                + DmzRewards.formatWhole(nextRequired) + UltraStyle.LABEL + ".";
        if (!preferGuiFeedback()) {
            send(player, "");
            send(player, LmChat.DIVIDER);
            send(player, "§aLifetime prestiges §f" + newCompleted + "§a.");
            send(player, "§7Current prestige amount §6" + newHeld + "§7/§f" + maxHeld() + ".");
            send(player, UltraStyle.LABEL + "Your next prestige needs level " + UltraStyle.YELLOW
                    + DmzRewards.formatWhole(nextRequired) + UltraStyle.LABEL + ".");
            send(player, LmChat.DIVIDER);
        }
        SystemTelemetry.log("prestige", "purchase", player, null, Map.of(
                "completed", newCompleted,
                "held", newHeld,
                "required", required
        ));
        return summary;
    }

    /**
     * 4.8.15 (fix 10): the same wipe {@code /dmzstats reset} does (players cannot run it), done as a transaction. The
     * stats are copied first; the reset must finish without an error and leave the level under the prestige
     * requirement. Otherwise the copy is put back and synced, and false is returned.
     */
    private static boolean resetStatsOrRollBack(ServerPlayer player, StatsData data, int required) {
        // A copy, not saved NBT: DMZ's NBT load and StatsData.copyFrom both rebuild the form-skill entries for the race
        // (rig 4.8.15), so neither alone is an exact restore. Skills.copyFrom copies every skill as it is, so the
        // skills are copied apart and put back last.
        StatsData before;
        com.dragonminez.common.stats.skills.Skills skillsBefore;
        try {
            before = new StatsData((net.minecraft.world.entity.player.Player) player);
            before.copyFrom(data);
            skillsBefore = new com.dragonminez.common.stats.skills.Skills();
            skillsBefore.copyFrom(data.getSkills());
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] prestige for {} stopped: could not save the stats first: {}",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), t.toString());
            return false;
        }
        try {
            if (TEST_FAIL_NEXT_RESET.getAndSet(false)) {
                throw new IllegalStateException("test rig: forced prestige reset failure");
            }
            data.resetPlayerProgress(player, 0, false, false);
            int after = Math.max(0, data.getLevel());
            if (meetsRequirement(after, required)) {
                throw new IllegalStateException("level still " + after + " after the reset");
            }
            return true;
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] prestige stat reset failed for {}, stats put back, no prestige granted: {}",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), t.toString());
            try {
                data.copyFrom(before);
                data.getSkills().copyFrom(skillsBefore);
                com.dragonminez.common.network.NetworkHandler.sendToTrackingEntityAndSelf(
                        new com.dragonminez.common.network.S2C.StatsSyncS2C(player), player);
            } catch (Throwable restore) {
                AdaptiveDifficultyMod.LOGGER.error("[{}] prestige rollback for {} failed: {}",
                        AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), restore.toString());
            }
            return false;
        }
    }

    private static String replyResetFailed(ServerPlayer player) {
        String summary = UltraStyle.DANGER + "Prestige didn't go through.\n"
                + UltraStyle.LABEL + "Your stats couldn't be reset, so nothing was taken or changed: same level,"
                + " same prestiges. Try again in a moment.";
        if (!preferGuiFeedback()) {
            send(player, "");
            send(player, LmChat.DIVIDER);
            send(player, UltraStyle.DANGER + "Prestige didn't go through.");
            send(player, UltraStyle.LABEL + "Your stats couldn't be reset, so nothing was taken or changed: same"
                    + " level, same prestiges. Try again in a moment.");
            send(player, LmChat.DIVIDER);
        }
        SystemTelemetry.log("prestige", "purchase_failed", player, null, Map.of("reason", "reset"));
        return summary;
    }

    /**
     * 4.8.15 (fix 10): a fresh one-shot token for the menu's Confirm button (the confirm page puts it in the button's
     * action). A new page replaces any older token.
     */
    public static String armGuiConfirm(ServerPlayer player) {
        if (player == null) {
            return "";
        }
        String value = Long.toHexString(TOKEN_RANDOM.nextLong() & Long.MAX_VALUE);
        GUI_TOKENS.put(PrestigeCharacter.id(player), new GuiToken(value, System.currentTimeMillis() + GUI_TOKEN_MS));
        return value;
    }

    /** Use up the token: true only for the current, unexpired token of this character. Always removes it. */
    private static boolean consumeGuiToken(ServerPlayer player, String token) {
        GuiToken held = GUI_TOKENS.remove(PrestigeCharacter.id(player));
        return held != null && token != null && held.value().equals(token.trim())
                && held.until() > System.currentTimeMillis();
    }

    /** 4.8.15: test rig only (no command or menu reaches it): make the next prestige's stat reset fail. */
    public static void testFailNextReset(boolean fail) {
        TEST_FAIL_NEXT_RESET.set(fail);
    }

    private static void showStatus(ServerPlayer player) {
        StatsData data = DmzProgression.stats(player);
        int level = 0;
        if (data != null) {
            try {
                level = data.getLevel();
            } catch (Throwable ignored) {
            }
        }
        int completed = getCompleted(player);
        int held = getHeld(player);
        int required = requiredLevel(player);
        send(player, "");
        send(player, "§8── §6Prestige §8──");
        send(player, "§7Lifetime prestiges: §f" + completed);
        send(player, "§7Current prestige amount §6" + held + "§7/§f" + maxHeld()
                + " §7· level §f" + DmzRewards.formatWhole(level));
        send(player, UltraStyle.LABEL + "Reach level " + UltraStyle.YELLOW + DmzRewards.formatWhole(required)
                + UltraStyle.LABEL + " to earn your next prestige. Each prestige you hold raises it.");
        MutableComponent row = Component.m_237113_("§7")
                .m_7220_(btn("§a[Prestige]", "/lm admin prestige do confirm", "Confirm prestige purchase"))
                .m_7220_(Component.m_237113_("  "))
                .m_7220_(btn("§7[Refresh]", "/lm prestige", "Refresh status"));
        send(player, row);
    }

    private static String replyConfirm(
            ServerPlayer player, int completed, int next, int required, int level, int held
    ) {
        boolean goD = PrestigeUniverseRoleWarn.isGodOfDestruction(player);
        boolean kai = PrestigeUniverseRoleWarn.isSupremeKai(player);
        StringBuilder summary = new StringBuilder();
        summary.append("§ePrestige now?\n")
                .append("§7This resets your stats. Click again within 10 seconds.\n")
                .append("§7Current prestige amount will be §6")
                .append(held + 1)
                .append("§7/§f")
                .append(maxHeld())
                .append(".");
        if (goD) {
            summary.append('\n').append(UltraStyle.DANGER).append(PrestigeUniverseRoleWarn.GOD_OF_DESTRUCTION);
        }
        if (kai) {
            summary.append('\n').append(UltraStyle.DANGER).append(PrestigeUniverseRoleWarn.SUPREME_KAI);
        }
        if (!preferGuiFeedback()) {
            send(player, "");
            send(player, LmChat.DIVIDER);
            send(player, "§ePrestige now?");
            send(player, UltraStyle.LABEL + "This resets your stats, skills, techniques and quest progress, and adds one to your current prestige amount. Kept skill levels and permanent shop purchases survive.");
            send(player, "§7Your level §f" + DmzRewards.formatWhole(level)
                    + " §7is enough (needs §e" + DmzRewards.formatWhole(required) + "§7).");
            send(player, "§7Current prestige amount will be §6" + (held + 1) + "§7/§f" + maxHeld() + ".");
            if (goD) {
                send(player, UltraStyle.DANGER + PrestigeUniverseRoleWarn.GOD_OF_DESTRUCTION);
            }
            if (kai) {
                send(player, UltraStyle.DANGER + PrestigeUniverseRoleWarn.SUPREME_KAI);
            }
            send(player, "§7Click again within 10 seconds.");
            MutableComponent row = Component.m_237113_(UltraStyle.LABEL)
                    .m_7220_(btn(UltraStyle.CONFIRM + "[Confirm Prestige]", "/lm admin prestige do confirm", "Complete prestige"))
                    .m_7220_(Component.m_237113_("  "))
                    .m_7220_(btn(UltraStyle.DANGER + "[Cancel]", "/lm prestige", "Cancel"));
            send(player, row);
            send(player, LmChat.DIVIDER);
        }
        return summary.toString();
    }

    private static String replyCap(ServerPlayer player, int held) {
        String summary = UltraStyle.DANGER + "You're holding as many as you can.\n"
                + UltraStyle.LABEL + "That's " + UltraStyle.GOLD + held + UltraStyle.LABEL + "/"
                + UltraStyle.VALUE + maxHeld() + ".\n"
                + UltraStyle.LABEL + "Spend one, then you can prestige again.";
        if (!preferGuiFeedback()) {
            send(player, "");
            send(player, LmChat.DIVIDER);
            send(player, UltraStyle.DANGER + "You're holding as many as you can.");
            send(player, UltraStyle.LABEL + "That's " + UltraStyle.GOLD + held + UltraStyle.LABEL + "/"
                    + UltraStyle.VALUE + maxHeld() + ".");
            send(player, UltraStyle.LABEL + "Spend one, then you can prestige again.");
            send(player, LmChat.DIVIDER);
        }
        return summary;
    }

    private static String replyRequirement(
            ServerPlayer player, int completed, int next, int required, int level
    ) {
        String summary = UltraStyle.DANGER + "Not high enough yet.\n"
                + UltraStyle.LABEL + "Reach level " + UltraStyle.YELLOW
                + DmzRewards.formatWhole(required) + UltraStyle.LABEL + " to earn your next prestige.\n"
                + UltraStyle.LABEL + "You're at " + UltraStyle.VALUE + DmzRewards.formatWhole(level)
                + UltraStyle.LABEL + ".";
        if (!preferGuiFeedback()) {
            send(player, "");
            send(player, LmChat.DIVIDER);
            send(player, UltraStyle.DANGER + "Not high enough yet.");
            send(player, UltraStyle.LABEL + "Reach level " + UltraStyle.YELLOW
                    + DmzRewards.formatWhole(required) + UltraStyle.LABEL + " to earn your next prestige.");
            send(player, UltraStyle.LABEL + "You're at " + UltraStyle.VALUE
                    + DmzRewards.formatWhole(level) + UltraStyle.LABEL + ".");
            send(player, UltraStyle.LABEL + "Prestige: " + UltraStyle.VALUE + completed);
            send(player, LmChat.DIVIDER);
        }
        return summary;
    }

    private static String reply(ServerPlayer player, String summary) {
        if (!preferGuiFeedback()) {
            DmzRewards.msg(player, summary);
        }
        return summary;
    }

    /** Inventory/CMI backends show results in the GUI header; chat backend keeps chat. */
    private static boolean preferGuiFeedback() {
        try {
            String backend = DifficultyConfig.get().guiBackend;
            if (backend == null || backend.isBlank()) {
                return true;
            }
            return !"chat".equalsIgnoreCase(backend.trim());
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * The next prestige's DMZ level gate for the player's held count
     * ({@code LmOverhaulCapMath.prestigeRequirement}, 4.7.15): 50k at 0 held up to 150k from 7 held,
     * never above the level cap. Overhaul's own prestige button uses the same value. No stored need
     * floor is read.
     */
    public static int requiredLevel(ServerPlayer player) {
        return com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.prestigeRequirement(
                player == null ? 0 : getHeldWallet(player));
    }

    /** The gate: DMZ level at or above the cap. */
    public static boolean meetsRequirement(int level, int cap) {
        return level >= cap;
    }

    /** Most prestiges a player can hold: 20, LM's own limit (dmzrevamp 2.2.4 has none). */
    public static int maxHeld() {
        return com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.configuredMaxPrestigeCount();
    }

    /** Held count clamped to 0..max. */
    public static int clampHeld(int held, int max) {
        return Math.max(0, Math.min(Math.max(0, max), held));
    }

    /** NBT held wallet only (not CNPC faction inflate). */
    public static int getHeldWallet(ServerPlayer player) {
        return heldCountForNeed(player);
    }

    /** Wallet NBT for Need — never CNPC faction (avoids 150k held≥3 gates). */
    public static int heldCountForNeed(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag) && tag.m_128441_(KEY_HELD)) {
            return clampHeld(readStoredInt(tag, KEY_HELD), maxHeld());
        }
        return 0;
    }

    /**
     * First sync after Fabled: if the wallet was never written, keep the held number
     * that already lives on faction 4, the DMZ prestige skill, or the Overhaul count.
     */
    public static void ensureHeldRecorded(ServerPlayer player, int overhaulCount) {
        if (player == null) {
            return;
        }
        CompoundTag tag = PrestigeCharacter.root(player);
        if (!PersistentDataAccess.isWritable(tag) || tag.m_128441_(KEY_HELD)) {
            return;
        }
        int faction = 0;
        // Faction 4 is per account: it only seeds the account's own record.
        Integer factionPoints = PrestigeCharacter.isAccount(player) ? readFactionPoints(player, FACTION_HELD_ID) : null;
        if (factionPoints != null) {
            faction = Math.max(0, factionPoints);
        }
        int skill = Math.max(0, DmzProgression.prestige(player));
        int seed = Math.max(0, Math.max(overhaulCount, Math.max(faction, skill)));
        seed = clampHeld(seed, maxHeld());
        tag.m_128405_(KEY_HELD, seed);
        // Faction 4 is per account: only the account character mirrors its held count there.
        if (PrestigeCharacter.isAccount(player)) {
            mirrorFactionHeld(player, seed);
        }
    }

    /**
     * Lifetime prestiges completed. Never decreases when held prestige is
     * spent on turn-in (DMZ {@code prestige} skill tracks the held wallet, not lifetime).
     */
    public static int getCompleted(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        CompoundTag tag = PrestigeCharacter.root(player);
        if (staffOverrideActive(tag)) {
            return Math.max(0, readStoredInt(tag, KEY_TOTAL));
        }
        boolean hasKey = PersistentDataAccess.isWritable(tag) && tag.m_128441_(KEY_TOTAL);
        int stored = readStoredInt(tag, KEY_TOTAL);

        if (!hasKey) {
            // One-time migrate from the DMZ prestige skill when the wallet total is missing.
            int legacy = Math.max(0, DmzProgression.prestige(player));
            if (legacy > 0) {
                setCompletedPublic(player, legacy);
                return legacy;
            }
            // Shop evidence of a past prestige when total was zeroed by turn-in.
            if (inferCompletedFromShop(player)) {
                setCompletedPublic(player, 1);
                return 1;
            }
            return 0;
        }

        // DMZ prestige skill tracks the held wallet, not lifetime completed — never bump total from it.
        if (stored <= 0 && inferCompletedFromShop(player)) {
            setCompletedPublic(player, 1);
            return 1;
        }
        return Math.max(0, stored);
    }

    /**
     * Points or permanent forms imply at least one completed prestige. Shop purchases are per
     * account, so this only applies to the account's own record, not to another character's.
     */
    private static boolean inferCompletedFromShop(ServerPlayer player) {
        if (!PrestigeCharacter.isAccount(player)) {
            return false;
        }
        try {
            if (PrestigePointsSystem.getPoints(player) > 0) {
                return true;
            }
            if (PrestigePointsSystem.hasMajin(player)
                    || PrestigePointsSystem.hasMutant(player)
                    || PrestigePointsSystem.hasUltimate(player)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
    private static int readStoredInt(CompoundTag tag, String key) {
        if (!PersistentDataAccess.isWritable(tag) || !tag.m_128441_(key)) {
            return 0;
        }
        try {
            return Integer.parseInt(tag.m_128461_(key));
        } catch (Exception e) {
            return (int) tag.m_128451_(key);
        }
    }

    private static boolean staffOverrideActive(CompoundTag tag) {
        return PersistentDataAccess.isWritable(tag) && tag.m_128441_(KEY_TOTAL_STAFF_OVERRIDE)
                && tag.m_128471_(KEY_TOTAL_STAFF_OVERRIDE);
    }

    private static void clearStaffOverride(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128473_(KEY_TOTAL_STAFF_OVERRIDE);
        }
    }
    public static int getHeld(ServerPlayer player) {
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag) && tag.m_128441_(KEY_HELD)) {
            return heldCountForNeed(player);
        }
        // Wallet not written yet — old Prestige NPC stored held on CNPC faction 4 (per account).
        Integer faction = PrestigeCharacter.isAccount(player) ? readFactionPoints(player, FACTION_HELD_ID) : null;
        if (faction != null) {
            return clampHeld(faction, maxHeld());
        }
        return 0;
    }

    private static void setCompleted(ServerPlayer player, int value) {
        clearStaffOverride(player);
        setCompletedPublic(player, value);
    }

    /** Staff {@code /lm admin prestige completed …} — value sticks even when DMZ skill / shop would infer higher. */
    public static void setCompletedStaff(ServerPlayer player, int value) {
        if (player == null) {
            return;
        }
        int clamped = Math.max(0, value);
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128359_(KEY_TOTAL, Integer.toString(clamped));
            tag.m_128379_(KEY_TOTAL_STAFF_OVERRIDE, true);
        }
        try {
            com.dbzlegacy.adaptivedifficulty.progression.bridge.DmzRevampPrestigeBridge
                    .syncFromLegacy(player);
        } catch (Throwable ignored) {
        }
    }

    /** Public for staff admin tools. */
    public static void setCompletedPublic(ServerPlayer player, int value) {
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128359_(KEY_TOTAL, Integer.toString(Math.max(0, value)));
        }
        try {
            com.dbzlegacy.adaptivedifficulty.progression.bridge.DmzRevampPrestigeBridge
                    .syncFromLegacy(player);
        } catch (Throwable ignored) {
        }
    }

    private static void setHeld(ServerPlayer player, int value) {
        setHeldPublic(player, value);
    }

    /** Public for prestige-points turn-in and padmin. Wallet NBT is source of truth. */
    public static void setHeldPublic(ServerPlayer player, int value) {
        int clamped = clampHeld(value, maxHeld());
        CompoundTag tag = PrestigeCharacter.root(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128405_(KEY_HELD, clamped);
        }
        // Faction 4 is per account: only the account character mirrors its held count there.
        if (PrestigeCharacter.isAccount(player)) {
            mirrorFactionHeld(player, clamped);
        }
        try {
            com.dbzlegacy.adaptivedifficulty.progression.bridge.DmzRevampPrestigeBridge
                    .scheduleSyncAfterStatsReset(player);
        } catch (Throwable ignored) {
        }
        // 4.7.18: the level cap follows held, so push Overhaul's count and the new cap now.
        pushHeldToCap(player);
    }

    /** Overhaul's count from the held wallet, then the level cap that follows it (4.7.18). */
    public static void pushHeldToCap(ServerPlayer player) {
        try {
            com.dbzlegacy.adaptivedifficulty.progression.bridge.DmzRevampPrestigeBridge.syncFromLegacy(player);
        } catch (Throwable t) {
            com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] prestige count sync failed: {}", com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.MOD_ID,
                    t.toString());
        }
        try {
            com.dbzlegacy.adaptivedifficulty.progression.PersonalLevelCapMirror.publish(player);
        } catch (Throwable ignored) {
        }
    }

    /** Live Prestige NPC.js — clear saga quests/dialogs after purchase. */
    private static void resetPrestigeProgress(ServerPlayer player) {
        if (player == null) {
            return;
        }
        int[] quests = {26, 2, 27};
        int[] dialogs = {21, 20, 18, 19};
        try {
            Class<?> npcApi = Class.forName("noppes.npcs.api.NpcAPI");
            Object available = npcApi.getMethod("IsAvailable").invoke(null);
            if (!(available instanceof Boolean ok) || !ok) {
                return;
            }
            Object api = npcApi.getMethod("Instance").invoke(null);
            Object entity = api.getClass()
                    .getMethod("getIEntity", net.minecraft.world.entity.Entity.class)
                    .invoke(api, player);
            if (entity == null) {
                return;
            }
            for (int q : quests) {
                try {
                    entity.getClass().getMethod("removeQuest", int.class).invoke(entity, q);
                } catch (Throwable ignored) {
                }
            }
            for (int d : dialogs) {
                try {
                    entity.getClass().getMethod("removeDialog", int.class).invoke(entity, d);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Integer readFactionPoints(ServerPlayer player, int factionId) {
        try {
            Class<?> npcApi = Class.forName("noppes.npcs.api.NpcAPI");
            Object available = npcApi.getMethod("IsAvailable").invoke(null);
            if (available instanceof Boolean ok && ok) {
                Object api = npcApi.getMethod("Instance").invoke(null);
                Object entity = api.getClass()
                        .getMethod("getIEntity", net.minecraft.world.entity.Entity.class)
                        .invoke(api, player);
                if (entity != null) {
                    Object pts = entity.getClass()
                            .getMethod("getFactionPoints", int.class)
                            .invoke(entity, factionId);
                    if (pts instanceof Number n) {
                        return n.intValue();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Keep CNPC faction 4 equal to the wallet so a stale faction cannot disagree with Overhaul. */
    private static void mirrorFactionHeld(ServerPlayer player, int held) {
        int target = clampHeld(held, maxHeld());
        Integer current = readFactionPoints(player, FACTION_HELD_ID);
        if (current == null || current == target) {
            return;
        }
        addFactionPoints(player, FACTION_HELD_ID, target - current);
    }

    private static boolean addFactionPoints(ServerPlayer player, int factionId, int delta) {
        try {
            Class<?> npcApi = Class.forName("noppes.npcs.api.NpcAPI");
            Object available = npcApi.getMethod("IsAvailable").invoke(null);
            if (available instanceof Boolean ok && ok) {
                Object api = npcApi.getMethod("Instance").invoke(null);
                Object entity = api.getClass()
                        .getMethod("getIEntity", net.minecraft.world.entity.Entity.class)
                        .invoke(api, player);
                if (entity != null) {
                    entity.getClass()
                            .getMethod("addFactionPoints", int.class, int.class)
                            .invoke(entity, factionId, delta);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static MutableComponent btn(String label, String command, String hover) {
        return Component.m_237113_(label).m_6270_(Style.f_131099_
                .m_131142_(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .m_131144_(new HoverEvent(HoverEvent.Action.f_130831_, Component.m_237113_(hover))));
    }

    private static void send(ServerPlayer player, String text) {
        if (text == null || text.isEmpty()) {
            player.m_213846_(Component.m_237113_(""));
            return;
        }
        LmChat.send(player, text);
    }

    private static void send(ServerPlayer player, Component text) {
        player.m_213846_(text);
    }

    public static void clearPlayer(UUID uuid) {
        if (uuid != null) {
            CONFIRM_UNTIL.remove(uuid);
            GUI_TOKENS.remove(uuid);
        }
    }
}
