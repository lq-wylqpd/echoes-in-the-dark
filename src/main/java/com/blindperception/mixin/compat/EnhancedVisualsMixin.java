package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "team.creative.enhancedvisuals.client.EVClient", remap = false)
abstract class EnhancedVisualsMixin {
    @Inject(require = 0, method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private static void blindPerception$hide(CallbackInfoReturnable<Boolean> ci) {
        if (Compatibility.hideOverlay()) ci.setReturnValue(false);
    }
}
