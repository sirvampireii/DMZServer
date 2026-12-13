package com.dbzlegacy.adaptivedifficulty.sparring;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.calc.LmOverhaulScaledCombat;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.rival.RivalChallengeManager;
import com.dbzlegacy.adaptivedifficulty.telemetry.SystemTelemetry;
import com.dbzlegacy.adaptivedifficulty.util.DmzRewards;
import com.dbzlegacy.adaptivedifficulty.util.LmChat;
import com.dbzlegacy.adaptivedifficulty.util.LmLog;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import com.dragonminez.common.combat.logic.weapon.WeaponRegistry;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.character.Status;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;

/** Sparring Tp System 3.2.11 facade. */
public final class SparringSystem {
    private static final Map<UUID, SparPlayerRuntime> RUNTIME = new ConcurrentHashMap<>();

    public static final double MAX_SPAR_DISTANCE = 30.0;
    // Timer defaults; live values are DifficultyConfig spar*Ms (4.7.17), read through the accessors below.
    public static final long MELEE_HIT_ACTIVITY_WINDOW_MS = 8000L;
    public static final long KI_HIT_ACTIVITY_WINDOW_MS = 10_000L;
    public static final long SESSION_START_WINDOW_MS = 15_000L;
    public static final long PAIR_RESTART_COOLDOWN_MS = 3000L;
    public static final long SESSION_GRACE_PERIOD_MS = 6000L;
    public static final long DISTANCE_GRACE_PERIOD_MS = 4000L;
    /**
     * 4.8.7: ms a new session gives the pair to land the first hit. Used only for the damage-exchange failure before
     * either fighter has landed a hit since the session started; after that the 6 s session grace applies.
     */
    public static final long FIRST_HIT_GRACE_PERIOD_MS = 15_000L;
    public static final long MOVEMENT_ACTIVITY_WINDOW_MS = 10_000L;
    public static final double MIN_MOVEMENT_DISTANCE = 0.35;
    public static final double MIN_MOTION_SPEED = 0.08;
    public static final double HEAVY_MOTION_SPEED = 0.55;
    public static final long COMBO_TIMEOUT_MS = 2500L;
    public static final long PENDING_HP_RESOLVE_MS = 75L;
    public static final long MENTOR_CHANGE_COOLDOWN_MS = 12L * 60L * 60L * 1000L;
    /** Mentor invite TTL — 1 hour so Pending Accept/Decline isn't rushed. */
    public static final long MENTOR_INVITE_MS = 60L * 60L * 1000L;
    /**
     * The pre-4.7.68 fixed apprentice cap. Not the cap any more: {@link #apprenticeCap} (the dojo's disciple capacity,
     * 5 to 29) is, and since 4.7.84 every menu line shows that instead of this.
     */
    public static final int MAX_APPRENTICES = 8;

    /**
     * 4.7.68: how many disciples a master's dojo takes now: 5 to start, up to 29 (30 members) with the capacity
     * upgrade. A roster above the cap from before 4.7.68 keeps everyone; it just takes no new disciples.
     */
    public static int apprenticeCap(String masterUuid) {
        return com.dbzlegacy.adaptivedifficulty.dojo.DojoService.disciplesAllowed(masterUuid);
    }
    public static final long TICK_MS = 250L;
    public static final long MIN_COUNTED_SESSION_MS = 30_000L;
    public static final long STREAK_MIN_SESSION_MS = 300_000L;
    /** Keep match alive while charging / briefly after charge so the ki shot can land. */
    public static final long KI_CHARGE_HOLD_MS = 2800L;
    /** Soft activity hold while clash is reported (does not count as combat for drip TP). */
    public static final long CLASH_HOLD_MS = 2500L;
    /** Hold after a clash ends: the strike-clash loser's 3.5s stun plus time to re-engage (4.7.17). */
    public static final long POST_CLASH_HOLD_MS = 6000L;
    /** After a strike clash ends, how long to wait for the loser's stun (DMZ applies it ~8 ticks later). */
    public static final long STRIKE_CLASH_RESULT_WINDOW_MS = 2000L;
    /** Real combat window for release-control drip (tighter than AFK hit windows). */
    public static final long RELEASE_COMBAT_WINDOW_MS = 3500L;

    private static long lastPulseAt;

    private static long cfgMs(long value, long fallback) {
        return value > 0L ? value : fallback;
    }

    public static long meleeHitWindowMs() {
        return cfgMs(DifficultyConfig.get().sparMeleeHitWindowMs, MELEE_HIT_ACTIVITY_WINDOW_MS);
    }

    public static long kiHitWindowMs() {
        return cfgMs(DifficultyConfig.get().sparKiHitWindowMs, KI_HIT_ACTIVITY_WINDOW_MS);
    }

    public static long movementWindowMs() {
        return cfgMs(DifficultyConfig.get().sparMovementWindowMs, MOVEMENT_ACTIVITY_WINDOW_MS);
    }

    public static long sessionGraceMs() {
        return cfgMs(DifficultyConfig.get().sparSessionGraceMs, SESSION_GRACE_PERIOD_MS);
    }

    public static long firstHitGraceMs() {
        return cfgMs(DifficultyConfig.get().sparFirstHitGraceMs, FIRST_HIT_GRACE_PERIOD_MS);
    }

    static long clashHoldMs() {
        return cfgMs(DifficultyConfig.get().sparClashHoldMs, CLASH_HOLD_MS);
    }

    static long postClashHoldMs() {
        return cfgMs(DifficultyConfig.get().sparPostClashHoldMs, POST_CLASH_HOLD_MS);
    }

    static long comboTimeoutMs() {
        return cfgMs(DifficultyConfig.get().sparComboTimeoutMs, COMBO_TIMEOUT_MS);
    }

    private SparringSystem() {}

    public static SparPlayerRuntime runtime(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        return RUNTIME.computeIfAbsent(uuid, u -> new SparPlayerRuntime());
    }

    public static boolean isSparring(UUID uuid) {
        SparPlayerRuntime rt = uuid == null ? null : RUNTIME.get(uuid);
        return rt != null && rt.active;
    }

    public static void onLogin(ServerPlayer player) {
        if (player != null) {
            runtime(player.m_20148_());
        }
    }

    public static void onLogout(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SparPlayerRuntime rt = RUNTIME.get(player.m_20148_());
        if (rt != null && rt.active && rt.partner != null) {
            ServerPlayer partner = player.m_20194_() == null
                    ? null
                    : player.m_20194_().m_6846_().m_11259_(rt.partner);
            endSession(player, partner, "logout");
        }
        RUNTIME.remove(player.m_20148_());
    }

