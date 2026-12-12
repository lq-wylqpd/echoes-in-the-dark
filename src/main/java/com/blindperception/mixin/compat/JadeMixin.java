package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
abstract class JadeMixin {
    @Inject(require = 0, method = {"renderOverlay478757", "renderOverlay"}, at = @At("HEAD"), cancellable = true)
    private static void blindPerception$hide(CallbackInfo ci) {
        if (Compatibility.hideOverlay()) ci.cancel();
    }
}
