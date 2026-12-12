package com.blindperception.mixin;

import com.blindperception.client.BlindClient;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Inject(require = 0, method = {"renderVignette", "renderTextureOverlay", "renderSpyglassOverlay", "renderPortalOverlay"},
            at = @At("HEAD"), cancellable = true)
    private void blindPerception$hideWorldEffects(CallbackInfo ci) {
        if (BlindClient.blackout()) ci.cancel();
    }
}
