package com.blindperception.mixin;

import com.blindperception.client.PerceptionRenderer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(require = 0, method = "setModelProperties", at = @At("TAIL"))
    private void blindPerception$hideCameraHead(AbstractClientPlayer player, CallbackInfo ci) {
        if (PerceptionRenderer.drawingFirstPersonBody()) {
            @SuppressWarnings("unchecked")
            PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>)
                    ((LivingEntityRenderer<?, ?>) (Object) this).getModel();
            model.head.visible = false;
            model.hat.visible = false;
        }
    }

    @Inject(require = 0, method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void blindPerception$hideOwnName(CallbackInfo ci) {
        if (PerceptionRenderer.drawingSelf()) ci.cancel();
    }
}
