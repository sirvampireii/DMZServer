package com.dbzlegacy.adaptivedifficulty.mixin;

import com.dbzlegacy.adaptivedifficulty.progression.ChamberKillTp;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.character.Resources;
import com.dragonminez.server.events.players.TPGainEvents;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Chamber foes (4.8.13) and Royal Proving foes (4.8.14) pay a fraction of DMZ's kill TP ({@link ChamberKillTp}).
 *
 * <p>Bytecode (DMZ 2.2.1.2): {@code onEntityDeath} only resolves the killer; the TP is computed and deposited in its
 * lambda {@code lambda$onEntityDeath$5(LivingDeathEvent, StatsData)}, whose one {@code addBoostedTrainingPoints} call
 * takes the final amount. That call fires {@code TPGainEvent}, and {@code onTPGain} computes the fusion and party
 * shares from the event amount, so scaling the argument scales all three. A scaled amount of 0 skips the call.
 * Ultra also hooks this lambda (its TP source tag), at HEAD and RETURN only.
 */
@Mixin(value = TPGainEvents.class, remap = false)
public abstract class ChamberKillTpMixin {

    @Redirect(
            method = "lambda$onEntityDeath$5(Lnet/minecraftforge/event/entity/living/LivingDeathEvent;Lcom/dragonminez/common/stats/StatsData;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/dragonminez/common/stats/character/Resources;addBoostedTrainingPoints(D)V"),
            remap = false)
    private static void lm$scaleChamberKillTp(Resources resources, double finalTp, LivingDeathEvent event, StatsData stats) {
        double deposit = finalTp;
        try {
            deposit = ChamberKillTp.deposit(event.getEntity(), finalTp);
        } catch (Throwable ignored) {
            // DMZ's own amount
        }
        if (deposit > 0.0 || deposit == finalTp) {
            resources.addBoostedTrainingPoints(deposit);
        }
    }
}
