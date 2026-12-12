package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.kairost.torohealth.client.gui.ToroHealthHud", remap = false)
abstract class ToroHudMixin {
    @Inject(require = 0, method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"), cancellable = true)
    private void blindPerception$hide(CallbackInfo ci) {
        if (Compatibility.hideOverlay()) ci.cancel();
    }
}