    public static void pulse(MinecraftServer server, int tick) {
        if (!DifficultyConfig.get().enableSparringSystem || server == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastPulseAt < TICK_MS) {
            return;
        }
        lastPulseAt = now;
        expireInvites(now);
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            if (player == null) {
                continue;
            }
            SparPlayerRuntime rt = runtime(player.m_20148_());
            resolvePending(player, rt, now);
            if (!rt.active || rt.partner == null) {
                continue;
            }
            if (RivalChallengeManager.get().isInChallenge(player.m_20148_())) {
                ServerPlayer partner = server.m_6846_().m_11259_(rt.partner);
                endSession(player, partner, "rival-challenge");
                continue;
            }
            ServerPlayer partner = server.m_6846_().m_11259_(rt.partner);
            if (partner == null) {
                endSession(player, null, "partner-offline");
                continue;
            }
            updateFreezes(player, partner, rt, now);
            tickMovement(player, rt, now);
            tickClash(player, partner, rt, now);
            tickReleaseControl(player, partner, rt, now);
            tickPerfectBanner(player, partner, rt, now);
            tickActivity(player, partner, rt, now);
            sparHud(player, partner, rt, now);
            SparCombat.tickTpMessages(player, rt, now);
        }
        SparStore.get().saveIfNeeded(now);
    }

    public static void onPlayerHurt(ServerPlayer victim, ServerPlayer attacker, DamageSource source) {
        if (!DifficultyConfig.get().enableSparringSystem) {
            return;
        }
        if (victim == null || attacker == null || victim.m_20148_().equals(attacker.m_20148_())) {
            return;
        }
        if (RivalChallengeManager.get().isInChallenge(victim.m_20148_())
                || RivalChallengeManager.get().isInChallenge(attacker.m_20148_())) {
            return;
        }
        boolean ki = DmzRewards.isKiDamage(source);
        // A left-click with a non-DMZ item stays vanilla item damage. CombatEvent
        // does not rewrite it into melee. That hit must not start a spar, keep one
        // alive, or pay TP — only damage the attacker actually deals does.
        if (!ki && isItemPunch(attacker, source)) {
            return;
        }
        // Potions, TNT, thorns, arrows, tridents, fireworks, and other player-attributed
        // junk must not start a spar or pay TP.
        if (isNonCombatDamage(source, attacker)) {
            return;
        }
        String kiKind = ki ? SparCombat.classifyKiType(source) : "";
        recordCombatExchange(attacker, victim, ki, kiKind);
        SparPlayerRuntime vRt = runtime(victim.m_20148_());
        if (vRt.active && vRt.partner != null && vRt.partner.equals(attacker.m_20148_())) {
            vRt.pendingSampleHp = victim.m_21223_() + victim.m_6103_();
            vRt.pendingAttacker = attacker.m_20148_();
            vRt.pendingKi = ki;
            vRt.pendingKiKind = kiKind;
            vRt.pendingUntil = System.currentTimeMillis() + PENDING_HP_RESOLVE_MS;
            maybeFriendlyFist(victim, attacker, vRt);
        }
    }

    public static void onDeath(ServerPlayer victim) {
        if (victim == null) {
            return;
        }
        SparPlayerRuntime rt = RUNTIME.get(victim.m_20148_());
        if (rt != null && rt.active) {
            ServerPlayer partner = victim.m_20194_() == null || rt.partner == null
                    ? null
                    : victim.m_20194_().m_6846_().m_11259_(rt.partner);
            endSession(victim, partner, "death");
        }
    }

    private static void resolvePending(ServerPlayer player, SparPlayerRuntime rt, long now) {
        if (rt.pendingUntil <= 0L || now < rt.pendingUntil || rt.pendingAttacker == null) {
            return;
        }
        // Health + absorption (script getHealthPool).
        float nowPool = player.m_21223_() + player.m_6103_();
        float lost = Math.max(0.0f, rt.pendingSampleHp - nowPool);
        UUID atkId = rt.pendingAttacker;
        boolean ki = rt.pendingKi;
        String kiKind = rt.pendingKiKind;
        rt.pendingUntil = 0L;
        rt.pendingAttacker = null;
        if (!(lost > 0.01f)) {
            // Fully mitigated kiblast still credits a token floor so ki training registers.
            if (ki) {
                lost = SparCombat.KI_FULL_MIT_FLOOR;
            } else {
                return;
            }
        }
        if (!rt.active || rt.partner == null || !rt.partner.equals(atkId)) {
            return;
        }
        MinecraftServer server = player.m_20194_();
        ServerPlayer attacker = server == null ? null : server.m_6846_().m_11259_(atkId);
        if (attacker == null) {
            return;
        }
        SparPlayerRuntime atkRt = runtime(atkId);
        rt.sessionTaken += lost;
        SparCombat.awardDamageTp(attacker, player, atkRt, lost, ki, kiKind);
        if (SparCombat.isBlocking(player)) {
            rt.sessionBlocks++;
            rt.styleBlock += 1.0; // script: +1 per block, not HP lost
            SparCombat.awardCombatTp(player, attacker, rt, SparCombat.BLOCK_TP_BASE, "block");
        }
    }

    /**
     * Vanilla player-attack while the main hand is a non-DMZ item.
     * Empty hand and registered weapons are real melee. Ki is handled earlier.
     */
    private static boolean isItemPunch(ServerPlayer attacker, DamageSource source) {
        if (attacker == null || !isPlayerMeleeSource(source)) {
            return false;
        }
        try {
            ItemStack main = attacker.m_21205_();
            if (main == null || main.m_41619_()) {
                return false;
            }
            return WeaponRegistry.getAttributes(main) == null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * True when a player-attributed damage source is not genuine sparring combat.
     * Sparring TP comes from DMZ ki and true melee (held items already filtered by
     * {@link #isItemPunch}) only - never splash or lingering potions, TNT, thorns,
     * magic, arrows, tridents, or fireworks.
     */
    private static boolean isNonCombatDamage(DamageSource source, ServerPlayer attacker) {
        try {
            if (source == null) {
                return true;
            }
            // DMZ ki is always real combat.
            if (DmzRewards.isKiDamage(source)) {
                return false;
            }
            String type = "";
            try {
                type = String.valueOf(source.m_19385_()).toLowerCase(java.util.Locale.ROOT);
            } catch (Throwable ignored) {
            }
            // Thorns pays the defender for the attacker's own hit - never score it.
            if (type.contains("thorns")) {
                return true;
            }
            // 1.20.1 message id is dragonBreath, not dragon_breath.
            if (type.contains("magic") || type.contains("explosion") || type.contains("potion")
                    || type.contains("dragon_breath") || type.contains("dragonbreath")) {
                return true;
            }
            net.minecraft.world.entity.Entity direct = source.m_7640_();
            // True melee: attacker is the direct entity.
            if (direct == attacker) {
                return false;
            }
            // Strict melee and ki only - arrows, tridents, fireworks, and any other
            // indirect source never start a spar or pay TP.
            return true;
        } catch (Throwable ignored) {
            return false; // fail open - never break combat on an unexpected source
        }
    }

    private static boolean isPlayerMeleeSource(DamageSource source) {
        try {
            return source != null && "player".equals(source.m_19385_());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 4.7.65: Friendly Fist never lets a spar kill. 4.8.5 (C1): nor an informal fight. True when neither fighter is in
     * a rival challenge and either fighter has Friendly Fist on, whether {@code attacker} is the victim's active spar
     * partner or the two are just trading hits with no spar session between them (any dimension). Only damage caused
     * by that other player is guarded; mobs and the world are untouched (the callers only pass a player attacker).
     */
    public static boolean friendlyFistGuards(ServerPlayer victim, ServerPlayer attacker) {
        if (!DifficultyConfig.get().enableSparringSystem || victim == null || attacker == null
                || victim.m_20148_().equals(attacker.m_20148_())) {
            return false;
        }
        boolean rival = RivalChallengeManager.get().isInChallenge(victim.m_20148_())
                || RivalChallengeManager.get().isInChallenge(attacker.m_20148_());
        // Either fighter having Friendly Fist protects the victim.
        return guardRule(rival, isFriendlyFistOn(victim), isFriendlyFistOn(attacker));
    }

    /** 4.8.5 (C1) rule: a rival challenge stays lethal; otherwise either fighter's Friendly Fist guards the pair. */
    public static boolean guardRule(boolean rivalChallenge, boolean victimFf, boolean attackerFf) {
        return !rivalChallenge && (victimFf || attackerFf);
    }

    /** True when {@code attacker} is {@code victim}'s active spar partner (a spar session between the two). */
    public static boolean sparPair(ServerPlayer victim, ServerPlayer attacker) {
        if (victim == null || attacker == null) {
            return false;
        }
        SparPlayerRuntime vRt = RUNTIME.get(victim.m_20148_());
        return vRt != null && vRt.active && attacker.m_20148_().equals(vRt.partner);
    }

    /** 4.8.5 (C2): what both fighters read when Friendly Fist holds a lethal blow in an informal fight. */
    public static final String HELD_TEXT = "Friendly Fist held the blow";
    /** 4.8.5 (C2): the held-blow notice goes to a pair at most once in this long. */
    public static final long HELD_NOTICE_MS = 30_000L;
    /** 4.8.5 (C2): when each pair (the two UUIDs in order) last read the held-blow notice. */
    private static final Map<String, Long> HELD_NOTICE = new ConcurrentHashMap<>();

    /** 4.8.5 (C2): one key per pair, the same whichever of the two hit. */
    public static String pairKey(UUID a, UUID b) {
        String x = String.valueOf(a);
        String y = String.valueOf(b);
        return x.compareTo(y) <= 0 ? x + "|" + y : y + "|" + x;
    }

    /** 4.8.5 (C2) rule: the notice is due when the pair never read it, or read it {@link #HELD_NOTICE_MS} ago or more. */
    public static boolean heldNoticeDue(Long last, long now) {
        return last == null || now - last >= HELD_NOTICE_MS;
    }

    /**
     * 4.8.5 (C1, C2): Friendly Fist held a lethal blow between two players with no spar session between them: the
     * victim stays at 1 HP (the caller cuts the hit). Both are told, at most once per {@link #HELD_NOTICE_MS} per pair.
     * Returns true when the notice went out.
     */
    public static boolean informalHeld(ServerPlayer victim, ServerPlayer attacker) {
        long now = System.currentTimeMillis();
        String key = pairKey(victim.m_20148_(), attacker.m_20148_());
        if (!heldNoticeDue(HELD_NOTICE.get(key), now)) {
            return false;
        }
        HELD_NOTICE.put(key, now);
        HELD_NOTICE.values().removeIf(t -> now - t > 10L * HELD_NOTICE_MS);
        DmzRewards.msg(victim, LmChat.info("Friendly Fist", HELD_TEXT + ": " + attacker.m_7755_().getString()
                + "'s hit left you at 1 HP."));
        DmzRewards.msg(attacker, LmChat.info("Friendly Fist", HELD_TEXT + ": " + victim.m_7755_().getString()
                + " was left at 1 HP."));
        return true;
    }

    /** 4.8.5 (C): test rig and self-test reset of the held-blow throttle for a pair. */
    public static void forgetHeldNotice(UUID a, UUID b) {
        HELD_NOTICE.remove(pairKey(a, b));
    }

    /** 4.8.5 (C1, C2) boot self-test of the informal Friendly Fist guard. Returns problems (empty when fine). */
    public static java.util.List<String> friendlyFistSelfTest() {
        java.util.List<String> bad = new java.util.ArrayList<>();
        if (!guardRule(false, true, false) || !guardRule(false, false, true) || !guardRule(false, true, true)
                || guardRule(false, false, false) || guardRule(true, true, true) || guardRule(true, true, false)) {
            bad.add("Friendly Fist guard: either fighter's switch holds a lethal blow; rival challenges stay lethal");
        }
        UUID a = new UUID(1L, 1L);
        UUID b = new UUID(1L, 2L);
        if (!pairKey(a, b).equals(pairKey(b, a)) || pairKey(a, b).equals(pairKey(a, a))) {
            bad.add("Friendly Fist held-blow notice: one throttle per pair, whoever hits");
        }
        if (!heldNoticeDue(null, 5L) || heldNoticeDue(1_000L, 1_000L + HELD_NOTICE_MS - 1L)
                || !heldNoticeDue(1_000L, 1_000L + HELD_NOTICE_MS) || HELD_NOTICE_MS != 30_000L) {
            bad.add("Friendly Fist held-blow notice: at most once per 30 seconds per pair");
        }
        return bad;
    }

    /**
     * 4.7.65 LivingDamageEvent (final amount, after armor and absorption): partner damage that would take
     * the victim to 0 HP is cut so they keep 1 HP, every time, and the Friendly Fist heal runs right after
     * the hit. 4.7.64 only healed when health before the hit was 1.5 or less, once per session, so a
     * one-shot from higher health killed. Returns the amount to apply.
     */
    public static float capLethalSparDamage(ServerPlayer victim, ServerPlayer attacker, float amount) {
        if (!(amount > 0.0f) || victim == null) {
            return amount;
        }
        float hp = victim.m_21223_();
        // 4.7.68: a board bout is non-lethal for both fighters: a lethal blow is a KO that ends the bout.
        // 4.8.4 (M1): unless it is the fighter's one free Friendly Fist heal this bout.
        if (com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.isBoutPair(victim, attacker)) {
            if (amount < hp) {
                return amount;
            }
            boardKnockdown(victim, attacker, true);
            return Math.max(0.0f, hp - 1.0f);
        }
        if (amount < hp || !friendlyFistGuards(victim, attacker)) {
            return amount;
        }
        if (!sparPair(victim, attacker)) {
            // 4.8.5 (C2): an informal fight: the 1-HP cut only (no heal), and the throttled notice to both.
            informalHeld(victim, attacker);
            return Math.max(0.0f, hp - 1.0f);
        }
        healAfterHit(victim, attacker);
        return Math.max(0.0f, hp - 1.0f);
    }

    /**
     * 4.7.65 backstop at LivingDeathEvent: a partner-caused death in a guarded spar (a path that set health
     * to 0 without our damage cap, e.g. another mod rewriting the amount after it) is cancelled, the victim
     * keeps 1 HP, and the Friendly Fist heal runs after the hit. True means the caller cancels the death, so
     * the spar never records "death" and no death message, drops or penalty follow.
     */
    public static boolean catchLethalSparDeath(ServerPlayer victim, ServerPlayer attacker) {
        if (com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.isBoutPair(victim, attacker)) {
            victim.m_21153_(1.0f);
            boardKnockdown(victim, attacker, true);
            return true;
        }
        if (!friendlyFistGuards(victim, attacker)) {
            return false;
        }
        victim.m_21153_(1.0f);
        if (!sparPair(victim, attacker)) {
            informalHeld(victim, attacker);                // 4.8.5 (C2): an informal fight, held at 1 HP
            return true;
        }
        healAfterHit(victim, attacker);
        return true;
    }

    /**
     * 4.8.4 (M1): a knockdown in a board bout (all three KO call sites). The fighter's first one this bout, while
     * Friendly Fist guards the pair, heals; another lethal hit in that same tick is held at 1 HP; otherwise it is the
     * KO, as before. {@code afterHit} heals once the current hit has applied (the damage and death events).
     */
    private static void boardKnockdown(ServerPlayer victim, ServerPlayer attacker, boolean afterHit) {
        com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.Knockdown k = com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar
                .knockdown(victim, friendlyFistGuards(victim, attacker));
        if (k == com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.Knockdown.KO) {
            com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.queueKnockout(victim, attacker);
        } else if (k == com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.Knockdown.HEAL) {
            if (afterHit) {
                healAfterHit(victim, attacker);
            } else {
                SparPlayerRuntime vRt = RUNTIME.get(victim.m_20148_());
                if (vRt != null) {
                    friendlyFistHeal(victim, attacker, vRt);
                }
            }
        }
    }

    /** Heal once the current hit has finished applying (a queued task, not inside the damage event). */
    private static void healAfterHit(ServerPlayer victim, ServerPlayer attacker) {
        Runnable heal = () -> {
            SparPlayerRuntime vRt = RUNTIME.get(victim.m_20148_());
            if (vRt != null && vRt.active && attacker.m_20148_().equals(vRt.partner) && victim.m_6084_()) {
                friendlyFistHeal(victim, attacker, vRt);
            }
        };
        MinecraftServer server = victim.m_20194_();
        if (server == null) {
            heal.run();
        } else {
            server.m_6937_(new net.minecraft.server.TickTask(server.m_129921_(), heal));
        }
    }

    /** Recovery before a hit lands: a knocked-down or nearly dead victim is healed (every time, no latch). */
    private static void maybeFriendlyFist(ServerPlayer victim, ServerPlayer attacker, SparPlayerRuntime vRt) {
        if (victim == null || attacker == null || vRt == null) {
            return;
        }
        try {
            StatsData data = DmzProgression.stats(victim);
            Status status = data == null ? null : data.getStatus();
            if (status == null) {
                return;
            }
            // Either fighter having Friendly Fist can save the knockdown victim.
            boolean ffOn = status.isFriendlyFistEnabled()
                    || isFriendlyFistOn(attacker);
            if (!ffOn) {
                return;
            }
            boolean kd = status.isKnockedDown();
            float hp = victim.m_21223_();
            boolean lethal = hp <= 1.5f;
            if (!kd && !lethal) {
                return;
            }
            // 4.7.68: in a board bout a knockdown is the KO that ends it. 4.8.4 (M1): the first one per fighter per
            // bout heals instead (Friendly Fist guards the pair), the next is the KO.
            if (com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.isBoutPair(victim, attacker)) {
                boardKnockdown(victim, attacker, false);
                return;
            }
            friendlyFistHeal(victim, attacker, vRt);
        } catch (Throwable ignored) {
        }
    }

    /** Full HP, knockdown cleared, both fighters told; the spar keeps going. */
    private static void friendlyFistHeal(ServerPlayer victim, ServerPlayer attacker, SparPlayerRuntime vRt) {
        try {
            victim.m_21153_(victim.m_21233_());
            try {
                StatsData data = DmzProgression.stats(victim);
                Status status = data == null ? null : data.getStatus();
                if (status != null) {
                    status.setKnockedDown(false);
                }
            } catch (Throwable ignored) {
            }
            long now = System.currentTimeMillis();
            stampHitActivity(vRt, attacker.m_7755_().getString(), now, "ki");
            SparPlayerRuntime aRt = runtime(attacker.m_20148_());
            stampHitActivity(aRt, victim.m_7755_().getString(), now, "ki");
            refreshMovementActivity(victim, vRt, now);
            refreshMovementActivity(attacker, aRt, now);
            vRt.graceUntil = 0L;
            aRt.graceUntil = 0L;
            if (now >= vRt.messageNext) {
                vRt.messageNext = now + 4000L;
                DmzRewards.msg(attacker, LmChat.ok("Spar",
                        "Friendly Fist " + UltraStyle.LABEL + "knockdown — healed " + UltraStyle.VALUE
                                + victim.m_7755_().getString() + UltraStyle.LABEL + "."));
                DmzRewards.msg(victim, LmChat.ok("Spar",
                        "Friendly Fist " + UltraStyle.LABEL + "heal from " + UltraStyle.VALUE
                                + attacker.m_7755_().getString() + UltraStyle.LABEL + "."));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isFriendlyFistOn(ServerPlayer player) {
        try {
            StatsData data = DmzProgression.stats(player);
            Status status = data == null ? null : data.getStatus();
            return status != null && status.isFriendlyFistEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void recordCombatExchange(
            ServerPlayer attacker,
            ServerPlayer target,
            boolean ki,
            String kiKind
    ) {
        SparPlayerRuntime aRt = runtime(attacker.m_20148_());
        SparPlayerRuntime tRt = runtime(target.m_20148_());
        long now = System.currentTimeMillis();
        String aName = attacker.m_7755_().getString();
        String tName = target.m_7755_().getString();

        boolean stampOut = !aRt.active || (aRt.partner != null && aRt.partner.equals(target.m_20148_()));
        if (stampOut) {
            aRt.lastOutPartner = tName;
            aRt.lastOutAt = now;
            aRt.lastOutKind = ki ? "ki" : "melee";
            // Real damage exchange — used for release-control drip (not charge/clash holds).
            aRt.lastCombatOutPartner = tName;
            aRt.lastCombatOutAt = now;
            aRt.lastCombatOutKind = ki ? "ki" : "melee";
            tRt.lastInPartner = aName;
            tRt.lastInAt = now;
            if (ki) {
                aRt.lastKiOutAt = now;
                aRt.lastLaserOutAt = now;
            }
        }
        if (aRt.active || tRt.active) {
            return;
        }
        if (!tRt.lastOutPartner.equalsIgnoreCase(aName)) {
            return;
        }
        if (now - tRt.lastOutAt > SESSION_START_WINDOW_MS) {
            return;
        }
        if (attacker.m_9236_() != target.m_9236_()) {
            return;
        }
        if (attacker.m_20270_(target) > MAX_SPAR_DISTANCE) {
            return;
        }
        // 4.7.68: trading hits no longer starts a spar. Plain PvP stays combat; a formal spar (TP, leaderboard,
        // streak, Friendly Fist) starts only from the Spar Board (startBoardSession).
    }

    /** 4.7.68: true when {@code a} and {@code b} are each other's partner in an active spar session. */
    public static boolean inSessionTogether(ServerPlayer a, ServerPlayer b) {
        if (a == null || b == null) {
            return false;
        }
        SparPlayerRuntime ra = RUNTIME.get(a.m_20148_());
        SparPlayerRuntime rb = RUNTIME.get(b.m_20148_());
        return ra != null && rb != null && ra.active && rb.active
                && b.m_20148_().equals(ra.partner) && a.m_20148_().equals(rb.partner);
    }

    /** 4.7.68: true when {@code p}'s spar session trains Potential Unlock (a friendly spar they opted into). */
    public static boolean trainsPotentialInSession(ServerPlayer p) {
        SparPlayerRuntime rt = p == null ? null : RUNTIME.get(p.m_20148_());
        return rt != null && rt.active && !rt.boardRanked && rt.boardPotential;
    }

    /**
     * 4.7.68: the only way a spar starts - a Spar Board accept, with both fighters already in the arena. Each
     * fighter's Potential Unlock opt-in comes from their "Looking for" at accept time; ranked spars never train it.
     */
    public static void startBoardSession(ServerPlayer a, ServerPlayer b, String boutId, boolean ranked,
            boolean potentialA, boolean potentialB) {
        startSession(a, b);
        for (ServerPlayer p : new ServerPlayer[] {a, b}) {
            SparPlayerRuntime rt = runtime(p.m_20148_());
            rt.boardBout = boutId == null ? "" : boutId;
            rt.boardRanked = ranked;
            rt.boardCredit = false;
            rt.boardPotential = !ranked && (p == a ? potentialA : potentialB);
            ServerPlayer other = p == a ? b : a;
            rt.bondLine = bondLine(p, other, ranked);
            rt.rankedGateLeft = ranked ? 0 : rankedGateLeft(p.m_20148_());
            // The start card's chip went out before these were known: send the chip with them now.
            sparHud(p, other.m_7755_().getString(), rt, System.currentTimeMillis());
        }
    }

    /**
     * 4.8.5 (E6): the persistent mentor-bond chip line, or "" when the two are not mentor and apprentice. The apprentice
     * reads the bonus (+18% TP on a ranked spar, which pays TP; a friendly spar pays none); the mentor reads who it is.
     */
    public static String bondLine(ServerPlayer p, ServerPlayer other, boolean ranked) {
        if (isSparringWithOwnMentor(p, other)) {
            return UltraStyle.AQUA + "Mentor spar " + UltraStyle.DIM + (ranked
                    ? "· +" + Math.round(SparCombat.MENTOR_SPAR_BONUS_PCT * 100) + "% TP"
                    : "· training with your mentor");
        }
        if (isSparringWithOwnMentor(other, p)) {
            return UltraStyle.AQUA + "Mentor spar " + UltraStyle.DIM + "· training your apprentice";
        }
        return "";
    }

    /** 4.8.5 (E3): counted friendly spars {@code id} still needs for ranked (0 once past the gate). */
    public static int rankedGateLeft(java.util.UUID id) {
        return Math.max(0, com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog.RANKED_GATE
                - com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.unranked(id));
    }

    /** 4.8.5 (E3): the chip line, "Ranked in N more spars". */
    public static String rankedGateText(int left) {
        return "Ranked in " + left + " more spar" + (left == 1 ? "" : "s");
    }

    private static void startSession(ServerPlayer a, ServerPlayer b) {
        SparPlayerRuntime aRt = runtime(a.m_20148_());
        SparPlayerRuntime bRt = runtime(b.m_20148_());
        long now = System.currentTimeMillis();
        aRt.resetSession();
        bRt.resetSession();
        aRt.active = true;
        bRt.active = true;
        aRt.partner = b.m_20148_();
        bRt.partner = a.m_20148_();
        aRt.startAt = now;
        bRt.startAt = now;
        // Seed movement window only — hits/blocks must not refresh the AFK gate.
        refreshMovementActivity(a, aRt, now);
        refreshMovementActivity(b, bRt, now);
        String tipA = UltraStyle.DIM + "Stay active: trade damage, move, and keep the fight going.";
        String tipB = tipA;
        if (isSparringWithOwnMentor(a, b)) {
            tipA = UltraStyle.AQUA + "Mentor spar " + UltraStyle.DIM + "· +" + Math.round(SparCombat.MENTOR_SPAR_BONUS_PCT * 100) + "% TP";
        } else if (isSparringWithOwnMentor(b, a)) {
            tipB = UltraStyle.AQUA + "Mentor spar " + UltraStyle.DIM + "· +" + Math.round(SparCombat.MENTOR_SPAR_BONUS_PCT * 100) + "% TP";
        } else if (isSparringWithDojoPeer(a, b)) {
            tipA = UltraStyle.AQUA + "Dojo peers " + UltraStyle.DIM + "· +" + Math.round(SparCombat.DOJO_PEER_SPAR_BONUS_PCT * 100) + "% TP";
            tipB = tipA;
        }
        startNotice(a, b.m_7755_().getString(), aRt, tipA, now);
        startNotice(b, a.m_7755_().getString(), bRt, tipB, now);
        SystemTelemetry.log("sparring", "spar_start", a, b, null);
    }

    /**
     * 4.7.87: the session-start card. A HUD player gets the fight pill now (not at the next pulse) and the card's
     * lines ("Session started with ...", the tip) as a short TP-element toast; everyone else gets the card in chat.
     */
    public static void startNotice(ServerPlayer p, String partnerName, SparPlayerRuntime rt, String tip, long now) {
        String card = LmChat.card(
                "Sparring",
                "/lm spar",
                null,
                UltraStyle.GREEN + "Session started with " + UltraStyle.VALUE + partnerName,
                tip);
        if (com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(p)) {
            sparHud(p, partnerName, rt, now);
        }
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(p, card, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.TP,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("spar"), "open:spar", com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR_TOAST_MS);
    }

    public static void endSession(ServerPlayer player, ServerPlayer partner, String reason) {
        if (player == null) {
            return;
        }
        for (ServerPlayer p : new ServerPlayer[] {player, partner}) {
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.hide(p, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.FIGHT);
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.hide(p, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR);
        }
        SparPlayerRuntime aRt = runtime(player.m_20148_());
        if (!aRt.active) {
            return;
        }
        // 4.7.68: settle the board bout first (winner, wagers, ranked credit), so the leaderboard sees the credit.
        com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.beforeSessionEnd(player, partner, reason);
        SparPlayerRuntime bRt = partner == null ? null : runtime(partner.m_20148_());
        long now = System.currentTimeMillis();
        long duration = Math.max(0L, now - aRt.startAt);
        // 4.8.3: a staff end (/lm admin spar end, bout cancel) is no result: no weekly goal time, no history card.
        boolean staffEnd = "staff".equals(reason);
        if (partner != null && !staffEnd) {
            // 4.7.80 weekly goal: time spent sparring (both fighters).
            com.dbzlegacy.adaptivedifficulty.goals.WeeklyGoals.note(player.m_20148_(), com.dbzlegacy.adaptivedifficulty.goals.WeeklyGoals.SPAR_MINUTES, duration);
            com.dbzlegacy.adaptivedifficulty.goals.WeeklyGoals.note(partner.m_20148_(), com.dbzlegacy.adaptivedifficulty.goals.WeeklyGoals.SPAR_MINUTES, duration);
        }
        SparCombat.flushTpMessage(player, aRt);
        if (partner != null && bRt != null) {
            SparCombat.flushTpMessage(partner, bRt);
        }
        report(player, aRt, partner, duration, reason);
        if (partner != null && bRt != null && bRt.active) {
            report(partner, bRt, player, duration, reason);
            // 4.7.68: only a ranked board spar that counted feeds the leaderboard, streak and season RP.
            if (bRt.boardCredit) {
                updateLeaderboard(partner, bRt, duration);
                updateStreak(partner, bRt, duration);
                DojoRankings.onInterDojoSession(player, aRt, partner, bRt, duration);
            }
            if (!staffEnd) {
                recordRecentSession(partner, bRt, player, duration, reason);
            }
            bRt.resetSession();
            bRt.restartCooldownUntil = now + PAIR_RESTART_COOLDOWN_MS;
        }
        if (aRt.boardCredit) {
            updateLeaderboard(player, aRt, duration);
            updateStreak(player, aRt, duration);
        }
        if (!staffEnd) {
            recordRecentSession(player, aRt, partner, duration, reason);
        }
        SystemTelemetry.log("sparring", "spar_end", player, partner,
                SystemTelemetry.fields("reason", reason == null ? "" : reason,
                        "tp", (int) aRt.sessionTp, "ms", duration));
        aRt.resetSession();
        aRt.restartCooldownUntil = now + PAIR_RESTART_COOLDOWN_MS;
        SparStore.get().markDirty();
    }

    private static void report(
            ServerPlayer player,
            SparPlayerRuntime rt,
            ServerPlayer partner,
            long durationMs,
            String reason
    ) {
        String who = partner == null ? "?" : partner.m_7755_().getString();
        List<String> chat = new ArrayList<>();
        chat.add(LmChat.info("Spar", "Session ended with " + UltraStyle.VALUE + who
                + " " + UltraStyle.DIM + "(" + reason + ", " + (durationMs / 1000L) + "s)"));
        chat.add(LmChat.note("Spar", UltraStyle.LABEL + "TP " + UltraStyle.GREEN + "+" + DmzRewards.formatWhole(rt.sessionTp)
                + " " + UltraStyle.DIM + "| melee " + UltraStyle.VALUE + (int) rt.sessionMelee
                + " " + UltraStyle.DIM + "| ki " + UltraStyle.VALUE + (int) rt.sessionKi
                + " " + UltraStyle.DIM + "| combo " + UltraStyle.VALUE + rt.sessionMaxCombo));
        if (rt.clashWins + rt.clashLosses + rt.clashTies > 0) {
            chat.add(LmChat.note("Spar", UltraStyle.LABEL + "Strike clashes: "
                    + UltraStyle.GREEN + "won " + rt.clashWins
                    + " " + UltraStyle.DIM + "| " + UltraStyle.VALUE + "lost " + rt.clashLosses
                    + " " + UltraStyle.DIM + "| " + UltraStyle.VALUE + "tied " + rt.clashTies));
        }
        // 4.7.87: a HUD player reads the same summary (TP earned, melee, ki, combo, clashes) as one TP-element toast.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(player, String.join("\n", chat), com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.TP,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("spar"), "open:spar", com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR_TOAST_MS);
    }

    private static void updateLeaderboard(ServerPlayer player, SparPlayerRuntime rt, long durationMs) {
        if (durationMs < MIN_COUNTED_SESSION_MS) {
            return;
        }
        SparStore.LeaderboardEntry e = SparStore.get().leaderboard.computeIfAbsent(
                player.m_20148_().toString(), k -> new SparStore.LeaderboardEntry());
        e.name = player.m_7755_().getString();
        e.totalTp += rt.sessionTp;
        e.longestMs = Math.max(e.longestMs, durationMs);
        e.bestPayout = Math.max(e.bestPayout, rt.sessionTp);
        e.totalTimeMs += durationMs;
        e.sessions++;
        if (rt.sessionPerfect) {
            e.perfectSessions++;
        }
        e.highestCombo = Math.max(e.highestCombo, rt.sessionMaxCombo);
    }

    /** Persist a finished spar for the Stats board (same 30s gate as lifetime counts). */
    private static void recordRecentSession(
            ServerPlayer player,
            SparPlayerRuntime rt,
            ServerPlayer partner,
            long durationMs,
            String reason
    ) {
        if (player == null || rt == null || durationMs < MIN_COUNTED_SESSION_MS) {
            return;
        }
        SparStore.RecentSession rec = new SparStore.RecentSession();
        rec.partnerName = partner == null ? "?" : partner.m_7755_().getString();
        rec.partnerUuid = partner == null ? "" : partner.m_20148_().toString();
        rec.tp = rt.sessionTp;
        rec.durationMs = durationMs;
        rec.maxCombo = rt.sessionMaxCombo;
        rec.perfect = rt.sessionPerfect;
        rec.endedAt = System.currentTimeMillis();
        rec.reason = reason == null ? "" : reason;
        rec.melee = rt.sessionMelee;
        rec.ki = rt.sessionKi;
        SparStore.get().pushRecent(player.m_20148_().toString(), rec);
    }

    private static void updateStreak(ServerPlayer player, SparPlayerRuntime rt, long durationMs) {
        if (durationMs < STREAK_MIN_SESSION_MS) {
            return;
        }
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        long today = System.currentTimeMillis() / 86_400_000L;
        if (bond.streakLastDay != today) {
            if (bond.streakLastDay == today - 1) {
                bond.streakCurrent = Math.max(0, bond.streakCurrent) + 1;
            } else {
                bond.streakCurrent = 1;
            }
            bond.streakLastDay = today;
            bond.streakBest = Math.max(bond.streakBest, bond.streakCurrent);
            streakNotice(player, bond.streakCurrent);
        }
    }

    /**
     * 4.7.87: "Daily training secured. Streak N days" - in chat, or for a HUD player the same text as a short toast on
     * the spar chip (free once the session ended; the session summary has the TP element).
     */
    public static void streakNotice(ServerPlayer player, int days) {
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(player, LmChat.ok("Spar", "Daily training secured. " + UltraStyle.YELLOW + "Streak "
                + days + " day" + (days == 1 ? "" : "s")), com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("spar"),
                "open:spar", com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR_TOAST_MS);
    }

    /** Seed / hold the movement AFK window (script refreshMovementActivity). */
    private static void refreshMovementActivity(ServerPlayer player, SparPlayerRuntime rt, long now) {
        if (player == null || rt == null) {
            return;
        }
        rt.moveX = player.m_20185_();
        rt.moveY = player.m_20186_();
        rt.moveZ = player.m_20189_();
        rt.moveStampAt = now;
        rt.moveValidUntil = now + movementWindowMs();
    }

    /**
     * Script {@code updateMovement}: only real displacement / velocity refreshes the AFK gate.
     * Hits and blocks never call this — standing still and punching (box farm) expires the window.
     */
    private static void tickMovement(ServerPlayer player, SparPlayerRuntime rt, long now) {
        double x = player.m_20185_();
        double y = player.m_20186_();
        double z = player.m_20189_();
        double dx = x - rt.moveX;
        double dy = y - rt.moveY;
        double dz = z - rt.moveZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double speed = readMotionSpeed(player);
        rt.moveX = x;
        rt.moveY = y;
        rt.moveZ = z;
        if (dist >= MIN_MOVEMENT_DISTANCE || speed >= MIN_MOTION_SPEED) {
            rt.moveStampAt = now;
            rt.moveValidUntil = now + movementWindowMs();
            rt.styleMove += 1.0;
        }
        if (speed >= HEAVY_MOTION_SPEED) {
            rt.heavyMotionUntil = now + 2500L;
        }
    }

    private static double readMotionSpeed(ServerPlayer player) {
        try {
            var motion = player.m_20184_();
            if (motion == null) {
                return 0.0;
            }
            double mx = motion.f_82479_;
            double my = motion.f_82480_;
            double mz = motion.f_82481_;
            return Math.sqrt(mx * mx + my * my + mz * mz);
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private static boolean hasRecentMovement(SparPlayerRuntime rt, long now) {
        return rt != null && rt.moveValidUntil > 0L && now <= rt.moveValidUntil;
    }

    private static void tickClash(ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, long now) {
        boolean selfBeam = DmzRewards.isClashing(player.m_20148_());
        boolean partnerBeam = DmzRewards.isClashing(partner.m_20148_());
        boolean selfStrike = DmzRewards.isStrikeClashing(player.m_20148_());
        boolean partnerStrike = DmzRewards.isStrikeClashing(partner.m_20148_());
        if (selfBeam || partnerBeam || selfStrike || partnerStrike) {
            // Soft linger keeps the match held even if only one side reports clash.
            // Does NOT fake combat clocks — idle drip TP must stop when fighting stops.
            rt.clashUntil = now + 4000L;
            rt.wasClashing = true;
        } else if (rt.wasClashing) {
            // Post-clash hold (4.7.17): covers the loser's stun and re-engaging. No combat stamp.
            rt.wasClashing = false;
            long until = now + postClashHoldMs();
            markHold(rt, until);
            markHold(runtime(partner.m_20148_()), until);
        }
        boolean bothBeam = selfBeam && partnerBeam;
        boolean bothStrike = selfStrike && partnerStrike;
        // Script: TP drip only while BOTH fighters are actively clashing (beam, or strike since 4.7.17).
        if ((bothBeam || bothStrike) && now >= rt.clashNext) {
            rt.clashNext = now + 500L;
            rt.sessionClashMs += 500L;
            if (bothBeam) {
                rt.styleBeam += 1.0;
            } else {
                rt.styleMelee += 1.0;
            }
            SparCombat.awardCombatTp(player, partner, rt,
                    bothBeam ? SparCombat.BEAM_CLASH_TP_PER_TICK : SparCombat.STRIKE_CLASH_TP_PER_TICK, "clash");
        }
        tickStrikeClashResult(player, partner, rt, bothStrike, now);
        // Charging / clash holds keep the match alive without fake hit stamps for drip TP.
        holdSparForKiOrClash(player, partner, rt, now);
    }

    /**
     * Strike clash result (4.7.17). DMZ stuns only the loser (70 ticks, ~8 ticks after the clash
     * releases), so after both fighters stop clashing, the first fighter seen stunned lost. Neither
     * (or both) stunned within {@link #STRIKE_CLASH_RESULT_WINDOW_MS}: a tie or a dissolve. Each
     * fighter's own pulse pays only that fighter: 500 win, 100 loss, 150 tie.
     */
    private static void tickStrikeClashResult(
            ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, boolean bothStrike, long now
    ) {
        if (bothStrike) {
            rt.inStrikeClash = true;
            rt.strikeResultUntil = 0L;
            return;
        }
        if (rt.inStrikeClash) {
            rt.inStrikeClash = false;
            rt.strikeResultUntil = now + STRIKE_CLASH_RESULT_WINDOW_MS;
        }
        if (rt.strikeResultUntil <= 0L) {
            return;
        }
        boolean selfStunned = isStunned(player);
        boolean partnerStunned = isStunned(partner);
        float tp;
        if (selfStunned != partnerStunned) {
            if (partnerStunned) {
                rt.clashWins++;
                tp = SparCombat.STRIKE_CLASH_WIN_TP;
            } else {
                rt.clashLosses++;
                tp = SparCombat.STRIKE_CLASH_LOSS_TP;
            }
        } else if (now >= rt.strikeResultUntil) {
            rt.clashTies++;
            tp = SparCombat.STRIKE_CLASH_TIE_TP;
        } else {
            return;
        }
        rt.strikeResultUntil = 0L;
        SparCombat.awardCombatTp(player, partner, rt, tp, "clash");
    }

    /**
     * 4.7.17: DMZ 2.2.1 stuns (guard break, strike-clash loss, knockdown, strike lock, match freeze:
     * {@code Status.isStunned()}) and clashes (beam or strike) pause the pair's activity clocks. While
     * either fighter is stunned or clashing, the hit, movement and grace windows do not run; they
     * resume where they stopped. No hit or combat stamp is faked. A fighter's own combo and momentum
     * timers freeze the same way while that fighter is stunned or clashing.
     */
    private static void updateFreezes(ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, long now) {
        SparPlayerRuntime pRt = runtime(partner.m_20148_());
        boolean selfHeld = isStunned(player) || isAnyClashing(player.m_20148_());
        boolean partnerHeld = isStunned(partner) || isAnyClashing(partner.m_20148_());
        boolean pair = selfHeld || partnerHeld;
        setPairFrozen(rt, pair, now);
        setPairFrozen(pRt, pair, now);
        setSelfFrozen(rt, selfHeld, now);
    }

    private static void setPairFrozen(SparPlayerRuntime rt, boolean frozen, long now) {
        if (frozen) {
            if (rt.pairFrozenAt <= 0L) {
                rt.pairFrozenAt = now;
            }
            return;
        }
        if (rt.pairFrozenAt <= 0L) {
            return;
        }
        long from = rt.pairFrozenAt;
        rt.pairFrozenAt = 0L;
        if (rt.lastOutAt > 0L) {
            if (rt.hitPauseAnchor != rt.lastOutAt) {
                rt.hitPauseAnchor = rt.lastOutAt;
                rt.hitPauseMs = 0L;
            }
            // Only a hit window still open when the freeze began is paused (an expired one stays expired).
            if (from - rt.lastOutAt - rt.hitPauseMs <= hitWindowMs(rt.lastOutKind)) {
                rt.hitPauseMs += Math.max(0L, now - Math.max(from, rt.lastOutAt));
            }
        }
        if (rt.moveValidUntil > from) {
            rt.moveValidUntil += Math.max(0L, now - Math.max(from, rt.moveStampAt));
        }
        if (rt.graceUntil > 0L) {
            rt.graceUntil += now - from;
        }
    }

    private static void setSelfFrozen(SparPlayerRuntime rt, boolean frozen, long now) {
        if (frozen) {
            if (rt.selfFrozenAt <= 0L) {
                rt.selfFrozenAt = now;
            }
            return;
        }
        if (rt.selfFrozenAt <= 0L) {
            return;
        }
        long from = rt.selfFrozenAt;
        rt.selfFrozenAt = 0L;
        if (rt.comboUntil > from) {
            rt.comboUntil += Math.max(0L, now - Math.max(from, rt.comboStampAt));
        }
        if (rt.momentumUntil > from) {
            rt.momentumUntil += Math.max(0L, now - Math.max(from, rt.momentumStampAt));
        }
    }

    private static boolean isStunned(ServerPlayer player) {
        try {
            StatsData data = DmzProgression.stats(player);
            Status status = data == null ? null : data.getStatus();
            return status != null && status.isStunned();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isAnyClashing(UUID id) {
        return DmzRewards.isClashing(id) || DmzRewards.isStrikeClashing(id);
    }

    /**
     * Standing still mid-charge / clash must not trip AFK gates — but must not fake
     * combat activity either (that was letting idle fighters keep earning release TP).
     * @return true when the pair is currently held
     */
    private static boolean holdSparForKiOrClash(
            ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, long now
    ) {
        if (player == null || partner == null || rt == null) {
            return false;
        }
        SparPlayerRuntime pRt = runtime(partner.m_20148_());
        boolean clashing = now <= rt.clashUntil
                || isAnyClashing(player.m_20148_())
                || isAnyClashing(partner.m_20148_());
        boolean selfCharging = isChargingKi(player);
        boolean partnerCharging = isChargingKi(partner);
        boolean charging = selfCharging || partnerCharging || now < rt.chargingUntil || now < pRt.chargingUntil;
        if (!clashing && !charging) {
            return isActivityHeld(rt, now) || isActivityHeld(pRt, now);
        }
        if (clashing) {
            markHold(rt, now + clashHoldMs());
            markHold(pRt, now + clashHoldMs());
        }
        if (selfCharging || partnerCharging) {
            long until = now + KI_CHARGE_HOLD_MS;
            if (selfCharging) {
                markCharging(rt, until);
                markHold(pRt, until);
            }
            if (partnerCharging) {
                markCharging(pRt, until);
                markHold(rt, until);
            }
        }
        // Movement refresh only — never stamp lastOutAt / lastCombatOutAt here.
        refreshMovementActivity(player, rt, now);
        refreshMovementActivity(partner, pRt, now);
        return true;
    }

    /**
     * KiChargeEvent path: Status.isChargingKi can flicker between charge ticks.
     * Refresh a linger so AFK does not end the spar before the shot lands.
     */
    public static void markKiCharging(ServerPlayer player) {
        if (player == null || !DifficultyConfig.get().enableSparringSystem) {
            return;
        }
        SparPlayerRuntime rt = RUNTIME.get(player.m_20148_());
        if (rt == null || !rt.active || rt.partner == null) {
            return;
        }
        MinecraftServer server = player.m_20194_();
        ServerPlayer partner = server == null ? null : server.m_6846_().m_11259_(rt.partner);
        if (partner == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long until = now + KI_CHARGE_HOLD_MS;
        SparPlayerRuntime pRt = runtime(partner.m_20148_());
        markCharging(rt, until);
        markHold(pRt, until);
        refreshMovementActivity(player, rt, now);
        refreshMovementActivity(partner, pRt, now);
    }

    private static void markHold(SparPlayerRuntime rt, long until) {
        if (rt != null && until > rt.holdUntil) {
            rt.holdUntil = until;
        }
    }

    private static void markCharging(SparPlayerRuntime rt, long until) {
        if (rt == null) {
            return;
        }
        if (until > rt.chargingUntil) {
            rt.chargingUntil = until;
        }
        markHold(rt, until);
    }

    private static boolean isActivityHeld(SparPlayerRuntime rt, long now) {
        return rt != null && (now < rt.holdUntil || now < rt.chargingUntil);
    }

    private static void stampHitActivity(SparPlayerRuntime rt, String partnerName, long now, String kind) {
        if (rt == null) {
            return;
        }
        rt.lastOutAt = now;
        rt.lastOutKind = kind == null ? "melee" : kind;
        if (partnerName != null) {
            rt.lastOutPartner = partnerName;
        }
    }

    private static boolean isChargingKi(ServerPlayer player) {
        try {
            StatsData data = DmzProgression.stats(player);
            Status status = data == null ? null : data.getStatus();
            return status != null && (status.isChargingKi() || status.isActionCharging());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasRecentCombatOut(SparPlayerRuntime rt, String partnerName, long now, long windowMs) {
        if (rt == null || partnerName == null || partnerName.isBlank()) {
            return false;
        }
        if (rt.lastCombatOutAt <= 0L) {
            return false;
        }
        if (!rt.lastCombatOutPartner.isBlank() && !rt.lastCombatOutPartner.equalsIgnoreCase(partnerName)) {
            return false;
        }
        return now - rt.lastCombatOutAt <= windowMs;
    }

    private static void tickReleaseControl(
            ServerPlayer player,
            ServerPlayer partner,
            SparPlayerRuntime rt,
            long now
    ) {
        if (rt == null || !rt.active || partner == null) {
            return;
        }
        // No idle drip during recover grace (stopped fighting - match winding down).
        if (rt.graceUntil > 0L && now < rt.graceUntil) {
            return;
        }
        SparCombat.TrainingValues values = SparCombat.liveValues(player);
        if (values == null || values.release < SparCombat.HIGH_RELEASE_THRESHOLD) {
            return;
        }
        boolean bothClashing = DmzRewards.isClashing(player.m_20148_())
                && DmzRewards.isClashing(partner.m_20148_());
        boolean recentCombat = hasRecentCombatOut(
                rt, partner.m_7755_().getString(), now, RELEASE_COMBAT_WINDOW_MS);
        // Charge/clash soft holds must not grant release TP — only live clash or real hits.
        if (!recentCombat && !bothClashing) {
            return;
        }
        if (!bothClashing && !hasRecentMovement(rt, now)) {
            return;
        }
        if (now < rt.releaseCtrlNext) {
            return;
        }
        rt.releaseCtrlNext = now + 1000L;
        SparCombat.awardCombatTp(player, partner, rt, SparCombat.RELEASE_CONTROL_TP_PER_SEC, "release");
    }

    static final String PERFECT_TEXT = "Perfect Training active";
    /** The spar chip shows a combo break this long. */
    static final long COMBO_BROKEN_SHOW_MS = 2_500L;

    /**
     * 4.7.75: the fight pill (both names, damage dealt and taken, time in the spar) and the spar chip (Perfect
     * Training, combo, combo break, recover countdown) for HUD players. Sends only when the text changes.
     */
    private static void sparHud(ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, long now) {
        sparHud(player, partner == null ? "?" : partner.m_7755_().getString(), rt, now);
    }

    private static void sparHud(ServerPlayer player, String them, SparPlayerRuntime rt, long now) {
        if (!com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(player) || !rt.active) {
            return;
        }
        String me = player.m_7755_().getString();
        java.util.List<String> fight = new java.util.ArrayList<>(java.util.List.of(
                UltraStyle.color("f", me) + " " + UltraStyle.color("e", String.valueOf((int) rt.sessionDmg)) + " "
                        + UltraStyle.color("7", "-") + " " + UltraStyle.color("e", String.valueOf((int) rt.sessionTaken))
                        + " " + UltraStyle.color("f", them),
                UltraStyle.LABEL + "Spar - " + com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.clock(now - rt.startAt)));
        // 4.8.5 (E4): in a board bout Friendly Fist guards, this fighter's own saves left.
        String saves = com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.savesLine(player);
        if (saves != null) {
            fight.add(UltraStyle.LABEL + saves);
        }
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.show(player, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.FIGHT, fight, -1f, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("spar"), "open:spar", 0, false);
        java.util.List<String> chip = sparChipLines(rt, now);
        if (chip.isEmpty()) {
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.hide(player, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR);
        } else {
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.show(player, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.SPAR, chip, -1f, com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("spar"), "open:spar", 0, false);
        }
    }

    /** Spar chip lines (same words as the chat lines they replace); empty when there is nothing to show. */
    public static java.util.List<String> sparChipLines(SparPlayerRuntime rt, long now) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (rt.perfectSeenAt > 0L && now - rt.perfectSeenAt < SparCombat.PERFECT_ACTIONBAR_MS) {
            lines.add(UltraStyle.HEADER + PERFECT_TEXT);
        }
        if (rt.comboBrokenAt > 0L && now - rt.comboBrokenAt < COMBO_BROKEN_SHOW_MS) {
            lines.add(UltraStyle.color("c", "Combo broken (" + rt.comboBrokenReason + ")."));
        } else if (rt.combo >= 2) {
            lines.add(UltraStyle.LABEL + "Combo " + UltraStyle.color("f", "x" + rt.combo));
        }
        if (rt.graceUntil > now) {
            long left = Math.max(1L, (rt.graceUntil - now + 999L) / 1000L);
            lines.add(UltraStyle.YELLOW + "Recover within " + left + "s " + UltraStyle.DIM + "— " + rt.graceReason);
        }
        // 4.8.5 (E6, E3): lines that stay for the whole session, after the moment-to-moment ones (the chip holds 4).
        int max = com.dbzlegacy.adaptivedifficulty.net.gui.NativeHudPacket.MAX_LINES;
        if (rt.bondLine != null && !rt.bondLine.isEmpty() && lines.size() < max) {
            lines.add(rt.bondLine);
        }
        if (rt.active && !rt.boardRanked && rt.rankedGateLeft > 0 && lines.size() < max) {
            lines.add(UltraStyle.LABEL + rankedGateText(rt.rankedGateLeft));
        }
        return lines;
    }

    private static void tickPerfectBanner(
            ServerPlayer player,
            ServerPlayer partner,
            SparPlayerRuntime rt,
            long now
    ) {
        if (rt == null || !rt.active || partner == null) {
            return;
        }
        SparCombat.TrainingValues a = SparCombat.liveValues(player);
        SparCombat.TrainingValues b = SparCombat.liveValues(partner);
        if (!SparCombat.isPerfect(a, b)) {
            return;
        }
        rt.sessionPerfect = true;
        rt.perfectSeenAt = now;
        if (com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(player) || now < rt.messageNext) {
            return;                                     // 4.7.75: HUD players see it on the spar chip
        }
        rt.messageNext = now + SparCombat.PERFECT_ACTIONBAR_MS;
        DmzRewards.msg(player, LmChat.tagged("Spar", UltraStyle.HEADER + PERFECT_TEXT));
    }

    /**
     * Script processSession activity gates:
     * both fighters must exchange damage AND keep moving (unless clash/ki-charge hold).
     * Prevents AFK box-farming: standing still punching still expires the move window.
     * Ki charge uses holdUntil/chargingUntil — not fake hits — so the match stays open
     * through charge-shot without idle release TP.
     *
     * <p>4.8.6 (D): a session where either fighter trains Potential Unlock skips the damage-exchange failure (no
     * "Recover within" damage line, no grace from accept). Distance and movement failures are unchanged.
     */
    private static void tickActivity(ServerPlayer player, ServerPlayer partner, SparPlayerRuntime rt, long now) {
        SparPlayerRuntime pRt = runtime(partner.m_20148_());
        if (rt.pairFrozenAt > 0L || pRt.pairFrozenAt > 0L) {
            // Stun / clash pause (4.7.17): no expiry checks, grace and combo clocks stand still.
            return;
        }
        boolean held = holdSparForKiOrClash(player, partner, rt, now)
                || isActivityHeld(rt, now)
                || isActivityHeld(pRt, now);

        boolean apart = player.m_9236_() != partner.m_9236_() || player.m_20270_(partner) > MAX_SPAR_DISTANCE;
        boolean hitA = !apart && !held && hasRecentOutgoingHit(rt, partner.m_7755_().getString(), now);
        boolean hitB = !apart && !held && hasRecentOutgoingHit(pRt, player.m_7755_().getString(), now);
        boolean potential = trainsPotentialInSession(player) || trainsPotentialInSession(partner);
        String failure = activityFailure(apart, held, hitA, hitB, hasRecentMovement(rt, now),
                hasRecentMovement(pRt, now), potential);

        if (!failure.isEmpty()) {
            handleRecoverableFailure(player, partner, rt, pRt, failure, now);
            return;
        }

        rt.graceUntil = 0L;
        rt.graceWarned = false;
        rt.graceReason = "";
        pRt.graceUntil = 0L;
        pRt.graceWarned = false;
        pRt.graceReason = "";

        if (rt.combo > 0 && now > rt.comboUntil) {
            rt.combo = 0;
        }
        if (rt.momentumTier > 0 && now > rt.momentumUntil) {
            rt.momentumTier = 0;
        }
    }

    public static final String FAIL_APART = "fighters moved too far apart";
    public static final String FAIL_DAMAGE = "both fighters must resume exchanging damage";
    public static final String FAIL_MOVING = "both fighters must resume moving";

    /**
     * The activity gate as a pure rule: "" when the session is fine, else the failure reason. Distance first; a ki /
     * clash hold skips the rest; then damage exchange (skipped when {@code potential}: either fighter trains
     * Potential Unlock in this session, 4.8.6 D), then movement, which runs where it always has: once both fighters
     * have a recent hit.
     */
    public static String activityFailure(boolean apart, boolean held, boolean hitA, boolean hitB, boolean movedA,
            boolean movedB, boolean potential) {
        if (apart) {
            return FAIL_APART;
        }
        if (held) {
            return "";
        }
        if (!hitA || !hitB) {
            return potential ? "" : FAIL_DAMAGE;
        }
        return movedA && movedB ? "" : FAIL_MOVING;
    }

    /** 4.8.6 (D): pins for {@link #activityFailure}. */
    public static java.util.List<String> activitySelfTest() {
        java.util.List<String> bad = new java.util.ArrayList<>();
        if (!FAIL_DAMAGE.equals(activityFailure(false, false, false, false, false, false, false))
                || !FAIL_DAMAGE.equals(activityFailure(false, false, true, false, true, true, false))) {
            bad.add("spar activity: a non-PU session with no damage exchange still fails the damage check");
        }
        if (!"".equals(activityFailure(false, false, false, false, false, false, true))
                || !"".equals(activityFailure(false, false, true, false, true, true, true))) {
            bad.add("spar activity: a PU-training session never fails the damage check");
        }
        if (!FAIL_APART.equals(activityFailure(true, false, false, false, false, false, true))
                || !FAIL_APART.equals(activityFailure(true, true, true, true, true, true, false))) {
            bad.add("spar activity: drifting apart still ends PU and non-PU sessions");
        }
        if (!FAIL_MOVING.equals(activityFailure(false, false, true, true, true, false, true))
                || !FAIL_MOVING.equals(activityFailure(false, false, true, true, false, true, false))
                || !"".equals(activityFailure(false, false, true, true, true, true, false))
                || !"".equals(activityFailure(false, true, false, false, false, false, false))) {
            bad.add("spar activity: the movement check and the ki/clash hold are unchanged");
        }
        return bad;
    }

    private static void handleRecoverableFailure(
            ServerPlayer player,
            ServerPlayer partner,
            SparPlayerRuntime rt,
            SparPlayerRuntime pRt,
            String reason,
            long now
    ) {
        boolean firstHit = landedSinceStart(rt, partner) || landedSinceStart(pRt, player);
        long graceMs = graceMsFor(reason, firstHit, DISTANCE_GRACE_PERIOD_MS, firstHitGraceMs(), sessionGraceMs());
        if (rt.graceUntil <= 0L || !reason.equals(rt.graceReason)) {
            rt.graceUntil = now + graceMs;
            rt.graceReason = reason;
            rt.graceWarned = false;
            if (pRt != null) {
                pRt.graceUntil = rt.graceUntil;
                pRt.graceReason = reason;
                pRt.graceWarned = false;
            }
        } else if (rt.graceUntil > now + graceMs) {
            // 4.8.7: the first hit landed while the 15 s first-hit grace was running; from here the 6 s exchange
            // grace applies (never longer than what was left).
            rt.graceUntil = now + graceMs;
            rt.graceWarned = false;
            if (pRt != null) {
                pRt.graceUntil = rt.graceUntil;
                pRt.graceWarned = false;
            }
        }
        if (!rt.graceWarned) {
            rt.graceWarned = true;
            if (pRt != null) {
                pRt.graceWarned = true;
            }
            long left = Math.max(1L, (rt.graceUntil - now + 999L) / 1000L);
            String msg = LmChat.note("Spar", UltraStyle.YELLOW + "Recover within " + left + "s " + UltraStyle.DIM + "— " + reason);
            // 4.7.75: a HUD player gets a live countdown on the spar chip instead of this one-off line.
            if (!com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(player)) {
                DmzRewards.msg(player, msg);
            }
            if (partner != null && !com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(partner)) {
                DmzRewards.msg(partner, msg);
            }
        }
        if (now >= rt.graceUntil) {
            endSession(player, partner, reason);
        }
    }

    /**
     * 4.8.7: the grace a recoverable failure gets. Distance: 4 s. Damage exchange before either fighter has landed a
     * hit since the session started: the first-hit grace (15 s). Anything else (damage after a hit, movement): 6 s.
     */
    public static long graceMsFor(String reason, boolean firstHitLanded, long distanceMs, long firstHitMs, long sessionMs) {
        if (reason != null && reason.contains("far")) {
            return distanceMs;
        }
        if (FAIL_DAMAGE.equals(reason) && !firstHitLanded) {
            return firstHitMs;
        }
        return sessionMs;
    }

    /** 4.8.7: has this fighter landed a hit on {@code partner} since the session started (stamps already kept). */
    private static boolean landedSinceStart(SparPlayerRuntime rt, ServerPlayer partner) {
        if (rt == null || partner == null || rt.startAt <= 0L) {
            return false;
        }
        String name = partner.m_7755_().getString();
        return rt.lastOutAt >= rt.startAt && name != null && rt.lastOutPartner.equalsIgnoreCase(name);
    }

    /** 4.8.7: pins for {@link #graceMsFor}. */
    public static java.util.List<String> graceSelfTest() {
        java.util.List<String> bad = new java.util.ArrayList<>();
        long d = DISTANCE_GRACE_PERIOD_MS, f = FIRST_HIT_GRACE_PERIOD_MS, s = SESSION_GRACE_PERIOD_MS;
        if (graceMsFor(FAIL_DAMAGE, false, d, f, s) != 15_000L) {
            bad.add("spar grace: a damage lapse before the first hit gets 15 s");
        }
        if (graceMsFor(FAIL_DAMAGE, true, d, f, s) != 6000L || graceMsFor(FAIL_MOVING, true, d, f, s) != 6000L
                || graceMsFor(FAIL_MOVING, false, d, f, s) != 6000L) {
            bad.add("spar grace: a damage lapse after the first hit, or a movement lapse, gets 6 s");
        }
        if (graceMsFor(FAIL_APART, false, d, f, s) != 4000L || graceMsFor(FAIL_APART, true, d, f, s) != 4000L) {
            bad.add("spar grace: drifting apart gets 4 s, before or after the first hit");
        }
        return bad;
    }

    private static boolean hasRecentOutgoingHit(SparPlayerRuntime rt, String partnerName, long now) {
        if (rt == null || partnerName == null || partnerName.isBlank()) {
            return false;
        }
        if (!rt.lastOutPartner.equalsIgnoreCase(partnerName)) {
            return false;
        }
        // Time paused by a stun / clash since this hit does not count (4.7.17).
        long paused = rt.hitPauseAnchor == rt.lastOutAt ? rt.hitPauseMs : 0L;
        return now - rt.lastOutAt - paused <= hitWindowMs(rt.lastOutKind);
    }

    private static long hitWindowMs(String kind) {
        return "ki".equalsIgnoreCase(kind) || "beam".equalsIgnoreCase(kind)
                ? kiHitWindowMs()
                : meleeHitWindowMs();
    }

    public static void registerCombatHit(ServerPlayer player, SparPlayerRuntime rt) {
        long now = System.currentTimeMillis();
        if (now <= rt.comboUntil) {
            rt.combo++;
        } else {
            rt.combo = 1;
        }
        rt.comboStampAt = now;
        rt.comboUntil = now + comboTimeoutMs();
        rt.sessionMaxCombo = Math.max(rt.sessionMaxCombo, rt.combo);
        SparCombat.updateMomentum(player, rt);
    }

    /** @deprecated prefer {@link #registerCombatHit(ServerPlayer, SparPlayerRuntime)} */
    public static void registerCombatHit(SparPlayerRuntime rt) {
        registerCombatHit(null, rt);
    }

    public static void breakCombo(ServerPlayer player, SparPlayerRuntime rt, String reason) {
        if (rt == null) {
            return;
        }
        if (rt.combo > 0 || rt.momentumTier > 0) {
            long now = System.currentTimeMillis();
            rt.comboBrokenAt = now;
            rt.comboBrokenReason = reason == null ? "" : reason;
            if (!com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.active(player) && now >= rt.messageNext) {
                rt.messageNext = now + 1500L;
                DmzRewards.msg(player, LmChat.fail("Spar", "Combo broken (" + reason + ")."));
            }
        }
        rt.combo = 0;
        rt.comboUntil = 0L;
        rt.momentumTier = 0;
        rt.momentumUntil = 0L;
    }

    public static boolean isSparringWithOwnMentor(ServerPlayer player, ServerPlayer partner) {
        if (player == null || partner == null) {
            return false;
        }
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        return bond.mentorUuid != null
                && bond.mentorUuid.equals(partner.m_20148_().toString());
    }

    /**
     * True when both players are apprentices of the same mentor (dojo peers).
     * Does not include mentor↔apprentice spars — use {@link #isSparringWithOwnMentor}.
     */
    public static boolean isSparringWithDojoPeer(ServerPlayer player, ServerPlayer partner) {
        if (player == null || partner == null) {
            return false;
        }
        SparStore.MentorBond a = SparStore.get().bond(player.m_20148_());
        SparStore.MentorBond b = SparStore.get().bond(partner.m_20148_());
        if (a == null || b == null) {
            return false;
        }
        String mentorA = a.mentorUuid;
        String mentorB = b.mentorUuid;
        if (mentorA == null || mentorA.isBlank() || mentorB == null || mentorB.isBlank()) {
            return false;
        }
        if (!mentorA.equalsIgnoreCase(mentorB)) {
            return false;
        }
        // Neither fighter is the shared mentor (that's the mentor-spar path).
        String mentorKey = mentorA;
        return !mentorKey.equalsIgnoreCase(player.m_20148_().toString())
                && !mentorKey.equalsIgnoreCase(partner.m_20148_().toString());
    }

    /**
     * 4.8.15: the mentor share of {@code amount} TP {@code apprentice} earned on a ranked hit, held in {@code rt} with
     * the hit's TP until the bout settles ({@link #payMentorShares}). Same share as before (the dojo-diluted rate,
     * rounded per hit, at least 1 for a single apprentice, only while the mentor is online); it is just paid later.
     */
    public static void accrueMentorShare(ServerPlayer apprentice, SparPlayerRuntime rt, int amount) {
        if (apprentice == null || rt == null || amount <= 0) {
            return;
        }
        SparStore.MentorBond bond = SparStore.get().bond(apprentice.m_20148_());
        if (bond.mentorUuid == null || bond.mentorUuid.isBlank()) {
            return;
        }
        MinecraftServer server = apprentice.m_20194_();
        if (server == null) {
            return;
        }
        try {
            UUID mentorId = UUID.fromString(bond.mentorUuid);
            ServerPlayer mentor = server.m_6846_().m_11259_(mentorId);
            if (mentor == null) {
                return;
            }
            // Dilute share across the dojo so total mentor take stays ≤ one-apprentice rate.
            SparStore.MentorBond mentorBond = SparStore.get().bond(mentorId);
            int roster = mentorBond == null ? 1 : Math.max(1, mentorBond.apprenticeCount());
            float pct = SparCombat.MENTOR_SHARE_PCT / (float) roster;
            int share = Math.round(amount * pct);
            if (share < 1) {
                if (roster == 1) {
                    share = 1;
                } else {
                    return;
                }
            }
            rt.pendingMentorShare.computeIfAbsent(mentorId,
                    k -> java.util.Collections.synchronizedList(new ArrayList<>())).add(share);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 4.8.15: pay the mentor shares {@code apprentice}'s counted ranked bout held, to each mentor still online, then
     * clear them. Called only from the settle of a counted bout.
     */
    public static void payMentorShares(ServerPlayer apprentice, SparPlayerRuntime rt) {
        if (apprentice == null || rt == null || rt.pendingMentorShare.isEmpty()) {
            return;
        }
        MinecraftServer server = apprentice.m_20194_();
        try {
            for (Map.Entry<UUID, List<Integer>> e : new ArrayList<>(rt.pendingMentorShare.entrySet())) {
                ServerPlayer mentor = server == null ? null : server.m_6846_().m_11259_(e.getKey());
                if (mentor == null || e.getValue() == null) {
                    continue;
                }
                SparStore.MentorBond mentorBond = SparStore.get().bond(e.getKey());
                int roster = mentorBond == null ? 1 : Math.max(1, mentorBond.apprenticeCount());
                boolean staff = StaffAccess.isStaff(mentor);
                String reason = staff
                        ? ("Mentor share from " + apprentice.m_7755_().getString()
                        + (roster > 1 ? " " + UltraStyle.DIM + "(dojo " + roster + ")" : ""))
                        : "apprentice";
                // One grant per held hit, exactly as 4.8.14 paid them per hit (DragonMineZ rounds each grant).
                double before = DmzProgression.stats(mentor) == null ? 0.0
                        : DmzProgression.stats(mentor).getResources().getTrainingPointsExact();
                boolean any = false;
                for (Integer share : new ArrayList<>(e.getValue())) {
                    if (share != null && share > 0) {
                        any |= DmzRewards.awardTp(mentor, share, reason, false, "Mentor", false);
                    }
                }
                if (any) {
                    DmzRewards.syncTp(mentor);
                    if (SparStore.get().mentorTpMessagesOn(mentor.m_20148_())) {
                        double after = DmzProgression.stats(mentor).getResources().getTrainingPointsExact();
                        DmzRewards.showTpLine(mentor, after - before, reason, "Mentor");
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            rt.pendingMentorShare.clear();
        }
    }

    /* ========================= Commands / mentor ========================= */

    public static List<String> statsLines(ServerPlayer player) {
        List<String> lines = new ArrayList<>();
        List<SparStore.RecentSession> recent = SparStore.get().recentFor(player.m_20148_().toString());
        if (recent.isEmpty()) {
            lines.add(UltraStyle.LABEL + "No finished spars yet");
            lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "Fight someone, then open Stats again.");
        } else {
            // One multi-line report tile per spar (GUI groups UltraStyle.DIM + "  -" under the title).
            int i = 1;
            for (SparStore.RecentSession r : recent) {
                appendRecentReport(lines, i, r);
                i++;
            }
        }
        lines.addAll(statsOverviewLines(player));
        return lines;
    }

    /**
     * Compact lifetime / bond summary for Ultra stats (no Combat block, no full report dump).
     * Fight details open via {@link #recentReportLines}.
     */
    public static List<String> statsOverviewLines(ServerPlayer player) {
        List<String> lines = new ArrayList<>();
        if (player == null) {
            return lines;
        }
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        SparStore.LeaderboardEntry lb = SparStore.get().leaderboard.get(player.m_20148_().toString());
        // 4.7.84: four lines (was nine), so Your spar stats and its three fight buttons fit in 300 px. The apprentice
        // count drops the fixed "/8": the real cap is the dojo's capacity, shown on Masters & Disciples.
        int apps = bond.apprenticeCount();
        lines.add(UltraStyle.LABEL + "Mentor " + UltraStyle.VALUE
                + (bond.mentorName == null || bond.mentorName.isBlank() ? "none" : bond.mentorName)
                + UltraStyle.DIM + " | " + UltraStyle.LABEL + "Apprentices " + UltraStyle.VALUE
                + (apps <= 0 ? "none" : String.valueOf(apps)));
        lines.add(UltraStyle.LABEL + "Spar streak " + UltraStyle.VALUE + bond.streakCurrent
                + (bond.streakCurrent == 1 ? " day" : " days") + UltraStyle.DIM + " (best " + bond.streakBest + ")");
        if (lb != null) {
            lines.add(UltraStyle.LABEL + "TP from spars " + UltraStyle.GREEN + DmzRewards.formatWhole(lb.totalTp)
                    + UltraStyle.DIM + " | " + UltraStyle.LABEL + "best spar " + UltraStyle.GREEN
                    + DmzRewards.formatWhole(lb.bestPayout));
            lines.add(UltraStyle.LABEL + "Spars " + UltraStyle.VALUE + lb.sessions
                    + UltraStyle.DIM + " | " + UltraStyle.LABEL + "perfect " + UltraStyle.VALUE + lb.perfectSessions
                    + UltraStyle.DIM + " | " + UltraStyle.LABEL + "best combo " + UltraStyle.VALUE + lb.highestCombo);
        } else {
            lines.add(UltraStyle.LABEL + "No lifetime totals yet.");
        }
        return lines;
    }

    /**
     * Button labels for the last finished spars ({@code index\tlabel}, 1-based index).
     * Cap matches {@link SparStore#RECENT_SESSION_LIMIT}.
     */
    public static List<String> recentFightCards(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        List<SparStore.RecentSession> recent = SparStore.get().recentFor(player.m_20148_().toString());
        int i = 1;
        for (SparStore.RecentSession r : recent) {
            if (r == null || i > SparStore.RECENT_SESSION_LIMIT) {
                continue;
            }
            String who = r.partnerName == null || r.partnerName.isBlank() ? "unknown" : r.partnerName;
            who = who.replace('\t', ' ').replace('\n', ' ');
            String when = r.endedAt > 0L ? formatEndedAgo(r.endedAt) : "";
            String label = "vs " + who + (when.isBlank() ? "" : " (" + when + ")");
            out.add(i + "\t" + label);
            i++;
        }
        return out;
    }

    /** Full report lines for one recent spar (1-based index), or empty if missing. */
    public static List<String> recentReportLines(ServerPlayer player, int index) {
        List<String> lines = new ArrayList<>();
        if (player == null || index < 1) {
            return lines;
        }
        List<SparStore.RecentSession> recent = SparStore.get().recentFor(player.m_20148_().toString());
        if (index > recent.size()) {
            return lines;
        }
        SparStore.RecentSession r = recent.get(index - 1);
        appendRecentReport(lines, index, r);
        return lines;
    }

    /** One individual spar report block (title + dashed detail lines). */
    private static void appendRecentReport(List<String> lines, int index, SparStore.RecentSession r) {
        if (lines == null || r == null) {
            return;
        }
        String who = r.partnerName == null || r.partnerName.isBlank() ? "unknown" : r.partnerName;
        String perfect = r.perfect ? " " + UltraStyle.GOLD + "Perfect" : "";
        lines.add(UltraStyle.GOLD + "Spar Report #" + index + " " + UltraStyle.DIM + "vs " + UltraStyle.VALUE + who);
        lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "TP " + UltraStyle.GREEN + "+" + DmzRewards.formatWhole(r.tp));
        lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "Time " + UltraStyle.VALUE + formatDuration(r.durationMs));
        lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "Melee " + UltraStyle.VALUE + DmzRewards.formatWhole(r.melee)
                + " " + UltraStyle.DIM + "| " + UltraStyle.LABEL + "Ki " + UltraStyle.VALUE + DmzRewards.formatWhole(r.ki));
        lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "Combo " + UltraStyle.VALUE + r.maxCombo + perfect);
        if (r.reason != null && !r.reason.isBlank()) {
            lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "Ended " + UltraStyle.VALUE + r.reason);
        }
        if (r.endedAt > 0L) {
            lines.add(UltraStyle.DIM + "  - " + UltraStyle.LABEL + "When " + UltraStyle.VALUE + formatEndedAgo(r.endedAt));
        }
    }

    private static String formatEndedAgo(long endedAtMs) {
        long ago = Math.max(0L, System.currentTimeMillis() - endedAtMs);
        long sec = ago / 1000L;
        if (sec < 60L) {
            return sec + "s ago";
        }
        long min = sec / 60L;
        if (min < 60L) {
            return min + "m ago";
        }
        long hr = min / 60L;
        if (hr < 48L) {
            return hr + "h ago";
        }
        return (hr / 24L) + "d ago";
    }

    private static String formatDuration(long ms) {
        long sec = Math.max(0L, ms / 1000L);
        long min = sec / 60L;
        long rem = sec % 60L;
        if (min <= 0) {
            return rem + "s";
        }
        return min + "m" + rem + "s";
    }

    public static List<String> topLines(String category, int limit) {
        List<String> lines = new ArrayList<>();
        String cat = category == null || category.isBlank() ? "tp" : category.trim().toLowerCase();
        String label = switch (cat) {
            case "sessions", "session" -> "Sessions";
            case "perfect", "perfects" -> "Perfect spars";
            case "combo" -> "Combo";
            case "time" -> "Time";
            default -> "Training points";
        };
        lines.add(UltraStyle.HEADER + "Hall of Infamy " + UltraStyle.DIM + "- " + UltraStyle.VALUE + label);
        List<Map.Entry<String, SparStore.LeaderboardEntry>> entries =
                new ArrayList<>(SparStore.get().leaderboard.entrySet());
        entries.sort((a, b) -> {
            SparStore.LeaderboardEntry ea = a.getValue();
            SparStore.LeaderboardEntry eb = b.getValue();
            double va = switch (cat) {
                case "sessions", "session" -> ea == null ? 0 : ea.sessions;
                case "perfect", "perfects" -> ea == null ? 0 : ea.perfectSessions;
                case "combo" -> ea == null ? 0 : ea.highestCombo;
                case "time" -> ea == null ? 0 : ea.totalTimeMs;
                default -> ea == null ? 0 : ea.totalTp;
            };
            double vb = switch (cat) {
                case "sessions", "session" -> eb == null ? 0 : eb.sessions;
                case "perfect", "perfects" -> eb == null ? 0 : eb.perfectSessions;
                case "combo" -> eb == null ? 0 : eb.highestCombo;
                case "time" -> eb == null ? 0 : eb.totalTimeMs;
                default -> eb == null ? 0 : eb.totalTp;
            };
            return Double.compare(vb, va);
        });
        int i = 1;
        for (Map.Entry<String, SparStore.LeaderboardEntry> e : entries) {
            if (i > Math.max(1, limit)) {
                break;
            }
            SparStore.LeaderboardEntry lb = e.getValue();
            if (lb == null) {
                continue;
            }
            String value = switch (cat) {
                case "sessions", "session" -> String.valueOf(lb.sessions);
                case "perfect", "perfects" -> String.valueOf(lb.perfectSessions);
                case "combo" -> String.valueOf(lb.highestCombo);
                case "time" -> (lb.totalTimeMs / 60000L) + "m";
                default -> DmzRewards.formatWhole(lb.totalTp) + " TP";
            };
            lines.add(UltraStyle.YELLOW + "#" + i + " " + UltraStyle.VALUE + (lb.name == null || lb.name.isBlank() ? "?" : lb.name)
                    + " " + UltraStyle.LABEL + value);
            i++;
        }
        if (i == 1) {
            lines.add(UltraStyle.LABEL + "No sparring data yet.");
        }
        return lines;
    }

    public static List<String> dojoTopLines(String category, int limit) {
        return DojoRankings.topLines(category, limit);
    }

    public static List<String> dojoTopCards(String category, int limit) {
        return DojoRankings.topCards(category, limit);
    }

    public static List<String> dojoInfoLines(ServerPlayer player) {
        return DojoRankings.infoLines(player);
    }

    public static List<String> pendingDojoWarCards(ServerPlayer player) {
        return DojoRankings.pendingDojoWarCards(player);
    }

    public static int pendingDojoWarCount(ServerPlayer player) {
        return DojoRankings.pendingDojoWarCount(player);
    }

    public static String dojoRevokeWar(ServerPlayer player, String targetMasterUuid) {
        return DojoRankings.revokeOutgoingChallenge(player, targetMasterUuid);
    }

    public static List<String> rivalDojoCards(ServerPlayer player) {
        return DojoRankings.rivalDojoCards(player);
    }

    public static List<String> dojoHallOfFameLines() {
        return DojoRankings.hallOfFameLines();
    }

    public static List<String> dojoMemberLines(ServerPlayer player) {
        return DojoRankings.memberLines(player);
    }

    public static List<String> dojoPreviousMemberLines(ServerPlayer player) {
        return DojoRankings.previousMemberLines(player);
    }

    public static List<String> dojoMemberCards(ServerPlayer player) {
        return DojoRankings.memberContributionCards(player);
    }

    public static String dojoSetName(ServerPlayer player, String name) {
        return DojoRankings.setDojoName(player, name);
    }

    public static String dojoSetBanner(ServerPlayer player, String material) {
        return DojoRankings.setDojoBanner(player, material);
    }

    public static String endCommand(ServerPlayer player) {
        SparPlayerRuntime rt = runtime(player.m_20148_());
        if (!rt.active) {
            return UltraStyle.DANGER + "No active spar session.";
        }
        ServerPlayer partner = player.m_20194_() == null || rt.partner == null
                ? null
                : player.m_20194_().m_6846_().m_11259_(rt.partner);
        endSession(player, partner, "command");
        return UltraStyle.YELLOW + "Spar session ended.";
    }

    /**
     * 4.8.3: staff force-end of {@code player}'s spar session with no result: no ranked credit, no streak, no history
     * card, no weekly goal time; a board bout is cancelled ({@code BoardSpar.staffCancelBout}, wager refunded). TP
     * already earned during the fight stays (it is paid as the fight runs). Returns the partner's name, or null when
     * the player is not sparring.
     */
    public static String staffEndSession(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        SparPlayerRuntime rt = runtime(player.m_20148_());
        if (!rt.active) {
            return null;
        }
        ServerPlayer partner = player.m_20194_() == null || rt.partner == null
                ? null
                : player.m_20194_().m_6846_().m_11259_(rt.partner);
        String partnerName = partner == null ? "their partner" : partner.m_7755_().getString();
        if (com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.inBout(player.m_20148_())) {
            com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar.staffCancelBout(player.m_20148_());
            if (!rt.active) {
                return partnerName;
            }
        }
        rt.boardCredit = false;
        if (partner != null) {
            runtime(partner.m_20148_()).boardCredit = false;
        }
        endSession(player, partner, "staff");
        return partnerName;
    }

    /**
     * 4.8.3: staff reset of one player's spar record: the daily spar streak (current, best, last day), the lifetime
     * TP from spars and best spar payout, the leaderboard streak counters, and the ranking points they gave their dojo
     * this season. Session counts, times, combos, history, bonds and the dojo's own total stay. Returns one plain line
     * per field that changed (empty when there was nothing to reset).
     */
    public static List<String> resetSparRecord(String uuid) {
        List<String> done = new ArrayList<>();
        if (uuid == null || uuid.isBlank()) {
            return done;
        }
        SparStore store = SparStore.get();
        SparStore.MentorBond bond = store.bondsByPlayer.get(uuid);
        if (bond != null) {
            if (bond.streakCurrent != 0 || bond.streakBest != 0) {
                done.add("Daily spar streak " + bond.streakCurrent + " (best " + bond.streakBest + ") set to 0");
            }
            bond.streakCurrent = 0;
            bond.streakBest = 0;
            bond.streakLastDay = -999999L;
        }
        SparStore.LeaderboardEntry lb = store.leaderboard.get(uuid);
        if (lb != null) {
            if (lb.totalTp != 0 || lb.bestPayout != 0) {
                done.add("TP from spars " + DmzRewards.formatWhole(lb.totalTp) + " (best spar "
                        + DmzRewards.formatWhole(lb.bestPayout) + ") set to 0");
            }
            if (lb.currentStreak != 0 || lb.bestStreak != 0) {
                done.add("Leaderboard streak " + lb.currentStreak + " (best " + lb.bestStreak + ") set to 0");
            }
            lb.totalTp = 0;
            lb.bestPayout = 0;
            lb.currentStreak = 0;
            lb.bestStreak = 0;
        }
        if (store.dojoSeason != null && store.dojoSeason.leaderboard != null) {
            for (SparStore.DojoEntry entry : store.dojoSeason.leaderboard.values()) {
                SparStore.DojoMemberStats m = entry == null || entry.members == null ? null : entry.members.get(uuid);
                if (m != null && m.rpContributed != 0) {
                    done.add("Season ranking points given to " + (entry.mentorName == null || entry.mentorName.isBlank()
                            ? "their dojo" : entry.mentorName + "'s dojo") + " " + (int) m.rpContributed + " set to 0");
                    m.rpContributed = 0;
                }
            }
        }
        store.markDirty();
        return done;
    }

    public static String setTpMsg(ServerPlayer player, Boolean on) {
        if (player == null) {
            return UltraStyle.DANGER + "Players only.";
        }
        if (on == null) {
            boolean cur = SparStore.get().tpMessagesOn(player.m_20148_());
            return UltraStyle.YELLOW + "Spar TP chat: " + (cur ? "ON" : "OFF");
        }
        SparStore.get().setTpMessages(player.m_20148_(), on);
        return UltraStyle.YELLOW + "Spar TP chat " + (on ? "ON" : "OFF")
                + (on ? " — combat TP gains show in chat" : " — muted");
    }

    public static String setMentorTpMsg(ServerPlayer player, Boolean on) {
        if (player == null) {
            return UltraStyle.DANGER + "Players only.";
        }
        if (on == null) {
            boolean cur = SparStore.get().mentorTpMessagesOn(player.m_20148_());
            return UltraStyle.YELLOW + "Mentor TP chat: " + (cur ? "ON" : "OFF");
        }
        SparStore.get().setMentorTpMessages(player.m_20148_(), on);
        return UltraStyle.YELLOW + "Mentor TP chat " + (on ? "ON" : "OFF")
                + (on ? " — apprentice share TP shows in chat" : " — muted");
    }

    public static String mentorInvite(ServerPlayer player, ServerPlayer target) {
        if (target == null) {
            return UltraStyle.DANGER + "Player not online.";
        }
        if (player.m_20148_().equals(target.m_20148_())) {
            return UltraStyle.DANGER + "You cannot mentor yourself.";
        }
        SparStore.MentorBond mine = SparStore.get().bond(player.m_20148_());
        long now = System.currentTimeMillis();
        // Cooldown set when releasing an apprentice / changing roster.
        if (now < mine.apprenticeChangeReadyAt) {
            // 4.7.84 (walk-rival 4.3): say what happened and when it ends.
            return UltraStyle.DANGER + "You changed your apprentices recently. You can invite again in "
                    + UltraStyle.VALUE + com.dbzlegacy.adaptivedifficulty.dojo.DojoService.cooldownText(
                            mine.apprenticeChangeReadyAt - now) + UltraStyle.DANGER + ".";
        }
        if (mine.isMentoringUuid(target.m_20148_().toString())) {
            return UltraStyle.DANGER + "You already mentor " + UltraStyle.VALUE + target.m_7755_().getString() + UltraStyle.DANGER + ".";
        }
        if (mine.apprenticeCount() >= apprenticeCap(player.m_20148_().toString())) {
            return UltraStyle.DANGER + "Dojo full (" + UltraStyle.VALUE + apprenticeCap(player.m_20148_().toString()) + " " + UltraStyle.DANGER + "disciples). Buy Disciple capacity on Dojo > Upgrades for more room.";
        }
        SparStore.MentorBond theirs = SparStore.get().bond(target.m_20148_());
        if (theirs.mentorUuid != null && !theirs.mentorUuid.isBlank()) {
            return UltraStyle.DANGER + "They already have a mentor.";
        }
        SparStore.BondInvite invite = new SparStore.BondInvite();
        invite.fromUuid = player.m_20148_().toString();
        invite.fromName = player.m_7755_().getString();
        invite.kind = "apprentice"; // player asks target to be apprentice
        invite.expiresAt = now + MENTOR_INVITE_MS;
        SparStore.get().invites.put(target.m_20148_().toString(), invite);
        SparStore.get().markDirty();
        inviteNotice(target, invite.fromName, "Apprentice");
        return UltraStyle.GREEN + "Invite sent to " + UltraStyle.VALUE + target.m_7755_().getString() + UltraStyle.GREEN + ".";
    }

    /** 4.7.87: Masters & Disciples &gt; Bond invites, where Accept and Decline live. */
    public static final String BOND_INVITES_ACTION = "go:dojo|pending";
    /** 4.7.87: Masters & Disciples. */
    public static final String BONDS_ACTION = "go:dojo|mentor";

    /**
     * 4.7.87: a bond invite. In chat as before; for a HUD player a dojo pill with the same two lines that opens Bond
     * invites (Accept and Decline stay on that page).
     */
    public static void inviteNotice(ServerPlayer target, String fromName, String role) {
        String head = LmChat.note("Mentor", UltraStyle.VALUE + fromName + " " + UltraStyle.YELLOW + "wants you as their "
                + role + ".");
        String tip = LmChat.tip("/lm spar", "- Masters & Disciples - Bond invites to Accept or Decline");
        List<String> lines = new ArrayList<>(com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.chatLines(head));
        lines.add(UltraStyle.LABEL + "Masters & Disciples - Bond invites to Accept or Decline");
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(target, head + "\n" + tip,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR, lines,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("dojo"), BOND_INVITES_ACTION,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR_REQUEST_MS);
    }

    /** 4.7.87: a bond reply (accepted, denied, cancelled): chat, or a dojo toast that opens Masters & Disciples. */
    static void bondNotice(ServerPlayer p, String chat) {
        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(p, chat,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("dojo"), BONDS_ACTION,
                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR_TOAST_MS);
    }

    public static String apprenticeInvite(ServerPlayer player, ServerPlayer target) {
        if (target == null) {
            return UltraStyle.DANGER + "Player not online.";
        }
        if (player.m_20148_().equals(target.m_20148_())) {
            return UltraStyle.DANGER + "You cannot pick yourself. Pick another player.";
        }
        SparStore.MentorBond mine = SparStore.get().bond(player.m_20148_());
        long now = System.currentTimeMillis();
        // Cooldown set when leaving a mentor.
        if (now < mine.mentorChangeReadyAt) {
            return UltraStyle.DANGER + "You left a master recently. You can ask a new one in "
                    + UltraStyle.VALUE + com.dbzlegacy.adaptivedifficulty.dojo.DojoService.cooldownText(
                            mine.mentorChangeReadyAt - now) + UltraStyle.DANGER + ".";
        }
        if (mine.mentorUuid != null && !mine.mentorUuid.isBlank()) {
            return UltraStyle.DANGER + "You already have a mentor.";
        }
        SparStore.MentorBond theirs = SparStore.get().bond(target.m_20148_());
        if (theirs.apprenticeCount() >= apprenticeCap(target.m_20148_().toString())) {
            return UltraStyle.DANGER + "Their dojo is full (" + UltraStyle.VALUE + apprenticeCap(target.m_20148_().toString()) + " " + UltraStyle.DANGER + "disciples).";
        }
        SparStore.BondInvite invite = new SparStore.BondInvite();
        invite.fromUuid = player.m_20148_().toString();
        invite.fromName = player.m_7755_().getString();
        invite.kind = "mentor"; // player asks target to be mentor
        invite.expiresAt = now + MENTOR_INVITE_MS;
        SparStore.get().invites.put(target.m_20148_().toString(), invite);
        SparStore.get().markDirty();
        inviteNotice(target, invite.fromName, "Mentor");
        return UltraStyle.GREEN + "Invite sent to " + UltraStyle.VALUE + target.m_7755_().getString() + UltraStyle.GREEN + ".";
    }

    /**
     * Encoded pending mentor invites for GUI boards:
     * {@code uuid\tname\tIN|OUT\texpiresAtMs\tonline(0/1)\tkind(mentor|apprentice)}.
     * IN = someone invited you; OUT = you invited them. Kind is the role requested of the recipient.
     */
    public static List<String> pendingMentorInviteCards(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        expireInvites(System.currentTimeMillis());
        String me = player.m_20148_().toString();
        MinecraftServer server = player.m_20194_();
        long now = System.currentTimeMillis();

        SparStore.BondInvite incoming = SparStore.get().invites.get(me);
        if (incoming != null && now <= incoming.expiresAt) {
            String uuid = incoming.fromUuid == null ? "" : incoming.fromUuid;
            String name = incoming.fromName == null || incoming.fromName.isBlank() ? uuid : incoming.fromName;
            name = name.replace('\t', ' ').replace('\n', ' ');
            boolean online = isOnline(server, uuid);
            String kind = incoming.kind == null || incoming.kind.isBlank() ? "apprentice" : incoming.kind;
            out.add(uuid + "\t" + name + "\tIN\t" + incoming.expiresAt + "\t" + (online ? "1" : "0")
                    + "\t" + kind);
        }

        for (Map.Entry<String, SparStore.BondInvite> e : SparStore.get().invites.entrySet()) {
            SparStore.BondInvite inv = e.getValue();
            if (inv == null || now > inv.expiresAt) {
                continue;
            }
            if (inv.fromUuid == null || !me.equals(inv.fromUuid)) {
                continue;
            }
            String targetUuid = e.getKey() == null ? "" : e.getKey();
            if (targetUuid.equals(me)) {
                continue;
            }
            String name = resolveName(server, targetUuid, inv);
            name = name.replace('\t', ' ').replace('\n', ' ');
            boolean online = isOnline(server, targetUuid);
            String kind = inv.kind == null || inv.kind.isBlank() ? "apprentice" : inv.kind;
            out.add(targetUuid + "\t" + name + "\tOUT\t" + inv.expiresAt + "\t" + (online ? "1" : "0")
                    + "\t" + kind);
        }
        return out;
    }

    public static int pendingMentorInviteCount(ServerPlayer player) {
        return pendingMentorInviteCards(player).size();
    }

    /** Incoming invite args ({@code uuid:} preferred) for Accept/Decline pickers. */
    public static List<String> pendingIncomingMentorArgs(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        expireInvites(System.currentTimeMillis());
        SparStore.BondInvite incoming = SparStore.get().invites.get(player.m_20148_().toString());
        if (incoming == null || System.currentTimeMillis() > incoming.expiresAt) {
            return out;
        }
        if (incoming.fromUuid != null && !incoming.fromUuid.isBlank()) {
            out.add("uuid:" + incoming.fromUuid);
        } else if (incoming.fromName != null && !incoming.fromName.isBlank()) {
            out.add(incoming.fromName);
        }
        return out;
    }

    public static String mentorAccept(ServerPlayer player) {
        return mentorAccept(player, null);
    }

    public static String mentorAccept(ServerPlayer player, String fromArg) {
        String me = player == null ? "?" : player.m_20148_().toString();
        SparStore.BondInvite invite = SparStore.get().invites.get(me);
        long now = System.currentTimeMillis();
        boolean found = invite != null;
        boolean expired = invite != null && now > invite.expiresAt;
        boolean match =
                fromArg == null || fromArg.isBlank() || matchesInviteFrom(invite, fromArg);
        LmLog.event(
                "[{}] mentorAccept player={} fromArg={} inviteFound={} expired={} match={} "
                        + "inviteFromUuid={} inviteFromName={} inviteKind={} expiresInMs={}",
                AdaptiveDifficultyMod.MOD_ID,
                player == null ? "?" : player.m_7755_().getString(),
                fromArg,
                found,
                expired,
                match,
                invite == null ? null : invite.fromUuid,
                invite == null ? null : invite.fromName,
                invite == null ? null : invite.kind,
                invite == null ? -1L : (invite.expiresAt - now));
        if (invite == null || now > invite.expiresAt) {
            SparStore.get().invites.remove(me);
            SparStore.get().markDirty();
            return UltraStyle.DANGER + "No pending invite.";
        }
        if (fromArg != null && !fromArg.isBlank() && !match) {
            AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] mentorAccept picker mismatch player={} fromArg={} inviteFromUuid={} inviteFromName={}",
                    AdaptiveDifficultyMod.MOD_ID,
                    player.m_7755_().getString(),
                    fromArg,
                    invite.fromUuid,
                    invite.fromName);
            return UltraStyle.DANGER + "That invite is not pending for you.";
        }
        MinecraftServer server = player.m_20194_();
        ServerPlayer other = resolveInviter(server, invite);
        if (other == null) {
            LmLog.event(
                    "[{}] mentorAccept inviter offline player={} fromUuid={}",
                    AdaptiveDifficultyMod.MOD_ID,
                    player.m_7755_().getString(),
                    invite.fromUuid);
            return UltraStyle.DANGER + "Inviter is no longer online.";
        }
        ServerPlayer mentor;
        ServerPlayer apprentice;
        if ("mentor".equals(invite.kind)) {
            mentor = player;
            apprentice = other;
        } else {
            mentor = other;
            apprentice = player;
        }
        SparStore.MentorBond mentorBond = SparStore.get().bond(mentor.m_20148_());
        SparStore.MentorBond apprenticeBond = SparStore.get().bond(apprentice.m_20148_());
        if (apprenticeBond.mentorUuid != null && !apprenticeBond.mentorUuid.isBlank()
                && !apprenticeBond.mentorUuid.equalsIgnoreCase(mentor.m_20148_().toString())) {
            SparStore.get().invites.remove(player.m_20148_().toString());
            SparStore.get().markDirty();
            return UltraStyle.DANGER + "They already have a mentor.";
        }
        if (!mentorBond.isMentoringUuid(apprentice.m_20148_().toString())
                && mentorBond.apprenticeCount() >= apprenticeCap(mentor.m_20148_().toString())) {
            SparStore.get().invites.remove(player.m_20148_().toString());
            SparStore.get().markDirty();
            return UltraStyle.DANGER + "Dojo full (" + UltraStyle.VALUE + apprenticeCap(mentor.m_20148_().toString()) + " " + UltraStyle.DANGER + "disciples). Buy Disciple capacity on Dojo > Upgrades for more room.";
        }
        bindMentor(mentor, apprentice);
        SparStore.get().invites.remove(player.m_20148_().toString());
        SparStore.get().markDirty();
        String mentoring = "You are now mentoring " + UltraStyle.VALUE + apprentice.m_7755_().getString()
                + " " + UltraStyle.DIM + "(" + mentorBond.apprenticeCount() + "/"
                + apprenticeCap(mentor.m_20148_().toString()) + ")";
        String mentored = "Your mentor is now " + UltraStyle.VALUE + mentor.m_7755_().getString();
        // The player who clicked already gets the return line on the menu. The other person does not.
        if (player == mentor) {
            bondNotice(apprentice, LmChat.ok("Mentor", mentored));
            return UltraStyle.GREEN + mentoring;
        }
        bondNotice(mentor, LmChat.ok("Mentor", mentoring));
        return UltraStyle.GREEN + mentored;
    }

    public static String mentorDecline(ServerPlayer player) {
        return mentorDecline(player, null);
    }

    public static String mentorDecline(ServerPlayer player, String fromArg) {
        SparStore.BondInvite invite = SparStore.get().invites.get(player.m_20148_().toString());
        if (invite == null) {
            return UltraStyle.DANGER + "No pending invite.";
        }
        if (fromArg != null && !fromArg.isBlank() && !matchesInviteFrom(invite, fromArg)) {
            return UltraStyle.DANGER + "That invite is not pending for you.";
        }
        SparStore.get().invites.remove(player.m_20148_().toString());
        MinecraftServer server = player.m_20194_();
        if (server != null) {
            try {
                ServerPlayer other = server.m_6846_().m_11259_(UUID.fromString(invite.fromUuid));
                if (other != null) {
                    bondNotice(other, LmChat.fail("Mentor", UltraStyle.VALUE + player.m_7755_().getString()
                            + " " + UltraStyle.DANGER + "denied your invite."));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        SparStore.get().markDirty();
        return UltraStyle.LABEL + "Invite denied.";
    }

    /** Cancel an outgoing invite you sent to {@code targetArg} (uuid: or name). */
    public static String mentorCancelInvite(ServerPlayer player, String targetArg) {
        if (player == null) {
            return UltraStyle.DANGER + "Players only.";
        }
        if (targetArg == null || targetArg.isBlank()) {
            return UltraStyle.DANGER + "Pick whose invite to cancel.";
        }
        expireInvites(System.currentTimeMillis());
        String me = player.m_20148_().toString();
        String targetKey = resolveInviteTargetKey(player, targetArg);
        if (targetKey == null) {
            return UltraStyle.DANGER + "No outgoing invite to that player.";
        }
        SparStore.BondInvite inv = SparStore.get().invites.get(targetKey);
        if (inv == null || inv.fromUuid == null || !me.equals(inv.fromUuid)) {
            return UltraStyle.DANGER + "No outgoing invite to that player.";
        }
        SparStore.get().invites.remove(targetKey);
        SparStore.get().markDirty();
        MinecraftServer server = player.m_20194_();
        if (server != null) {
            try {
                ServerPlayer other = server.m_6846_().m_11259_(UUID.fromString(targetKey));
                if (other != null) {
                    bondNotice(other, LmChat.info("Mentor", UltraStyle.VALUE + player.m_7755_().getString()
                            + " " + UltraStyle.LABEL + "cancelled their invite."));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return UltraStyle.LABEL + "Outgoing invite cancelled.";
    }

    /** Leave mentor bond or release apprentice, whichever applies. */
    public static String removeBond(ServerPlayer player) {
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        boolean hasMentor = bond.mentorUuid != null && !bond.mentorUuid.isBlank();
        boolean hasApprentice = bond.apprenticeCount() > 0;
        if (hasApprentice && !hasMentor) {
            return removeApprentice(player, null);
        }
        if (hasMentor && !hasApprentice) {
            return removeMentor(player);
        }
        if (hasMentor && hasApprentice) {
            return UltraStyle.YELLOW + "Leave your mentor, or release one of your apprentices?";
        }
        return UltraStyle.DANGER + "You have no mentor bond to remove.";
    }

    public static String removeMentor(ServerPlayer player) {
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        if (bond.mentorUuid == null || bond.mentorUuid.isBlank()) {
            return UltraStyle.DANGER + "You have no mentor.";
        }
        String mentorName = bond.mentorName;
        clearBond(player.m_20148_().toString(), bond.mentorUuid, true);
        return UltraStyle.LABEL + "Left mentor " + UltraStyle.VALUE + mentorName + UltraStyle.LABEL + ". 12-hour cooldown started.";
    }

    public static String removeApprentice(ServerPlayer player) {
        return removeApprentice(player, null);
    }

    /**
     * Release one apprentice. With no arg and a single apprentice, releases that one;
     * with multiple apprentices, {@code targetArg} (uuid: or name) is required.
     */
    public static String removeApprentice(ServerPlayer player, String targetArg) {
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        bond.normalizeApprentices();
        if (bond.apprenticeCount() <= 0) {
            return UltraStyle.DANGER + "You have no apprentice.";
        }
        String appUuid;
        String name;
        if (targetArg != null && !targetArg.isBlank()) {
            SparStore.ApprenticeRef match = findApprentice(bond, player, targetArg);
            if (match == null) {
                return UltraStyle.DANGER + "That player is not your apprentice.";
            }
            appUuid = match.uuid;
            name = match.name == null || match.name.isBlank() ? match.uuid : match.name;
        } else if (bond.apprenticeCount() == 1) {
            SparStore.ApprenticeRef only = bond.apprentices.get(0);
            appUuid = only.uuid;
            name = only.name == null || only.name.isBlank() ? only.uuid : only.name;
        } else {
            return UltraStyle.YELLOW + "Pick which apprentice to release (" + UltraStyle.VALUE
                    + bond.apprenticeNamesSummary()
                    + UltraStyle.YELLOW + ").\n" + UltraStyle.DIM + "In the menu: Masters & Disciples, then Release apprentice.";
        }
        clearBond(appUuid, player.m_20148_().toString(), true);
        return UltraStyle.LABEL + "Released apprentice " + UltraStyle.VALUE + name + UltraStyle.LABEL + ". 12-hour cooldown started.";
    }

    /** Encoded dojo roster for GUI: {@code uuid\tname}. */
    public static List<String> apprenticeCards(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        bond.normalizeApprentices();
        for (SparStore.ApprenticeRef r : bond.apprentices) {
            String uuid = r.uuid == null ? "" : r.uuid;
            String name = r.name == null || r.name.isBlank() ? uuid : r.name;
            name = name.replace('\t', ' ').replace('\n', ' ');
            out.add(uuid + "\t" + name);
        }
        return out;
    }

    /**
     * Membership dojo for GUI: mentor first, then every apprentice in that dojo.
     * Encoded as {@code role\tuuid\tname} where role is {@code mentor}, {@code you}, or {@code apprentice}.
     */
    public static List<String> membershipDojoCards(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        SparStore.MentorBond mine = SparStore.get().bond(player.m_20148_());
        if (mine.mentorUuid == null || mine.mentorUuid.isBlank()) {
            return out;
        }
        String mentorUuid = mine.mentorUuid.trim();
        String mentorName = mine.mentorName == null ? "" : mine.mentorName.trim();
        MinecraftServer server = player.m_20194_();
        if (mentorName.isBlank() && server != null) {
            try {
                ServerPlayer onlineMentor = server.m_6846_().m_11259_(UUID.fromString(mentorUuid));
                if (onlineMentor != null) {
                    mentorName = onlineMentor.m_7755_().getString();
                    mine.mentorName = mentorName;
                    SparStore.get().markDirty();
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (mentorName.isBlank()) {
            mentorName = "Mentor";
        }
        mentorName = mentorName.replace('\t', ' ').replace('\n', ' ');
        out.add("mentor\t" + mentorUuid + "\t" + mentorName);

        SparStore.MentorBond mentorBond = SparStore.get().bondsByPlayer.get(mentorUuid);
        String selfUuid = player.m_20148_().toString();
        boolean listedSelf = false;
        if (mentorBond != null) {
            mentorBond.normalizeApprentices();
            for (SparStore.ApprenticeRef r : mentorBond.apprentices) {
                String uuid = r.uuid == null ? "" : r.uuid;
                if (uuid.isBlank()) {
                    continue;
                }
                String name = r.name == null || r.name.isBlank() ? uuid : r.name;
                name = name.replace('\t', ' ').replace('\n', ' ');
                boolean you = selfUuid.equalsIgnoreCase(uuid);
                if (you) {
                    listedSelf = true;
                }
                out.add((you ? "you" : "apprentice") + "\t" + uuid + "\t" + name);
            }
        }
        if (!listedSelf) {
            String selfName = player.m_7755_().getString().replace('\t', ' ').replace('\n', ' ');
            out.add("you\t" + selfUuid + "\t" + selfName);
        }
        return out;
    }

    private static SparStore.ApprenticeRef findApprentice(
            SparStore.MentorBond bond, ServerPlayer mentor, String targetArg
    ) {
        if (bond == null || targetArg == null || targetArg.isBlank()) {
            return null;
        }
        bond.normalizeApprentices();
        String raw = targetArg.trim();
        String wantUuid = null;
        String wantName = null;
        if (raw.regionMatches(true, 0, "uuid:", 0, 5)) {
            wantUuid = raw.substring(5).trim();
        } else if (isUuidLiteral(raw)) {
            // The Release picker hands the bare uuid (cards are uuid\tname). A uuid-shaped
            // arg can never match the online-name lookup or the stored-name match below,
            // so treat it as the uuid key - same as the "uuid:"-prefixed path.
            wantUuid = raw;
        } else {
            wantName = raw;
            MinecraftServer server = mentor == null ? null : mentor.m_20194_();
            if (server != null) {
                ServerPlayer online = server.m_6846_().m_11255_(raw);
                if (online != null) {
                    wantUuid = online.m_20148_().toString();
                }
            }
        }
        for (SparStore.ApprenticeRef r : bond.apprentices) {
            if (wantUuid != null && wantUuid.equalsIgnoreCase(r.uuid)) {
                return r;
            }
            if (wantName != null && r.name != null && wantName.equalsIgnoreCase(r.name)) {
                return r;
            }
        }
        return null;
    }

    /**
     * True when {@code s} parses as a java UUID. GUI pickers emit the bare uuid from their
     * card payload, so a uuid-shaped target arg must key the lookup as a uuid, not a name.
     */
    private static boolean isUuidLiteral(String s) {
        if (s == null || s.isBlank()) {
            return false;
        }
        try {
            java.util.UUID.fromString(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isOnline(MinecraftServer server, String uuid) {
        if (server == null || uuid == null || uuid.isBlank()) {
            return false;
        }
        try {
            return server.m_6846_().m_11259_(UUID.fromString(uuid)) != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String resolveName(MinecraftServer server, String uuid, SparStore.BondInvite inv) {
        if (server != null && uuid != null && !uuid.isBlank()) {
            try {
                ServerPlayer online = server.m_6846_().m_11259_(UUID.fromString(uuid));
                if (online != null) {
                    return online.m_7755_().getString();
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return uuid == null || uuid.isBlank() ? "?" : uuid;
    }

    private static ServerPlayer resolveInviter(MinecraftServer server, SparStore.BondInvite invite) {
        if (server == null || invite == null || invite.fromUuid == null || invite.fromUuid.isBlank()) {
            return null;
        }
        try {
            return server.m_6846_().m_11259_(UUID.fromString(invite.fromUuid));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean matchesInviteFrom(SparStore.BondInvite invite, String fromArg) {
        if (invite == null || fromArg == null || fromArg.isBlank()) {
            return false;
        }
        String raw = fromArg.trim();
        if (raw.regionMatches(true, 0, "uuid:", 0, 5)) {
            return invite.fromUuid != null
                    && invite.fromUuid.equalsIgnoreCase(raw.substring(5).trim());
        }
        return invite.fromUuid != null && invite.fromUuid.equalsIgnoreCase(raw)
                || invite.fromName != null && invite.fromName.equalsIgnoreCase(raw);
    }

    private static String resolveInviteTargetKey(ServerPlayer player, String targetArg) {
        String raw = targetArg.trim();
        if (raw.regionMatches(true, 0, "uuid:", 0, 5)) {
            String id = raw.substring(5).trim();
            if (SparStore.get().invites.containsKey(id)) {
                return id;
            }
            return null;
        }
        if (SparStore.get().invites.containsKey(raw)) {
            return raw;
        }
        MinecraftServer server = player.m_20194_();
        if (server != null) {
            ServerPlayer online = server.m_6846_().m_11255_(raw);
            if (online != null) {
                String id = online.m_20148_().toString();
                if (SparStore.get().invites.containsKey(id)) {
                    return id;
                }
            }
        }
        return null;
    }

    public static String resetMentorCd(ServerPlayer admin, ServerPlayer target) {
        ServerPlayer t = target == null ? admin : target;
        SparStore.MentorBond bond = SparStore.get().bond(t.m_20148_());
        bond.mentorChangeReadyAt = 0L;
        bond.apprenticeChangeReadyAt = 0L;
        SparStore.get().markDirty();
        return UltraStyle.GREEN + "Cleared mentor/apprentice cooldowns for " + UltraStyle.VALUE + t.m_7755_().getString();
    }

    public static String bondStatus(ServerPlayer player) {
        SparStore.MentorBond bond = SparStore.get().bond(player.m_20148_());
        int n = bond.apprenticeCount();
        String apps = n <= 0 ? "none"
                : n + "/" + apprenticeCap(player.m_20148_().toString()) + " (" + bond.apprenticeNamesSummary() + ")";
        return UltraStyle.GOLD + "Mentor: " + UltraStyle.VALUE + blank(bond.mentorName, "none")
                + " " + UltraStyle.DIM + "| " + UltraStyle.GOLD + "Apprentices: " + UltraStyle.VALUE + apps;
    }

    private static void bindMentor(ServerPlayer mentor, ServerPlayer apprentice) {
        SparStore.MentorBond m = SparStore.get().bond(mentor.m_20148_());
        SparStore.MentorBond a = SparStore.get().bond(apprentice.m_20148_());
        m.addApprentice(apprentice.m_20148_().toString(), apprentice.m_7755_().getString());
        a.mentorUuid = mentor.m_20148_().toString();
        a.mentorName = mentor.m_7755_().getString();
        SparStore.get().markDirty();
        com.dbzlegacy.adaptivedifficulty.dojo.DojoService.onDiscipleJoined(mentor.m_20148_().toString(), apprentice.m_20148_().toString());
    }

    /**
     * 4.8.11 (C): {@link #bindMentor} by UUID, for an Ask to join request the master accepts while the asker is offline
     * (DojoJoinRequests). The same bond, the same records, the same dojo join.
     */
    public static void bindMentorByUuid(String mentorUuid, String mentorName, String apprenticeUuid, String apprenticeName) {
        SparStore.MentorBond m = SparStore.get().bond(java.util.UUID.fromString(mentorUuid));
        SparStore.MentorBond a = SparStore.get().bond(java.util.UUID.fromString(apprenticeUuid));
        m.addApprentice(apprenticeUuid, apprenticeName);
        a.mentorUuid = mentorUuid;
        a.mentorName = mentorName;
        SparStore.get().markDirty();
        com.dbzlegacy.adaptivedifficulty.dojo.DojoService.onDiscipleJoined(mentorUuid, apprenticeUuid);
    }

    private static void clearBond(String apprenticeUuid, String mentorUuid, boolean cooldown) {
        long ready = System.currentTimeMillis() + MENTOR_CHANGE_COOLDOWN_MS;
        SparStore.MentorBond a = SparStore.get().bondsByPlayer.get(apprenticeUuid);
        SparStore.MentorBond m = SparStore.get().bondsByPlayer.get(mentorUuid);
        if (a != null) {
            a.mentorUuid = "";
            a.mentorName = "";
            if (cooldown) {
                a.mentorChangeReadyAt = ready;
            }
        }
        com.dbzlegacy.adaptivedifficulty.dojo.DojoService.onDiscipleLeft(mentorUuid, apprenticeUuid);
        if (m != null) {
            m.normalizeApprentices();
            m.removeApprenticeUuid(apprenticeUuid);
            if (cooldown) {
                m.apprenticeChangeReadyAt = ready;
            }
        }
        SparStore.get().markDirty();
    }

    private static void expireInvites(long now) {
        Iterator<Map.Entry<String, SparStore.BondInvite>> it = SparStore.get().invites.entrySet().iterator();
        while (it.hasNext()) {
            SparStore.BondInvite inv = it.next().getValue();
            if (inv == null || now > inv.expiresAt) {
                it.remove();
            }
        }
    }

    private static String blank(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }
}
