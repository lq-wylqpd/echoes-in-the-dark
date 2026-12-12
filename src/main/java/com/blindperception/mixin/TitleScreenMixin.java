package com.blindperception.mixin;

import com.blindperception.client.Compatibility;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
    @Inject(require = 0, method = "init", at = @At("TAIL"))
    private void blindPerception$notice(CallbackInfo ci) {
        Compatibility.onTitle((TitleScreen) (Object) this);
    }
}
