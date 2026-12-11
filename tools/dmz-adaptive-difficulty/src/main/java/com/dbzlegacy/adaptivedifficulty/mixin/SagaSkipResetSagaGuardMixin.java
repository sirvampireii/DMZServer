package com.dbzlegacy.adaptivedifficulty.mixin;

import com.dbzlegacy.adaptivedifficulty.quest.SagaSkipService;
import com.dbzlegacy.mohistmelee.PersonalSagaGuard;
import com.dragonminez.common.quest.PlayerQuestData;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 4.8.13 (audit C-5): a saga bought with favor stays completed when {@code PlayerQuestData.resetSaga} runs outside the
 * LM menu (DMZ's {@code /dmzquest resetSaga}, or any other caller). LM's menu and staff resets already refuse a bought
 * saga; this is their backstop and the only cover for the DMZ command.
 *
 * <p>Re-apply, not refuse: {@code resetSaga} is void with no way to tell the command sender, so a HEAD cancel would be a
 * silent no-op. On RETURN the owner's purchased sagas are re-completed in the same tick ({@link SagaSkipService#reapply},
 * the login and prestige-wipe primitive; a no-op for a player with no purchases).
 *
 * <p>Priority 1100: the melee fix's {@code PlayerQuestDataResetMixin} (default 1000) also hooks this RETURN and clears
 * the saga's personal earn marks. Applied later, this callback runs after that clear, so the marks {@code completeQuest}
 * seeds during the re-apply are kept (probe {@code V4813ResetSaga} checks the order). Applied only when the melee fix is
 * loaded ({@code LegacyMechanicsMixinPlugin}).
 */
@Mixin(value = PlayerQuestData.class, priority = 1100, remap = false)
public abstract class SagaSkipResetSagaGuardMixin {

    @Inject(method = "resetSaga", at = @At("RETURN"), remap = false)
    private void lm$reapplyPurchasedSagas(String sagaId, CallbackInfo ci) {
        try {
            ServerPlayer player = PersonalSagaGuard.findOwner((PlayerQuestData) (Object) this);
            if (player != null) {
                SagaSkipService.reapply(player);
            }
        } catch (Throwable ignored) {
            // Never break DMZ's own reset; the login re-apply still restores the saga.
        }
    }
}
