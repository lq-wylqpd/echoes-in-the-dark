package com.blindperception.mixin;

import com.blindperception.client.BlindClient;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectMixin {
    @Inject(require = 0, method = "renderScreenEffect", at = @At("HEAD"), cancellable = true)
    private static void blindPerception$hideWorldOverlays(CallbackInfo ci) {
        if (BlindClient.blackout()) ci.cancel();
    }
}
