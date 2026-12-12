package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.apiimpl.IrisApiV0Impl", remap = false)
abstract class IrisHandMixin {
    @Inject(require = 0, method = "isShaderPackInUse", at = @At("HEAD"), cancellable = true)
    private void blindPerception$allowVanillaHands(CallbackInfoReturnable<Boolean> ci) {
        if (Compatibility.useVanillaHands()) ci.setReturnValue(false);
    }
}
