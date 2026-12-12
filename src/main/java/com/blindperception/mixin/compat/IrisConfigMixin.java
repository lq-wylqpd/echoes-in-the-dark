package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.config.IrisConfig", remap = false)
abstract class IrisConfigMixin {
    @Inject(require = 0, method = "areShadersEnabled", at = @At("HEAD"), cancellable = true)
    private void blindPerception$temporarySetting(CallbackInfoReturnable<Boolean> ci) {
        if (Compatibility.suppressIrisShaders()) ci.setReturnValue(false);
    }
}
