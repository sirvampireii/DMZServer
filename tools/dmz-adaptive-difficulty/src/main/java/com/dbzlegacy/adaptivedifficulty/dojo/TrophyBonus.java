package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * LM 4.8.11 (addendum 3): each trophy a dojo holds gives every member (the master and the disciples) +2% TP gain and
 * +2% mastery gain, +12% with all six. It follows the trophy record ({@link DojoTrophies}): kept when the dojo is closed
 * and reopened, gone when the dojo is disbanded. The bonus is one more additive share in DragonMineZ's own gain sums
 * (the TP sources add their shares above 1x; the mastery gain adds {@code amount x bonus}), so it stacks with the room
 * boosts and bought boosts and never lowers one. It is applied where the gain is computed, not through the potion
 * amplifiers (those step in 0.25x).
 */
public final class TrophyBonus {
    private TrophyBonus() {}

    /** The bonus each held trophy adds to TP gain and to mastery gain. */
    public static final double PER_TROPHY = 0.02;

    /** The bonus share for {@code e}: 0.02 per trophy its open dojo holds; 0 for no dojo (and off the server). */
    public static double bonus(Entity e) {
        if (!(e instanceof ServerPlayer p)) {
            return 0.0d;
        }
        try {
            return forDojo(DojoService.dojoOf(p.m_20148_()));
        } catch (RuntimeException ignored) {
            return 0.0d;
        }
    }

    /** The bonus share {@code d}'s members get. */
    public static double forDojo(Dojo d) {
        return d == null || !d.open ? 0.0d : PER_TROPHY * DojoTrophies.count(d);
    }

    /** "+6%" for a share of 0.06. */
    public static String percent(double share) {
        return "+" + Math.round(share * 100.0d) + "%";
    }

    /** Boot check: the numbers the menus and the gains read. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (Math.abs(PER_TROPHY * DojoTrophies.Trophy.values().length - 0.12d) > 1e-9) {
            bad.add("trophy bonus: six trophies make +12%");
        }
        if (forDojo(null) != 0.0d || !"+12%".equals(percent(0.12d))) {
            bad.add("trophy bonus: no dojo gives nothing; the percent reads +12%");
        }
        return bad;
    }
}
