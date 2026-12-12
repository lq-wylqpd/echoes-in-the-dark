package com.blindperception.mixin;

import com.blindperception.client.BlindClient;
import com.blindperception.client.Compatibility;
import com.blindperception.client.PerceptionRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow public abstract Camera getMainCamera();

    // Oculus composites the world before LevelRenderer returns. Use the camera pose from GameRenderer.
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V",
            shift = At.Shift.AFTER))
    private void blindPerception$renderAfterWorld(float tickDelta, long finishTime, PoseStack poses, CallbackInfo ci) {
        if (BlindClient.isBlind()) {
            poses.pushPose();
            try {
                PerceptionRenderer.render(getMainCamera(), poses, tickDelta);
            } finally {
                poses.popPose();
            }
        }
    }

    @Inject(require = 0, method = "renderItemInHand", at = @At("HEAD"))
    private void blindPerception$beginVanillaHands(PoseStack poses, Camera camera, float tickDelta, CallbackInfo ci) {
        Compatibility.setVanillaHands(Compatibility.bypassIrisPresentation());
    }

    @Inject(require = 0, method = "renderItemInHand", at = @At("RETURN"))
    private void blindPerception$endVanillaHands(PoseStack poses, Camera camera, float tickDelta, CallbackInfo ci) {
        Compatibility.setVanillaHands(false);
    }

    @Redirect(require = 0, method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"))
    private void blindPerception$skipEntityOutline(LevelRenderer renderer) {
        if (!BlindClient.blackout()) {
            renderer.doEntityOutline();
        }
    }

    @Redirect(require = 0, method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"))
    private void blindPerception$skipPostEffects(PostChain chain, float tickDelta) {
        if (!BlindClient.blackout()) {
            chain.process(tickDelta);
        }
    }
}
