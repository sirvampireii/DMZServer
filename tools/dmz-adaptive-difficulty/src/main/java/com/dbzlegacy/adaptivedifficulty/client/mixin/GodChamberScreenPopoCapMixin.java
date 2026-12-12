package com.dbzlegacy.adaptivedifficulty.client.mixin;

import com.dbzlegacy.adaptivedifficulty.client.PopoMenuCap;
import com.dmzultra.net.GodChamberStateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * LM 4.8.13 (client only): Mr. Popo's wave menu stops at the server's limits ({@link PopoMenuCap}).
 *
 * <p>Ultra draws one screen for Popo and Whis and keeps the picks in static fields. Every stepper tap changes a field
 * and rebuilds the screen ({@code m_7856_}, init), and so does each state packet, so bringing the picks back inside
 * the limits at the top of init means a higher option is never drawn and never sent. Whis's menu (any other place) is
 * left alone. Optional like the other client mixins: the server clamps the start regardless.
 */
@Mixin(targets = "com.dmzultra.client.GodChamberScreen", remap = false)
public abstract class GodChamberScreenPopoCapMixin {
    @Shadow(remap = false)
    private static int perWave;
    @Shadow(remap = false)
    private static int waves;
    @Shadow(remap = false)
    private static int powerIndex;
    @Shadow(remap = false)
    private GodChamberStateS2CPacket view;

    @Inject(method = "m_7856_", at = @At("HEAD"), require = 0, remap = false)
    private void lm$popoLimits(CallbackInfo ci) {
        if (view == null || view.place() != GodChamberStateS2CPacket.PLACE_TIME_CHAMBER) {
            return;
        }
        waves = PopoMenuCap.waves(waves);
        perWave = PopoMenuCap.perWave(perWave);
        powerIndex = PopoMenuCap.powerIndex(powerIndex, view.tpPerFoe() == null ? 0 : view.tpPerFoe().length);
    }

    /** Ultra's hint under the picks ends with "0 waves means endless", which Popo's menu does not offer. */
    @ModifyConstant(method = "drawTraining", constant = @Constant(stringValue = PopoMenuCap.ULTRA_RULES), require = 0,
            remap = false)
    private String lm$popoRules(String key) {
        return view != null && view.place() == GodChamberStateS2CPacket.PLACE_TIME_CHAMBER
                ? PopoMenuCap.POPO_RULES : key;
    }
}
