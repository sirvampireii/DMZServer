package com.dbzlegacy.adaptivedifficulty.progression;

import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * DMZ kill TP on Ultra chamber foes (4.8.13, config {@code chamberKillTpMultiplier}, default 0.005).
 *
 * <p>Ultra sizes a wave foe's max HP to the player's own blow, and DMZ pays kill TP on max HP, so waves paid
 * millions of TP per kill. {@link ChamberWaveTp} only scales Ultra's own per-foe lump; this scales what DMZ's
 * {@code TPGainEvents.onEntityDeath} deposits, after DMZ's boosts. Party and fusion shares are computed from that
 * deposit, so they shrink with it. A foe without one of the two tags pays exactly as before, and so does per-hit TP.
 */
public final class ChamberKillTp {
    /** Ultra's {@code GodChamberWaves.TAG}: Popo and Whis waves, God Trial, Demands, drills, lessons. */
    public static final String WAVE_FOE = "dmzultra_chamber_enemy";
    /** The Grand Priest echo of the Angel audience (Ultra {@code AngelBouts}); not a wave foe, same HP sizing. */
    public static final String AUDIENCE_FOE = "dmzultra_audience_foe";
    /** Keeps an exact product such as 0.29 x 100 from flooring one TP short. */
    private static final double EPSILON = 1.0e-6;

    private ChamberKillTp() {}

    public static boolean chamberFoe(Entity victim) {
        if (victim == null) {
            return false;
        }
        CompoundTag data = PersistentDataAccess.get(victim);
        return data != null && (data.m_128441_(WAVE_FOE) || data.m_128441_(AUDIENCE_FOE));
    }

    /** What the kill deposits: {@code finalTp} untouched for any other victim; 0 means deposit nothing. */
    public static double deposit(Entity victim, double finalTp) {
        double mult = multiplier();
        if (mult >= 1.0 || finalTp <= 0.0 || !chamberFoe(victim)) {
            return finalTp;
        }
        return Math.floor(finalTp * mult + EPSILON);
    }

    public static double multiplier() {
        double m = DifficultyConfig.get().chamberKillTpMultiplier;
        return Double.isFinite(m) ? Math.max(0.0, Math.min(1.0, m)) : 0.005;
    }
}
