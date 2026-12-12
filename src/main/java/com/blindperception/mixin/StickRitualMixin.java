package com.blindperception.mixin;

import com.blindperception.Blindness;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows holding right-click on a vanilla stick for 3 seconds (60 ticks) to enter persistent dark perception mode. */
@Mixin(ItemStack.class)
public class StickRitualMixin {

    @Inject(require = 0, method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void blind$stickDuration(CallbackInfoReturnable<Integer> cir) {
        if (((ItemStack) (Object) this).is(Items.STICK)) {
            cir.setReturnValue(60);
        }
    }

    @Inject(require = 0, method = "use", at = @At("HEAD"), cancellable = true)
    private void blind$stickUse(Level level, Player player, InteractionHand hand,
                                CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!self.is(Items.STICK)) return;
        if (Blindness.isBlind(player)) return;
        player.startUsingItem(hand);
        cir.setReturnValue(InteractionResultHolder.consume(self));
    }
}
