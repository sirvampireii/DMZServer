package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.progression.tp.DeathTpPenalty;
import com.dragonminez.common.init.MainEffects;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * LM 4.8.4 dojo room boosts, delivered as DragonMineZ potion effects (the gain code already reads them through
 * {@code PotionEffectHelper}, so LM wires no multiplier of its own into any TP or mastery path).
 *
 * <ul>
 *   <li><b>Meditation room (Part B):</b> a member (master or disciple, 4.8.5) standing inside their dojo's meditation room box (the layout's
 *       {@code "meditation"} box, ground floor) carries {@code MASTERY_GAIN} at amplifier {@value #MEDITATION_AMP}
 *       (1.5x) while the room is built (meditation tier 1 or more).</li>
 *   <li><b>Maxed training hall (Part C):</b> with the training hall at tier {@value #TRAINING_MAX_TIER}, a member
 *       (master or disciple, 4.8.5) anywhere inside their dojo's plot carries {@code TP_GAIN} at amplifier {@value #TRAINING_AMP} (2x), never
 *       during a board bout or a war, never under the death TP penalty.</li>
 * </ul>
 * Both follow the bought global boosts' shape (remove the old instance, add a new one) but only when the player does
 * not already carry an equal-or-stronger amplifier, so a bought boost is never downgraded. The pulse refreshes a short
 * effect ({@value #DURATION_TICKS} ticks) once a second; leaving the room or plot just stops the refresh and the effect
 * runs out by itself. It never removes a MASTERY_GAIN effect, and never a TP_GAIN effect it did not apply: the one
 * removal is {@link #boutStarted} (and the same check in the pulse), which takes away only the exact TP_GAIN
 * instance this class added, so a spar payout in a bout is never doubled.
 *
 * <p>Momentum (Part B): the room effect is never withheld. The "higher of the two, never both" rule lives in
 * {@code Momentum.scale}: a banked Momentum hit takes the maximum of the MASTERY_GAIN effect multiplier and the
 * Momentum multiplier instead of multiplying them.
 */
public final class DojoRoomEffects {
    private DojoRoomEffects() {}

    /** MASTERY_GAIN amplifier in the meditation room: 1 = 1.5x (the bought boosts' mapping). */
    public static final int MEDITATION_AMP = 1;
    /** TP_GAIN amplifier with a maxed training hall: 3 = 2x. */
    public static final int TRAINING_AMP = 3;
    /** The training hall tier that turns the TP boost on (its top tier). */
    public static final int TRAINING_MAX_TIER = DojoCatalog.MAX_ROOM_TIER;
    /** Effect length per refresh: 3 seconds, refreshed every second. */
    public static final int DURATION_TICKS = 60;

    /** The exact instances this class added, per player (identity: only these are ever taken back). */
    static final Map<UUID, MobEffectInstance> OWN_TP = new ConcurrentHashMap<>();
    /** 4.8.5 fix: the meditation room's MASTERY_GAIN instance per player, read by the BOOST pill only (never removed). */
    static final Map<UUID, MobEffectInstance> OWN_MASTERY = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ pure rules (self-tested)

    /** The bought boosts' amplifier for a multiplier: 1.5x -> 1, 2x -> 3 (-1 when it is not a 0.25 step). */
    public static int amplifierFor(double multiplier) {
        if (!(multiplier >= 1.25)) {
            return -1;
        }
        int amp = (int) Math.round(((multiplier - 1.0) / 0.25) - 1.0);
        return Math.abs(1.0 + (amp + 1) * 0.25 - multiplier) > 0.0001 ? -1 : amp;
    }

    /** DMZ's multiplier for an amplifier: 1 + (amp + 1) x 0.25. */
    public static double multiplierOf(int amp) {
        return amp < 0 ? 1.0 : 1.0 + (amp + 1) * 0.25;
    }

    /** Apply only when the player carries no equal-or-stronger instance ({@code current} null = none). */
    public static boolean shouldApply(Integer current, int amp) {
        return current == null || current < amp;
    }

    /** Plot-relative block {@code (x, y, z)} inside box {x0, y0, z0, x1, y1, z1} (inclusive). */
    public static boolean inBox(int[] box, int x, int y, int z) {
        return box != null && box.length >= 6 && x >= box[0] && x <= box[3] && y >= box[1] && y <= box[4]
                && z >= box[2] && z <= box[5];
    }

    /** Part B: a member of this plot's dojo, in the room box, the room built. */
    public static boolean meditationApplies(boolean member, boolean ownPlot, boolean inRoom, int meditationTier) {
        return member && ownPlot && inRoom && meditationTier >= 1;
    }

    /** Part C: a member in their own plot, training hall maxed, not fighting, no death TP penalty. */
    public static boolean trainingApplies(boolean member, boolean ownPlot, int trainingTier, boolean inBout,
            boolean deathPenalty) {
        return member && ownPlot && trainingTier >= TRAINING_MAX_TIER && !inBout && !deathPenalty;
    }

    // ------------------------------------------------------------------ live game

    /** True while {@code id} fights: a board bout or a war (signed up, waiting or in a bout). */
    public static boolean fighting(UUID id) {
        return BoardSpar.inBout(id) || DojoWar.fighting(id);
    }

    /**
     * The dojo whose plot {@code p} stands on in the dojo world, when {@code p} is a member of it (master or disciple),
     * else null. 4.8.5 (A4): resolved by the plot under the player, not by the player's first dojo, so a disciple on
     * their master's plot counts even when they run a dojo of their own; a visitor gets null.
     */
    public static Dojo ownPlotDojo(ServerPlayer p) {
        if (p == null || !DojoWorld.inDojoWorld(p)) {
            return null;
        }
        Dojo d = DojoWorld.dojoOnPlot(DojoWorld.plotIndexAt(p.m_20183_()));
        if (d == null || !d.open || d.plot < 0) {
            return null;
        }
        return memberOf(p.m_20148_(), d) ? d : null;
    }

    /** 4.8.5 (A4): {@code id} belongs to {@code d}, as its master or as a disciple. */
    public static boolean memberOf(UUID id, Dojo d) {
        return id != null && d != null && DojoService.affiliation(id, d) != null;
    }

    /** 4.8.5 (E1): which room boosts {@link #apply} gives {@code p} right now (the BOOST pill reads this). */
    public record Active(boolean meditation, boolean training) {
        public static final Active NONE = new Active(false, false);

        public boolean any() {
            return meditation || training;
        }
    }

    /** 4.8.5 (E1): the BOOST pill line for the meditation room. */
    public static final String HUD_MEDITATION = "Meditation \u00d71.5 mastery";
    /** 4.8.5 (E1): the BOOST pill line for a maxed training hall. */
    public static final String HUD_TRAINING = "Training hall 2x TP";

    /** 4.8.5 (E1): the pill lines for {@code a}, in order (empty when nothing applies). */
    public static List<String> hudLines(Active a) {
        List<String> out = new ArrayList<>();
        if (a != null && a.meditation()) {
            out.add(HUD_MEDITATION);
        }
        if (a != null && a.training()) {
            out.add(HUD_TRAINING);
        }
        return out;
    }

    /**
     * 4.8.5 fix (E1): the room effect is really on the player: {@link #apply} would put it on now (no such effect, or
     * a weaker one), or the effect they carry is the very instance the room put on. An equal or stronger bought boost
     * is never the room's own, so it shows no room line.
     */
    public static boolean landed(Integer currentAmp, boolean currentIsRoomOwn, int amp) {
        return currentIsRoomOwn || shouldApply(currentAmp, amp);
    }

    private static boolean landed(ServerPlayer p, MobEffect effect, int amp, Map<UUID, MobEffectInstance> own) {
        if (effect == null) {
            return false;
        }
        MobEffectInstance cur = p.m_21124_(effect);
        MobEffectInstance mine = own.get(p.m_20148_());
        return landed(cur == null ? null : cur.m_19564_(), cur != null && cur == mine, amp);
    }

    /**
     * 4.8.5 (E1): the room boosts that are on {@code p} where they stand now: the room rules {@link #apply} uses, and
     * (fix) only where the room effect is really on them, so the pill never claims a boost a bought one blocked.
     * Stepping out of the room or off the plot makes it NONE on the next pulse.
     */
    public static Active active(ServerPlayer p) {
        Active rule = ruleActive(p);
        if (!rule.any()) {
            return rule;
        }
        return new Active(rule.meditation() && landed(p, MainEffects.MASTERY_GAIN.get(), MEDITATION_AMP, OWN_MASTERY),
                rule.training() && landed(p, MainEffects.TP_GAIN.get(), TRAINING_AMP, OWN_TP));
    }

    /** The room rules alone (member, plot, room box, tier, not in a bout): what {@link #apply} tries to give. */
    public static Active ruleActive(ServerPlayer p) {
        Dojo d = ownPlotDojo(p);
        if (d == null) {
            return Active.NONE;
        }
        boolean med = meditationApplies(true, true, inMeditationRoom(p, d), DojoService.tier(d, DojoCatalog.MEDITATION));
        boolean train = trainingApplies(true, true, DojoService.tier(d, DojoCatalog.TRAINING), fighting(p.m_20148_()),
                DeathTpPenalty.active(p));
        return new Active(med, train);
    }

    /** 4.8.5 (E1): the room-boost lines for {@code p}'s BOOST pill now (empty when no room boost applies). */
    public static List<String> hudLines(ServerPlayer p) {
        try {
            return hudLines(active(p));
        } catch (Throwable t) {
            return new ArrayList<>();
        }
    }

    /** True when {@code p} (on {@code d}'s plot) stands inside the meditation room box (ground floor). */
    public static boolean inMeditationRoom(ServerPlayer p, Dojo d) {
        DojoLayout l = DojoLayout.get();
        if (p == null || d == null || l == null) {
            return false;
        }
        List<int[]> boxes = l.boxes.get(DojoCatalog.MEDITATION);
        if (boxes == null) {
            return false;
        }
        BlockPos c = DojoWorld.plotCorner(d.plot);
        BlockPos at = p.m_20183_();
        int x = at.m_123341_() - c.m_123341_();
        int y = at.m_123342_() - c.m_123342_();
        int z = at.m_123343_() - c.m_123343_();
        for (int[] b : boxes) {
            if (inBox(b, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private static Integer amplifier(ServerPlayer p, MobEffect effect) {
        MobEffectInstance cur = p.m_21124_(effect);
        return cur == null ? null : cur.m_19564_();
    }

    /** Remove-and-apply (the global boosts' shape), only when weaker; {@code own} remembers the instance it added. */
    private static void refresh(ServerPlayer p, MobEffect effect, int amp, Map<UUID, MobEffectInstance> own) {
        if (effect == null || !shouldApply(amplifier(p, effect), amp)) {
            return;
        }
        MobEffectInstance mine = new MobEffectInstance(effect, DURATION_TICKS, amp, false, true, true);
        p.m_21195_(effect);
        p.m_7292_(mine);
        if (own != null) {
            own.put(p.m_20148_(), mine);
        }
    }

    /** Take back the effect only when the player still carries the exact instance this class added. */
    private static boolean takeBack(ServerPlayer p, MobEffect effect, Map<UUID, MobEffectInstance> own) {
        MobEffectInstance mine = own.remove(p.m_20148_());
        if (mine == null || effect == null) {
            return false;
        }
        if (p.m_21124_(effect) == mine) {
            p.m_21195_(effect);
            return true;
        }
        return false;
    }

    /** Once a second, after the global boosts' own pulse (so a weaker bought refresh never undercuts the room). */
    public static void pulse(MinecraftServer server, int tick) {
        if (server == null || tick % 20 != 0) {
            return;
        }
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            return;
        }
        for (ServerPlayer p : new ArrayList<>(level.m_6907_())) {
            try {
                apply(p);
            } catch (Throwable t) {
                AdaptiveDifficultyMod.LOGGER.debug("[{}] dojo room effects failed for {}: {}",
                        AdaptiveDifficultyMod.MOD_ID, p.m_7755_().getString(), t.toString());
            }
        }
    }

    /** One player's room boosts now (the pulse; the test rig calls it directly). */
    public static void apply(ServerPlayer p) {
        Dojo d = ownPlotDojo(p);
        if (d == null) {
            return;
        }
        boolean bout = fighting(p.m_20148_());
        Active a = ruleActive(p);
        MobEffect mastery = MainEffects.MASTERY_GAIN.get();
        if (a.meditation()) {
            // OWN_MASTERY only tells the BOOST pill which instance is the room's; it is never taken back.
            refresh(p, mastery, MEDITATION_AMP, OWN_MASTERY);
        }
        MobEffect tp = MainEffects.TP_GAIN.get();
        if (a.training()) {
            refresh(p, tp, TRAINING_AMP, OWN_TP);
        } else if (bout) {
            takeBack(p, tp, OWN_TP);
        }
    }

    /**
     * A fighter just entered a board bout: take back the training hall's TP_GAIN instance if it is still the one this
     * class added (never anyone else's), so no spar payout in the bout is doubled by a leftover.
     */
    public static void boutStarted(ServerPlayer p) {
        try {
            if (p != null) {
                takeBack(p, MainEffects.TP_GAIN.get(), OWN_TP);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Forget a player (logout). */
    public static void forget(UUID id) {
        if (id != null) {
            OWN_TP.remove(id);
            OWN_MASTERY.remove(id);
        }
    }

    /** Boot self-test of the pure rules. Returns problems (empty when fine). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        if (amplifierFor(1.5) != MEDITATION_AMP || amplifierFor(2.0) != TRAINING_AMP
                || multiplierOf(MEDITATION_AMP) != 1.5 || multiplierOf(TRAINING_AMP) != 2.0) {
            bad.add("room boosts: meditation amplifier 1 (1.5x), training hall amplifier 3 (2x)");
        }
        if (!shouldApply(null, 1) || !shouldApply(0, 1) || shouldApply(1, 1) || shouldApply(3, 1)) {
            bad.add("room boosts apply only over a weaker effect, never over an equal or stronger one");
        }
        int[] box = {38, 2, 65, 54, 9, 84};
        if (!inBox(box, 38, 4, 65) || !inBox(box, 54, 9, 84) || inBox(box, 37, 4, 70) || inBox(box, 40, 10, 70)
                || inBox(box, 40, 4, 85)) {
            bad.add("meditation room box is inclusive and ends at its walls and ceiling");
        }
        if (!meditationApplies(true, true, true, 1) || meditationApplies(false, true, true, 1)
                || meditationApplies(true, false, true, 1) || meditationApplies(true, true, false, 3)
                || meditationApplies(true, true, true, 0)) {
            bad.add("meditation: members, own dojo, in the room, room built");
        }
        if (!trainingApplies(true, true, 3, false, false) || trainingApplies(true, true, 2, false, false)
                || trainingApplies(true, true, 3, true, false) || trainingApplies(true, true, 3, false, true)
                || trainingApplies(false, true, 3, false, false) || trainingApplies(true, false, 3, false, false)) {
            bad.add("training hall: maxed, members in their own plot, never in a bout or under the death penalty");
        }
        if (!hudLines(new Active(true, true)).equals(List.of(HUD_MEDITATION, HUD_TRAINING))
                || !hudLines(Active.NONE).isEmpty() || !hudLines(new Active(false, true)).equals(List.of(HUD_TRAINING))) {
            bad.add("room boost pill: meditation and training hall lines only while each applies");
        }
        // 4.8.5 fix: the line only where the room effect is really on the player (a bought equal-or-stronger boost
        // blocks it; the room's own instance keeps it).
        if (!landed(null, false, MEDITATION_AMP) || !landed(0, false, MEDITATION_AMP)
                || landed(MEDITATION_AMP, false, MEDITATION_AMP) || landed(3, false, MEDITATION_AMP)
                || !landed(MEDITATION_AMP, true, MEDITATION_AMP)
                || landed(TRAINING_AMP, false, TRAINING_AMP) || !landed(1, false, TRAINING_AMP)
                || !landed(TRAINING_AMP, true, TRAINING_AMP)) {
            bad.add("room boost pill: no room line when an equal or stronger bought boost blocked the room effect");
        }
        return bad;
    }
}
