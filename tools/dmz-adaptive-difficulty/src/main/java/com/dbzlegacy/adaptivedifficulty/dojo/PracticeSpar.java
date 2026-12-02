package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.progression.dummy.ShadowDummyLimiter;
import com.dbzlegacy.adaptivedifficulty.scaling.MobScaling;
import com.dbzlegacy.adaptivedifficulty.sparring.SparringSystem;
import com.dbzlegacy.adaptivedifficulty.util.DmzRewards;
import com.dbzlegacy.adaptivedifficulty.util.LmChat;
import com.dragonminez.common.init.MainEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 4.8.8 (A): a practice spar. One player fights a DMZ shadow dummy in their own dojo's ring, no second player and no
 * board post. The dummy copies the player's stats at the share they pick (25, 50, 75 or 100%, DMZ's
 * {@code copyStatsFromPlayerWithPercent}, the repeatable summon's share; the player keeps their full stats, the
 * summon's penalty is not applied).
 *
 * <p>The bout keeps the board bout's rules: the 15 s first-hit grace, the 6 s exchange and movement grace and the 4 s
 * distance grace ({@link SparringSystem#activityFailure}, {@link SparringSystem#graceMsFor}); a lethal blow on the
 * player is a KO (the shadow wins), leaving the dojo is a ring-out, stepping past the ring's edge puts the fighter back,
 * the 5-minute clock is a timeout (more damage wins), and running out of grace ends it as a timeout draw, as a board
 * bout's session does. 4.8.9: the shadow can't die. A hit that would kill it heals it to full and the bout goes on, so a
 * counted practice normally ends on the clock. Its target is locked on its player ({@link #lockedTarget}). It counts
 * by {@link BoardSpar#countedRule}, the board's own rule: a counted practice bout adds one to the player's friendly
 * spar count (the ranked gate), nothing else.
 *
 * <p>The dummy side has a damage total only: no dojo record, no TP, no Potential Unlock points, no mentor TP, no weekly
 * spar win, no host points. The practice runs outside the spar session machinery, so none of the session's payouts
 * can fire. The dummy despawns on every end (and a stray one tagged {@link #TAG} is dropped when it loads).
 */
public final class PracticeSpar {
    private PracticeSpar() {}

    /** The shares the strength picker offers, in order. */
    public static final int[] SHARES = {25, 50, 75, 100};
    public static final int DEFAULT_SHARE = 100;
    public static final String ACT_SHARE = "practice_share";
    public static final String ACT_START = "practice_start";
    public static final String ACT_FORFEIT = "practice_forfeit";
    /** Persistent-data tag on a practice dummy (a stray one left by a crash is dropped on load). */
    public static final String TAG = "lm_practice_dummy";
    public static final String TAG_OWNER = "lm_practice_owner";
    /** DMZ's share copy on ShadowDummyEntity (the repeatable summon's). */
    static final String COPY_STATS = "copyStatsFromPlayerWithPercent";

    /** A running practice bout. Fields are read by the menus and the test rig. */
    public static final class Practice {
        public UUID player;
        public String name;
        public UUID dummy;
        /** The shadow itself (looked up by reference: a fresh entity is not always visible by UUID yet). */
        public transient net.minecraft.world.entity.Mob dummyRef;
        public String host;
        public int arena;
        public int share;
        public long startAt;
        public double cx;
        public double cz;
        /** Damage the player dealt the dummy, and the dummy dealt the player (HP actually taken). */
        public volatile double playerDmg;
        public volatile double dummyDmg;
        public volatile long playerHitAt;
        public volatile long dummyHitAt;
        public volatile boolean playerHitKi;
        public volatile boolean dummyHitKi;
        public long moveAt;
        public double lastX;
        public double lastZ;
        public long graceUntil;
        public String graceReason = "";
        /** The dummy's stats as spawned (max HP, melee damage, battle power), for the result and the rig. */
        public double dummyMaxHp;
        public double dummyMelee;
        public int dummyBp;
        volatile boolean settled;
    }

    /** What a finished practice bout left: the result page lines and the numbers the rig reads. */
    public record Result(String how, boolean won, boolean draw, boolean counted, long durMs, double playerDmg,
            double dummyDmg, int share, int unrankedBefore, int unrankedAfter, List<String> lines) {}

    /** What a practice bout's end writes: only the player's friendly spar count, and only when it counted. */
    public record Settlement(boolean counted, int unrankedAfter, long tp, boolean potentialPoints, boolean sparWin,
            boolean dojoPoints) {}

    static final Map<UUID, Integer> SHARE = new ConcurrentHashMap<>();
    static final Map<UUID, Practice> ACTIVE = new ConcurrentHashMap<>();
    static final Map<UUID, UUID> BY_DUMMY = new ConcurrentHashMap<>();
    static final Map<UUID, Result> RESULTS = new ConcurrentHashMap<>();
    private static int seq;

    // ------------------------------------------------------------------ queries

    public static int share(UUID id) {
        return id == null ? DEFAULT_SHARE : SHARE.getOrDefault(id, DEFAULT_SHARE);
    }

    public static boolean validShare(int pct) {
        for (int s : SHARES) {
            if (s == pct) {
                return true;
            }
        }
        return false;
    }

    public static boolean active(UUID id) {
        return id != null && ACTIVE.containsKey(id);
    }

    public static Practice practice(UUID id) {
        return id == null ? null : ACTIVE.get(id);
    }

    public static Result result(UUID id) {
        return id == null ? null : RESULTS.get(id);
    }

    /** The player a practice dummy fights, or null when {@code e} is not a live practice dummy. */
    public static UUID ownerOf(Entity e) {
        return e == null ? null : BY_DUMMY.get(e.m_20148_());
    }

    public static boolean isPracticeDummy(Entity e) {
        return ownerOf(e) != null;
    }

    /** True when {@code dummy} is the practice dummy fighting {@code player}. */
    public static boolean isPair(Entity player, Entity dummy) {
        UUID owner = ownerOf(dummy);
        return owner != null && player != null && owner.equals(player.m_20148_());
    }

    /** Marks the rings of {@code host} that practice spars hold ({@link BoardSpar#freeArena}). */
    static void markArenas(String host, boolean[] used) {
        for (Practice p : ACTIVE.values()) {
            if (p.host.equals(host) && p.arena >= 0 && p.arena < used.length) {
                used[p.arena] = true;
            }
        }
    }

    /** "Friendly spars: 1 of 3 for ranked", or the count once ranked is open (Sparring Home, the practice page). */
    public static String gateLine(UUID id) {
        int n = BoardSpar.unranked(id);
        return BoardSpar.rankedUnlocked(id)
                ? UltraStyle.labelValue("Friendly spars", n + " - ranked is open")
                : UltraStyle.labelValue("Friendly spars", n + " of " + DojoCatalog.RANKED_GATE + " for ranked");
    }

    // ------------------------------------------------------------------ the rule

    /**
     * 4.8.9: what a hit between a practice player and their shadow does. {@code taken} is the HP it counts for the
     * hitter's side, {@code apply} the amount that lands, {@code healTo} the HP the victim is set to first (or -1), and
     * {@code ends} whether the bout ends on it (then {@code outcome} says who won).
     */
    public record Hit(float taken, float apply, float healTo, boolean ends, int outcome) {}

    /**
     * The hit rule. A hit that doesn't kill lands as it is. A lethal hit on the shadow counts its HP for the player,
     * then heals the shadow to full; the bout goes on. A lethal hit on the player leaves them 1 HP and is a KO: the
     * shadow wins.
     */
    public static Hit hitRule(boolean onShadow, float amount, float hp, float maxHp) {
        float taken = Math.min(amount, Math.max(0.0f, hp));
        if (amount < hp) {
            return new Hit(taken, amount, -1.0f, false, DRAW);
        }
        if (onShadow) {
            return new Hit(taken, 0.0f, Math.max(1.0f, maxHp), false, DRAW);
        }
        return new Hit(taken, Math.max(0.0f, hp - 1.0f), -1.0f, true, SHADOW);
    }

    /**
     * The settlement rule: the board's counted rule, and a counted bout adds one friendly spar. Nothing else: no TP,
     * no PU points, no weekly spar win, no dojo points.
     */
    public static Settlement settleRule(String how, long dur, double playerDmg, double dummyDmg, int unrankedBefore) {
        boolean counted = BoardSpar.countedRule(how, dur, playerDmg, dummyDmg);
        return new Settlement(counted, unrankedBefore + (counted ? 1 : 0), 0L, false, false, false);
    }

    // ------------------------------------------------------------------ menu actions

    /** A practice button. Returns the menu line, or null when {@code action} is not a practice action. */
    public static String apply(ServerPlayer p, String action, String arg) {
        if (p == null || action == null) {
            return null;
        }
        switch (action) {
            case ACT_SHARE -> {
                int pct;
                try {
                    pct = Integer.parseInt(arg == null ? "" : arg.trim());
                } catch (NumberFormatException e) {
                    pct = -1;
                }
                if (!validShare(pct)) {
                    return "Pick 25, 50, 75 or 100% from the row of buttons.";
                }
                SHARE.put(p.m_20148_(), pct);
                return "Your shadow will fight at " + pct + "% of your strength.";
            }
            case ACT_START -> {
                return start(p);
            }
            case ACT_FORFEIT -> {
                Practice pr = ACTIVE.get(p.m_20148_());
                if (pr == null) {
                    return "You're not in a practice spar.";
                }
                end(pr, SHADOW, "FORFEIT");
                return "You stopped the practice spar. It didn't count.";
            }
            default -> {
                return null;
            }
        }
    }

    /** Start a practice bout: the player into a free ring of their dojo, the dummy across from them. */
    public static String start(ServerPlayer p) {
        UUID id = p.m_20148_();
        if (!DifficultyConfig.get().enableSparringSystem) {
            return "Sparring is turned off on this server.";
        }
        if (!ShadowDummyLimiter.shadowAvailable()) {
            return "Practice spars need DragonMineZ's shadow dummy, and this server doesn't have it.";
        }
        Dojo host = DojoService.dojoOf(p);
        if (host == null) {
            return "Join a dojo first. Practice spars happen in your dojo's ring.";
        }
        if (ACTIVE.containsKey(id) || BoardSpar.inBout(id) || DojoWar.fighting(id) || SparringSystem.isSparring(id)) {
            return "You're already in a fight.";
        }
        MinecraftServer server = p.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            return DojoWorld.NOT_LOADED;
        }
        DojoWorld.ensureBuilt(server, host);
        if (!DojoWorld.ready(host)) {
            return host.name + "'s hall is being built. Try again in a few seconds.";
        }
        int arena = BoardSpar.freeArena(host);
        if (arena < 0) {
            return host.name + "'s rings are all busy. Try again in a few minutes.";
        }
        int share = share(id);
        double[] c = DojoWorld.ringCenter(host, arena);
        Practice pr = new Practice();
        pr.player = id;
        pr.name = p.m_7755_().getString();
        pr.host = host.masterUuid;
        pr.arena = arena;
        pr.share = share;
        pr.cx = c[0];
        pr.cz = c[1];
        // The ring is held from here, so a board accept can't take it while the dummy spawns.
        ACTIVE.put(id, pr);
        // A post left up would let someone accept while you practise: it comes down.
        boolean hadPost = BoardSpar.staffRemovePost(id);
        DojoWorld.rememberSpot(p, "practice");
        DojoWorld.SPECTATING.remove(id);
        DojoWorld.teleport(p, level, pr.cx - 6, DojoWorld.FLOOR_Y + 1, pr.cz, -90.0f);
        net.minecraft.world.entity.Mob dummy = spawnDummy(p, level, pr);
        if (dummy == null) {
            ACTIVE.remove(id);
            DojoWorld.returnPlayer(p);
            return "Your shadow couldn't appear in the ring. Try again in a moment.";
        }
        long now = System.currentTimeMillis();
        pr.startAt = now;
        pr.moveAt = now;
        pr.lastX = p.m_20185_();
        pr.lastZ = p.m_20189_();
        pr.dummy = dummy.m_20148_();
        pr.dummyRef = dummy;
        BY_DUMMY.put(pr.dummy, id);
        DojoRoomEffects.boutStarted(p);
        AdaptiveDifficultyMod.LOGGER.info("[{}] practice spar {} vs shadow {}% in {} ring {} (dummy hp {} melee {} bp {})",
                AdaptiveDifficultyMod.MOD_ID, pr.name, share, host.name, arena + 1, (int) pr.dummyMaxHp,
                (int) pr.dummyMelee, pr.dummyBp);
        return "Practice spar against your shadow at " + share + "% in " + host.name + ", ring " + (arena + 1) + "."
                + (hadPost ? " Your board post came down." : "") + " Your shadow won't go down. Spar it until the"
                + " 5-minute clock runs out.";
    }

    /**
     * DMZ's shadow dummy, worked with as a plain Mob: its class extends GeckoLib types LM does not compile against, so
     * the stat copy ({@code copyStatsFromPlayerWithPercent}, the repeatable summon's share) is called reflectively.
     */
    private static net.minecraft.world.entity.Mob spawnDummy(ServerPlayer p, ServerLevel level, Practice pr) {
        try {
            Object typeObj = ((net.minecraftforge.registries.RegistryObject<?>) MainEntities.SHADOW_DUMMY).get();
            Entity e = ((net.minecraft.world.entity.EntityType<?>) typeObj).m_20615_(level);
            if (!(e instanceof net.minecraft.world.entity.Mob dummy)) {
                if (e != null) {
                    e.m_146870_();
                }
                return null;
            }
            dummy.m_7678_(pr.cx + 6, DojoWorld.FLOOR_Y + 1, pr.cz, 90.0f, 0.0f);
            dummy.getClass().getMethod(COPY_STATS, ServerPlayer.class, int.class).invoke(dummy, p, pr.share);
            scaleBeyondDmzClamp(dummy, pr.share);
            CompoundTag tag = com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.get(dummy);
            tag.m_128379_(TAG, true);
            tag.m_128359_(TAG_OWNER, p.m_20148_().toString());
            tag.m_128379_(MobScaling.TAG_EXEMPT, true);
            dummy.m_21530_();
            // Registered before it joins, so the join hook knows it is a live practice dummy.
            BY_DUMMY.put(dummy.m_20148_(), p.m_20148_());
            if (!level.m_7967_(dummy)) {
                BY_DUMMY.remove(dummy.m_20148_());
                dummy.m_146870_();
                return null;
            }
            dummy.m_6710_(p);
            pr.dummyMaxHp = dummy.m_21233_();
            try {
                pr.dummyMelee = dummy.m_21133_(Attributes.f_22281_);
            } catch (Throwable ignored) {
                pr.dummyMelee = 0;
            }
            try {
                pr.dummyBp = ((Object) dummy) instanceof com.dragonminez.common.init.entities.IBattlePower bp
                        ? bp.getBattlePower() : 0;
            } catch (Throwable ignored) {
                pr.dummyBp = 0;
            }
            return dummy;
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] practice dummy spawn failed for {}: {}", AdaptiveDifficultyMod.MOD_ID,
                    p.m_7755_().getString(), t.toString());
            return null;
        }
    }

    /** DMZ's share copy clamps the share to 25-75%; this lifts a share outside that range to the share asked for. */
    static double clampFactor(int share) {
        int dmz = Math.max(25, Math.min(75, share));
        return share / (double) dmz;
    }

    /**
     * After DMZ's copy at its clamped share, scale the shadow's max HP, health, melee damage, battle power and ki blast
     * damage by the rest of the share (100% is DMZ's 75% copy times 4/3), so the pick is what the shadow gets.
     */
    private static void scaleBeyondDmzClamp(net.minecraft.world.entity.Mob dummy, int share) {
        double f = clampFactor(share);
        if (Math.abs(f - 1.0) < 1e-6) {
            return;
        }
        try {
            var hp = dummy.m_21051_(Attributes.f_22276_);
            if (hp != null) {
                hp.m_22100_(hp.m_22115_() * f);
                dummy.m_21153_(dummy.m_21233_());
            }
            var melee = dummy.m_21051_(Attributes.f_22281_);
            if (melee != null) {
                melee.m_22100_(melee.m_22115_() * f);
            }
            if (((Object) dummy) instanceof com.dragonminez.common.init.entities.IBattlePower bp) {
                bp.setBattlePower((int) Math.round(bp.getBattlePower() * f));
            }
            java.lang.reflect.Method get = dummy.getClass().getMethod("getKiBlastDamage");
            java.lang.reflect.Method set = dummy.getClass().getMethod("setKiBlastDamage", float.class);
            set.invoke(dummy, (float) (((Number) get.invoke(dummy)).doubleValue() * f));
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] practice shadow scale to {}%: {}", AdaptiveDifficultyMod.MOD_ID, share,
                    t.toString());
        }
    }

    // ------------------------------------------------------------------ damage

    /**
     * Every damage event (LivingDamageEvent, final amount): a hit between a practice player and their dummy is counted
     * for its side. A lethal hit on the dummy heals it to full and the bout goes on; a lethal hit on the player is cut
     * to leave 1 HP and ends the bout as a KO ({@link #hitRule}). Returns the amount to apply.
     */
    public static float onDamage(LivingEntity victim, DamageSource source, float amount) {
        if (victim == null || source == null || !(amount > 0.0f) || ACTIVE.isEmpty()) {
            return amount;
        }
        Entity causing = attackerOf(source);
        Practice pr;
        boolean playerHit;
        if (victim instanceof ServerPlayer sp && isPair(sp, causing)) {
            pr = ACTIVE.get(sp.m_20148_());
            playerHit = false;
        } else if (causing instanceof ServerPlayer sp && isPair(sp, victim)) {
            pr = ACTIVE.get(sp.m_20148_());
            playerHit = true;
        } else {
            return amount;
        }
        if (pr == null || pr.settled) {
            return amount;
        }
        float hp = victim.m_21223_();
        Hit hit = hitRule(playerHit, amount, hp, victim.m_21233_());
        float taken = hit.taken();
        long now = System.currentTimeMillis();
        boolean ki = DmzRewards.isKiDamage(source);
        if (playerHit) {
            pr.playerDmg += taken;
            pr.playerHitAt = now;
            pr.playerHitKi = ki;
        } else {
            pr.dummyDmg += taken;
            pr.dummyHitAt = now;
            pr.dummyHitKi = ki;
        }
        if (hit.healTo() > 0.0f) {
            // 4.8.9: the shadow can't die; a lethal hit heals it to full and the spar goes on.
            victim.m_21153_(hit.healTo());
        }
        if (hit.ends()) {
            queueEnd(pr, hit.outcome(), "KO");
        }
        return hit.apply();
    }

    /**
     * The entity behind a hit: the source's causing entity, or for a projectile with none, the projectile's owner (a
     * ki blast the dummy fired).
     */
    public static Entity attackerOf(DamageSource source) {
        if (source == null) {
            return null;
        }
        Entity causing = source.m_7639_();
        if (causing != null) {
            return causing;
        }
        Entity direct = source.m_7640_();
        if (direct instanceof net.minecraft.world.entity.projectile.Projectile proj && proj.m_19749_() != null) {
            return proj.m_19749_();
        }
        return direct;
    }

    /**
     * Backstop at LivingDeathEvent. A practice dummy that would die by any path is healed to full and the bout goes on
     * (4.8.9: the shadow can't die). A practice player killed by their dummy is held at 1 HP and the bout ends as a KO,
     * the shadow's win. True means the caller cancels the death (no kill reward, no death penalty).
     */
    public static boolean catchDeath(LivingEntity dead, DamageSource source) {
        if (dead == null || ACTIVE.isEmpty()) {
            return false;
        }
        if (isPracticeDummy(dead)) {
            Practice pr = ACTIVE.get(ownerOf(dead));
            if (pr == null) {
                return false;
            }
            // 4.8.9: no end and no KO; the spar continues with the shadow at full HP.
            dead.m_21153_(Math.max(1.0f, dead.m_21233_()));
            return true;
        }
        Entity causing = attackerOf(source);
        Practice pr = dead instanceof ServerPlayer sp && isPair(sp, causing) ? ACTIVE.get(sp.m_20148_()) : null;
        if (pr == null) {
            return false;
        }
        dead.m_21153_(1.0f);
        if (!pr.settled) {
            queueEnd(pr, SHADOW, "KO");
        }
        return true;
    }

    /**
     * 4.8.9: the target a practice dummy must have: its own player while they are online, alive and in the same
     * level, otherwise nobody. Null with {@code locked[0] == false} means {@code mob} is not a live practice dummy.
     */
    public static LivingEntity lockedTarget(Entity mob, boolean[] locked) {
        UUID owner = ownerOf(mob);
        locked[0] = owner != null && ACTIVE.containsKey(owner);
        if (!locked[0]) {
            return null;
        }
        MinecraftServer server = mob.m_20194_();
        ServerPlayer p = server == null ? null : server.m_6846_().m_11259_(owner);
        return p != null && p.m_6084_() && !p.m_5833_() && p.m_9236_() == mob.m_9236_() ? p : null;
    }

    /** True when {@code target} is a target the practice dummy {@code mob} may have (its player or nobody). */
    public static boolean targetAllowed(Entity mob, LivingEntity target) {
        boolean[] locked = {false};
        LivingEntity want = lockedTarget(mob, locked);
        return !locked[0] || target == null || target == want;
    }

    /**
     * True when this attack must not land: a practice player and anyone but their dummy, or a practice dummy and
     * anyone but its player (bystanders, other mobs, its own splash).
     */
    public static boolean blocks(LivingEntity victim, Entity attacker) {
        if (ACTIVE.isEmpty() || victim == null) {
            return false;
        }
        if (isPracticeDummy(victim)) {
            return !isPair(attacker, victim);
        }
        if (isPracticeDummy(attacker)) {
            return !isPair(victim, attacker);
        }
        if (victim instanceof ServerPlayer v && active(v.m_20148_()) && attacker instanceof ServerPlayer) {
            return true;
        }
        return attacker instanceof ServerPlayer a && active(a.m_20148_()) && victim instanceof ServerPlayer;
    }

    /** True when a ki hit on {@code victim} comes from their own practice dummy (the dojo world's ki rule allows it). */
    public static boolean dummyKi(LivingEntity victim, Entity causing) {
        return victim instanceof ServerPlayer v && isPair(v, causing);
    }

    private static void queueEnd(Practice pr, int outcome, String how) {
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            end(pr, outcome, how);
            return;
        }
        server.m_6937_(new net.minecraft.server.TickTask(server.m_129921_(), () -> end(pr, outcome, how)));
    }

    // ------------------------------------------------------------------ the pulse

    /** Every 5 ticks: the ring, the dummy's target, the activity graces and the clock. */
    public static void pulse(MinecraftServer server) {
        if (server == null || ACTIVE.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        ServerLevel level = DojoWorld.level(server);
        for (Practice pr : new ArrayList<>(ACTIVE.values())) {
            if (pr.settled || pr.dummy == null) {
                continue;
            }
            ServerPlayer p = server.m_6846_().m_11259_(pr.player);
            if (p == null) {
                end(pr, DRAW, "DISCONNECT");
                continue;
            }
            LivingEntity dummy = pr.dummyRef;
            if (dummy == null || dummy.m_213877_() || !dummy.m_6084_()) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] practice shadow for {} is gone (removed={} reason={} alive={})",
                        AdaptiveDifficultyMod.MOD_ID, pr.name, dummy == null ? "null" : dummy.m_213877_(),
                        dummy == null ? "" : dummy.m_146911_(), dummy != null && dummy.m_6084_());
                end(pr, DRAW, "GONE");
                continue;
            }
            Dojo host = DojoService.byMaster(pr.host);
            boolean gone = !DojoWorld.inDojoWorld(p) || p.m_20186_() < DojoWorld.FLOOR_Y - 10
                    || host == null || DojoWorld.plotIndexAt(p.m_20183_()) != host.plot;
            if (gone) {
                end(pr, SHADOW, "RING_OUT");
                continue;
            }
            if (Math.abs(p.m_20185_() - pr.cx) > DojoWorld.RING_OUT_HALF
                    || Math.abs(p.m_20189_() - pr.cz) > DojoWorld.RING_OUT_HALF) {
                DojoWorld.teleport(p, level, pr.cx, DojoWorld.FLOOR_Y + 1, pr.cz, p.m_146908_());
                DmzRewards.msg(p, LmChat.info("Spar", BoardSpar.KEEP_IN));
            }
            if (Math.abs(dummy.m_20185_() - pr.cx) > DojoWorld.RING_OUT_HALF
                    || Math.abs(dummy.m_20189_() - pr.cz) > DojoWorld.RING_OUT_HALF
                    || dummy.m_20186_() < DojoWorld.FLOOR_Y - 2) {
                dummy.m_6021_(pr.cx, DojoWorld.FLOOR_Y + 1, pr.cz);
            }
            if (dummy instanceof net.minecraft.world.entity.Mob mob) {
                if (mob.m_5448_() != p) {
                    mob.m_6710_(p);
                }
                // 4.8.9: no revenge memory of anyone else (it would pull the target off its player).
                LivingEntity last = mob.m_21188_();
                if (last != null && last != p) {
                    mob.m_6703_(null);
                }
            }
            double dx = p.m_20185_() - pr.lastX;
            double dz = p.m_20189_() - pr.lastZ;
            if (dx * dx + dz * dz >= SparringSystem.MIN_MOVEMENT_DISTANCE * SparringSystem.MIN_MOVEMENT_DISTANCE) {
                pr.moveAt = now;
                pr.lastX = p.m_20185_();
                pr.lastZ = p.m_20189_();
            }
            if (activity(pr, p, dummy, now)) {
                continue;
            }
            if (now - pr.startAt >= DojoCatalog.BOUT_TIMEOUT_MS) {
                double a = pr.playerDmg;
                double b = pr.dummyDmg;
                end(pr, a > b ? PLAYER : a < b ? SHADOW : DRAW, "TIMEOUT");
            }
        }
    }

    /** The activity graces; true when the bout ended (out of grace: a timeout draw, as a board bout's session ends). */
    private static boolean activity(Practice pr, ServerPlayer p, LivingEntity dummy, long now) {
        boolean apart = p.m_9236_() != dummy.m_9236_() || p.m_20270_(dummy) > SparringSystem.MAX_SPAR_DISTANCE;
        boolean hitA = !apart && pr.playerHitAt > 0L && now - pr.playerHitAt <= window(pr.playerHitKi);
        boolean hitB = !apart && pr.dummyHitAt > 0L && now - pr.dummyHitAt <= window(pr.dummyHitKi);
        boolean moved = now - pr.moveAt <= SparringSystem.movementWindowMs();
        // The dummy always counts as moving; only the player's movement is checked.
        String failure = SparringSystem.activityFailure(apart, false, hitA, hitB, moved, true, false);
        if (failure.isEmpty()) {
            pr.graceUntil = 0L;
            pr.graceReason = "";
            return false;
        }
        boolean firstHit = pr.playerHitAt >= pr.startAt || pr.dummyHitAt >= pr.startAt;
        long graceMs = SparringSystem.graceMsFor(failure, firstHit, SparringSystem.DISTANCE_GRACE_PERIOD_MS,
                SparringSystem.firstHitGraceMs(), SparringSystem.sessionGraceMs());
        if (pr.graceUntil <= 0L || !failure.equals(pr.graceReason)) {
            pr.graceUntil = now + graceMs;
            pr.graceReason = failure;
            long left = Math.max(1L, (graceMs + 999L) / 1000L);
            DmzRewards.msg(p, LmChat.note("Spar", UltraStyle.YELLOW + "Recover within " + left + "s " + UltraStyle.DIM
                    + "- " + failure));
        } else if (pr.graceUntil > now + graceMs) {
            pr.graceUntil = now + graceMs;
        }
        if (now >= pr.graceUntil) {
            end(pr, DRAW, "TIMEOUT");
            return true;
        }
        return false;
    }

    private static long window(boolean ki) {
        return ki ? SparringSystem.kiHitWindowMs() : SparringSystem.meleeHitWindowMs();
    }

    // ------------------------------------------------------------------ ending

    /** Outcomes: the player won, the shadow won, or nobody (a draw, a disconnect, a vanished shadow). */
    public static final int PLAYER = 1;
    public static final int SHADOW = -1;
    public static final int DRAW = 0;

    /**
     * End a practice bout (any end): settle the player's side, despawn the dummy, send the player back to where they
     * stood, healed, with the result page. Runs once.
     */
    static void end(Practice pr, int outcome, String how) {
        synchronized (PracticeSpar.class) {
            if (pr == null || pr.settled) {
                return;
            }
            pr.settled = true;
        }
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        try {
            settle(pr, how, outcome);
        } finally {
            despawn(server, pr);
            ACTIVE.remove(pr.player, pr);
        }
        ServerPlayer p = server == null ? null : server.m_6846_().m_11259_(pr.player);
        if (p == null || "DISCONNECT".equals(how)) {
            // Offline: the dojo login check sends them back to their spot.
            return;
        }
        DojoWorld.returnPlayer(p);
        try {
            p.m_21153_(p.m_21233_());
        } catch (Throwable ignored) {
        }
        try {
            com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui.open(p, "spar",
                    com.dbzlegacy.adaptivedifficulty.gui.ultra.PracticeSparScreen.PAGE_RESULT);
        } catch (Throwable ignored) {
        }
    }

    /** The player's side only: their friendly spar count when it counted, and the result lines. */
    private static void settle(Practice pr, String how, int outcome) {
        long dur = Math.max(0L, System.currentTimeMillis() - pr.startAt);
        DojoStore store = DojoStore.get();
        DojoStore.PlayerRecord rec = store.player(pr.player.toString(), pr.name);
        int before = rec.unrankedSpars;
        Settlement s = settleRule(how, dur, pr.playerDmg, pr.dummyDmg, before);
        if (s.counted()) {
            rec.unrankedSpars = s.unrankedAfter();
            store.markDirty();
        }
        boolean draw = outcome == DRAW;
        boolean won = outcome == PLAYER;
        List<String> lines = new ArrayList<>();
        String verdict = draw ? "Draw" : won ? "You won" : "Your shadow won";
        lines.add(UltraStyle.header(verdict + " - " + howText(how)));
        lines.add(UltraStyle.labelValue("Opponent", "your shadow at " + pr.share + "%"));
        lines.add(UltraStyle.labelValue("Fight time", (dur / 1000L) + "s"));
        lines.add(UltraStyle.labelValue("Damage", "you " + (long) pr.playerDmg + ", shadow " + (long) pr.dummyDmg));
        if (s.counted()) {
            lines.add(UltraStyle.GREEN + "Counted toward ranked, like a friendly spar.");
        } else {
            lines.add(UltraStyle.LABEL + ("FORFEIT".equals(how) ? "Didn't count: you stopped the practice."
                    : "DISCONNECT".equals(how) ? "Didn't count: you left the game."
                    : "GONE".equals(how) ? "Didn't count: your shadow vanished from the ring."
                    : "Didn't count: a spar counts after 1 minute with both sides landing hits."));
        }
        lines.add(UltraStyle.LABEL + "Practice pays no TP and trains no Potential Unlock.");
        if (!BoardSpar.rankedUnlocked(pr.player)) {
            lines.add(UltraStyle.labelValue("Friendly spars", s.unrankedAfter() + " of " + DojoCatalog.RANKED_GATE
                    + " for ranked"));
        }
        RESULTS.put(pr.player, new Result(how, won, draw, s.counted(), dur, pr.playerDmg, pr.dummyDmg, pr.share, before,
                s.unrankedAfter(), lines));
        AdaptiveDifficultyMod.LOGGER.info("[{}] practice spar {} vs shadow {}% -> {} by {} counted={} dmg {}/{} spars {}->{}",
                AdaptiveDifficultyMod.MOD_ID, pr.name, pr.share, draw ? "draw" : won ? pr.name : "shadow", how,
                s.counted(), (long) pr.playerDmg, (long) pr.dummyDmg, before, s.unrankedAfter());
    }

    static String howText(String how) {
        return "GONE".equals(how) ? "shadow vanished" : BoardSpar.howText(how);
    }

    private static void despawn(MinecraftServer server, Practice pr) {
        if (pr.dummy == null) {
            return;
        }
        BY_DUMMY.remove(pr.dummy);
        ServerLevel level = server == null ? null : DojoWorld.level(server);
        Entity e = pr.dummyRef != null ? pr.dummyRef : level == null ? null : level.m_8791_(pr.dummy);
        if (e != null) {
            e.m_146870_();
        }
    }

    /** Logout: a practice bout ends as a disconnect (no count). */
    public static void onLogout(ServerPlayer p) {
        Practice pr = p == null ? null : ACTIVE.get(p.m_20148_());
        if (pr != null) {
            end(pr, DRAW, "DISCONNECT");
        }
    }

    /** Server stop: every practice bout ends (no count) and its dummy goes. */
    public static void onServerStopping() {
        for (Practice pr : new ArrayList<>(ACTIVE.values())) {
            try {
                end(pr, DRAW, "DISCONNECT");
            } catch (Throwable ignored) {
            }
        }
    }

    /** Entity join: a practice dummy no running bout owns (left by a crash) is dropped. True to cancel the join. */
    public static boolean rejectStray(Entity e) {
        if (!(e instanceof LivingEntity)) {
            return false;
        }
        try {
            return com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.flag(e, TAG)
                    && !BY_DUMMY.containsKey(e.m_20148_());
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ self-test

    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (SHARES.length != 4 || SHARES[0] != 25 || SHARES[1] != 50 || SHARES[2] != 75 || SHARES[3] != 100
                || DEFAULT_SHARE != 100 || validShare(0) || validShare(60) || !validShare(25) || !validShare(100)) {
            bad.add("practice spar: the strength picker offers exactly 25, 50, 75 and 100% (100 by default)");
        }
        long min = DojoCatalog.MIN_FIGHT_MS;
        double dmg = DojoCatalog.MIN_FIGHT_DAMAGE;
        if (Math.abs(clampFactor(100) - 4.0 / 3.0) > 1e-9 || clampFactor(75) != 1.0 || clampFactor(50) != 1.0
                || clampFactor(25) != 1.0) {
            bad.add("practice spar: 100% lifts DMZ's 75% share cap by 4/3; 25, 50 and 75% are DMZ's own copy");
        }
        Settlement ko = settleRule("KO", min, dmg, dmg, 1);
        Settlement timeout = settleRule("TIMEOUT", min + 1000L, dmg * 5, dmg, 2);
        Settlement ringOut = settleRule("RING_OUT", min, dmg, dmg, 0);
        if (!ko.counted() || ko.unrankedAfter() != 2 || !timeout.counted() || timeout.unrankedAfter() != 3
                || !ringOut.counted() || ringOut.unrankedAfter() != 1) {
            bad.add("practice spar: a counted bout (KO, ring-out or timeout, 1 minute, damage both ways) adds one spar");
        }
        Settlement[] not = {settleRule("KO", min - 1L, dmg, dmg, 1), settleRule("KO", min, dmg, dmg - 0.5, 1),
                settleRule("KO", min, 0, dmg, 1), settleRule("FORFEIT", min * 3, dmg, dmg, 1),
                settleRule("DISCONNECT", min * 3, dmg, dmg, 1), settleRule("GONE", min * 3, dmg, dmg, 1)};
        for (Settlement s : not) {
            if (s.counted() || s.unrankedAfter() != 1) {
                bad.add("practice spar: a bout too short, without damage both ways, a stop, a disconnect or a vanished"
                        + " shadow adds nothing");
                break;
            }
        }
        for (Settlement s : new Settlement[] {ko, timeout, ringOut, not[0]}) {
            if (s.tp() != 0L || s.potentialPoints() || s.sparWin() || s.dojoPoints()) {
                bad.add("practice spar: no TP, no PU points, no weekly spar win and no dojo points, counted or not");
                break;
            }
        }
        if (BoardSpar.countedRule("KO", min, dmg, dmg) != ko.counted()
                || BoardSpar.countedRule("FORFEIT", min * 3, dmg, dmg)) {
            bad.add("practice spar: counts by the board bout's own rule");
        }
        // 4.8.9: a lethal hit on the shadow heals it to full and the bout goes on.
        Hit onShadow = hitRule(true, 1.0e9f, 40.0f, 200.0f);
        Hit plain = hitRule(true, 15.0f, 40.0f, 200.0f);
        if (onShadow.ends() || onShadow.healTo() != 200.0f || onShadow.apply() != 0.0f || onShadow.taken() != 40.0f
                || plain.ends() || plain.apply() != 15.0f || plain.healTo() >= 0.0f) {
            bad.add("practice spar: a lethal hit on the shadow counts its HP, heals it to full and the bout goes on");
        }
        // A full bout to the clock with damage both ways counts and adds one friendly spar.
        Settlement full = settleRule("TIMEOUT", DojoCatalog.BOUT_TIMEOUT_MS, dmg * 20, dmg * 4, 0);
        if (!full.counted() || full.unrankedAfter() != 1 || full.tp() != 0L) {
            bad.add("practice spar: a full bout to the 5-minute clock with damage both ways counts (+1 friendly spar)");
        }
        // The player can still be knocked out: a lethal hit on them ends the bout, the shadow's win.
        Hit onPlayer = hitRule(false, 1.0e9f, 30.0f, 100.0f);
        if (!onPlayer.ends() || onPlayer.outcome() != SHADOW || onPlayer.apply() != 29.0f || onPlayer.healTo() >= 0.0f) {
            bad.add("practice spar: a lethal hit on the player still ends the bout as a KO, the shadow's win");
        }
        return bad;
    }
}
