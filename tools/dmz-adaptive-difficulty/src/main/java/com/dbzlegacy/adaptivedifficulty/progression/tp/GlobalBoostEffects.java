package com.dbzlegacy.adaptivedifficulty.progression.tp;

import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * 4.8.15 (fix 9): how the global TP and mastery boosts put their effect on a player and take it off, without ever
 * destroying a stronger effect (the training hall's 3x TP, the meditation room's 2x mastery, a potion, a command, another
 * mod).
 *
 * <p><b>Provenance.</b> When a global boost puts its effect on a player it records the amplifier it granted in the
 * player's own entity data ({@link #TP_KEY} / {@link #MASTERY_KEY}), so the mark is saved in the same player file as
 * the effect itself and survives logout and restart. The effect a player carries is the global boost's own only while
 * that mark is there and names the same amplifier the effect has; anything else (a stronger room effect that replaced
 * it, a personal potion) is not the boost's, the mark is dropped, and the boost never removes it.
 *
 * <ul>
 *   <li><b>Pulse / login / start:</b> no effect: put the boost's on. A weaker effect: raised to the boost's level (the
 *       boost's own instance replaces it). An equal or stronger effect that is not the boost's: left alone. The boost's
 *       own effect: refreshed only when its amplifier changed or its time drifted from the window.</li>
 *   <li><b>Boost end / login after the end:</b> removed only when the effect is still the boost's own.</li>
 * </ul>
 *
 * A player under a weaker global boost who walks into the training hall gets the room's stronger effect (the room adds
 * it over the weaker one) and the global pulse now leaves it alone; when they leave, the room's short effect runs out
 * and the next pulse puts the global level back. The death TP penalty is still never touched (the callers skip a
 * player under it).
 */
public final class GlobalBoostEffects {
    /** The TP_GAIN amplifier the global TP boost granted this player (entity data; absent = none of ours). */
    public static final String TP_KEY = "lm_global_tp_boost_amp";
    /** The MASTERY_GAIN amplifier the global mastery boost granted this player. */
    public static final String MASTERY_KEY = "lm_global_mastery_boost_amp";
    /** The boost's own effect is re-applied when its remaining time drifts more than this from the window. */
    static final int DRIFT_TICKS = 40;

    private GlobalBoostEffects() {}

    /** What the pulse does with the effect a player carries. */
    public enum Step { ADD, REPLACE, KEEP_OURS, LEAVE_THEIRS }

    /**
     * Pure rule. {@code curAmp} null = no effect; {@code ours} = the effect is the boost's own (mark present and equal
     * to its amplifier).
     */
    public static Step decide(Integer curAmp, int curTicks, boolean ours, int amp, int ticks) {
        if (curAmp == null) {
            return Step.ADD;
        }
        if (ours) {
            return curAmp != amp || Math.abs(curTicks - ticks) > DRIFT_TICKS ? Step.REPLACE : Step.KEEP_OURS;
        }
        return curAmp < amp ? Step.REPLACE : Step.LEAVE_THEIRS;
    }

    /** Pure rule: the boost removes an effect only when it is its own. */
    public static boolean shouldRemove(Integer curAmp, Integer markedAmp) {
        return curAmp != null && markedAmp != null && curAmp.intValue() == markedAmp.intValue();
    }

    static Integer marked(ServerPlayer player, String key) {
        CompoundTag tag = PersistentDataAccess.get(player);
        if (!PersistentDataAccess.isWritable(tag) || !tag.m_128441_(key)) {
            return null;
        }
        return tag.m_128451_(key);
    }

    static void mark(ServerPlayer player, String key, int amp) {
        PersistentDataAccess.putInt(player, key, amp);
    }

    static void unmark(ServerPlayer player, String key) {
        CompoundTag tag = PersistentDataAccess.get(player);
        if (PersistentDataAccess.isWritable(tag)) {
            tag.m_128473_(key);
        }
    }

    /** True when the effect {@code player} carries now is the boost's own (the probe reads this). */
    public static boolean isOurs(ServerPlayer player, MobEffect effect, String key) {
        if (player == null || effect == null) {
            return false;
        }
        MobEffectInstance cur = player.m_21124_(effect);
        return shouldRemove(cur == null ? null : cur.m_19564_(), marked(player, key));
    }

    /** Put the boost's effect on {@code player} per {@link #decide}; never lowers or replaces a stronger effect. */
    public static void apply(ServerPlayer player, MobEffect effect, String key, int amp, int ticks) {
        if (player == null || effect == null) {
            return;
        }
        amp = Math.max(0, amp);
        ticks = Math.max(1, ticks);
        MobEffectInstance cur = player.m_21124_(effect);
        Integer curAmp = cur == null ? null : cur.m_19564_();
        boolean ours = shouldRemove(curAmp, marked(player, key));
        switch (decide(curAmp, cur == null ? 0 : cur.m_19557_(), ours, amp, ticks)) {
            case ADD, REPLACE -> {
                player.m_21195_(effect);
                player.m_7292_(new MobEffectInstance(effect, ticks, amp, false, true, true));
                mark(player, key, amp);
            }
            case KEEP_OURS -> { }
            case LEAVE_THEIRS -> unmark(player, key);
        }
    }

    /** Take the boost's effect off {@code player}, only when it is still the boost's own. The mark always goes. */
    public static void remove(ServerPlayer player, MobEffect effect, String key) {
        if (player == null || effect == null) {
            return;
        }
        MobEffectInstance cur = player.m_21124_(effect);
        if (shouldRemove(cur == null ? null : cur.m_19564_(), marked(player, key))) {
            player.m_21195_(effect);
        }
        unmark(player, key);
    }

    /** Boot self-test of the pure rules. Returns problems (empty when fine). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        // Training hall 3x (amp 7) under a 1.5x global boost (amp 1): left alone, never downgraded.
        if (decide(7, 60, false, 1, 72_000) != Step.LEAVE_THEIRS) {
            bad.add("global boost: a stronger room or personal effect is never downgraded");
        }
        // An equal effect that is not the boost's: left alone (it is never claimed, so never removed later).
        if (decide(1, 60, false, 1, 72_000) != Step.LEAVE_THEIRS) {
            bad.add("global boost: an equal effect it did not grant is left alone");
        }
        // A weaker effect is raised to the global level.
        if (decide(0, 9_999, false, 1, 72_000) != Step.REPLACE || decide(null, 0, false, 1, 72_000) != Step.ADD) {
            bad.add("global boost: no effect or a weaker one gets the global level");
        }
        // Its own effect: refreshed only when the amplifier changed or the time drifted.
        if (decide(1, 72_000, true, 1, 72_010) != Step.KEEP_OURS || decide(1, 72_000, true, 3, 72_000) != Step.REPLACE
                || decide(1, 1_000, true, 1, 72_000) != Step.REPLACE) {
            bad.add("global boost: its own effect is refreshed only on a new level or a drifted time");
        }
        // Removal only of its own effect.
        if (!shouldRemove(1, 1) || shouldRemove(7, 1) || shouldRemove(1, null) || shouldRemove(null, 1)) {
            bad.add("global boost: removes only the effect it granted");
        }
        return bad;
    }
}
