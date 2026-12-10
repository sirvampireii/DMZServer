package com.dbzlegacy.adaptivedifficulty.mixin.livingworld;

import com.dbzlegacy.adaptivedifficulty.progression.Momentum;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 4.8.10: the mastery boost effect (bought boost, global boost, dojo meditation room) also applies to Living World
 * meditation ({@code /meditate}).
 *
 * <p>Bytecode (dmzlivingworldrenewed-2.5.1-HOTFIX): {@code DBZMeditation} grants all meditation form mastery through
 * {@code DMZTrainingBridge.gainActiveFormMastery(player, amount)}: once a second in Deep and Transcendent, and the bonus
 * that comes with a breakthrough. It calls DMZ's {@code Character.gainMastery} for the active form, which multiplies by
 * the racial bonus and (dmzrevamp) the prestige bonus but, unlike the hit-mastery callers, nothing reads the effect.
 * Scaling {@code amount} once here puts the effect on top of both. TP, breakthrough rolls and stat points never pass
 * through this method. Banked Momentum does not apply.
 *
 * <p>String target, no compile dependency; the mixin plugin applies it only when Living World is installed.
 */
@Mixin(targets = "com.kunyo.dbzmeditation.DMZTrainingBridge", remap = false)
public abstract class LivingWorldMeditationMasteryMixin {

    // Optional: if a Living World update changes this method, meditation goes back to unboosted, not a failed start.
    @ModifyVariable(method = "gainActiveFormMastery", at = @At("HEAD"), argsOnly = true, ordinal = 0,
            require = 0, remap = false)
    private static double lm$masteryBoost(double amount, ServerPlayer player) {
        // 4.8.11 (addendum 3): the dojo trophy bonus is one more share beside the mastery effect
        return amount * (Momentum.effectMultiplier(player)
                + com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus.bonus(player));
    }
}
