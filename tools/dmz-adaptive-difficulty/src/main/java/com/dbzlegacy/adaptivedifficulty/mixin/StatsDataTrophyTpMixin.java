package com.dbzlegacy.adaptivedifficulty.mixin;

import com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * LM 4.8.11 (addendum 3): the dojo trophy bonus on TP. DragonMineZ sums its TP multipliers as shares above 1x
 * ({@code getTpSourceMultiplier}, {@code getTpAdditiveMultiplier}); the effect multiplier is one of them. Adding the
 * trophy share here (+0.02 a trophy) makes it one more share of the base TP: it stacks with the training hall and bought
 * boosts and lowers none.
 */
@Mixin(value = StatsData.class, remap = false)
public abstract class StatsDataTrophyTpMixin {

    @Shadow(remap = false)
    public abstract Player getPlayer();

    @Inject(method = "getTpPotionEffectMultiplier", at = @At("RETURN"), cancellable = true, remap = false)
    private void lm$trophyTpShare(CallbackInfoReturnable<Double> cir) {
        double bonus = TrophyBonus.bonus(getPlayer());
        if (bonus > 0.0d) {
            cir.setReturnValue(cir.getReturnValueD() + bonus);
        }
    }
}
