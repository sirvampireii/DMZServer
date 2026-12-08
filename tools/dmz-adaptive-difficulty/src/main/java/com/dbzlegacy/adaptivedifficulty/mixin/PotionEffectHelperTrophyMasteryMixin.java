package com.dbzlegacy.adaptivedifficulty.mixin;

import com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus;
import com.dragonminez.server.util.PotionEffectHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * LM 4.8.11 (addendum 3): the dojo trophy bonus on mastery. DragonMineZ's mastery grants (hits, the tick handler) pass
 * the amount through {@code applyMasteryGainMultiplier}; this adds {@code amount x 0.02} a trophy on top of what the
 * mastery effect gave, so it stacks with the meditation room and bought boosts and lowers none.
 */
@Mixin(value = PotionEffectHelper.class, remap = false)
public abstract class PotionEffectHelperTrophyMasteryMixin {

    @Inject(method = "applyMasteryGainMultiplier", at = @At("RETURN"), cancellable = true, remap = false)
    private static void lm$trophyMasteryShare(LivingEntity entity, double amount, CallbackInfoReturnable<Double> cir) {
        double bonus = TrophyBonus.bonus(entity);
        if (bonus > 0.0d) {
            cir.setReturnValue(cir.getReturnValueD() + amount * bonus);
        }
    }
}
