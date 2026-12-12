package com.blindperception.mixin.compat;

import com.blindperception.client.Compatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline", remap = false)
abstract class IrisColorMixin {
    @Inject(require = 0, method = "finalizeGameRendering", at = @At("HEAD"), cancellable = true)
    private void blindPerception$keepPerceptionColors(CallbackInfo ci) {
        if (Compatibility.bypassIrisPresentation()) ci.cancel();
    }
}
