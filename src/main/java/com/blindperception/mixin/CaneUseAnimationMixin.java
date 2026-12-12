package com.blindperception.mixin;

import com.blindperception.BlindPerception;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
abstract class CaneUseAnimationMixin {
    @Redirect(require = 0, method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;)V"))
    private void blindPerception$swingOnUse(LocalPlayer player, InteractionHand hand) {
        if (!player.getItemInHand(hand).is(BlindPerception.CANE.get())) {
            player.swing(hand);
        }
    }

    @Redirect(require = 0, method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;itemUsed(Lnet/minecraft/world/InteractionHand;)V"))
    private void blindPerception$animateItemUse(ItemInHandRenderer renderer, InteractionHand hand) {
        LocalPlayer player = ((Minecraft) (Object) this).player;
        if (player == null || !player.getItemInHand(hand).is(BlindPerception.CANE.get())) {
            renderer.itemUsed(hand);
        }
    }
}
