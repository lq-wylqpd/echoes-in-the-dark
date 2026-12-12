package com.blindperception.mixin;

import com.blindperception.Blindness;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Completes the 3-second stick hold: enters persistent dark perception mode silently. */
@Mixin(ItemStack.class)
public class StickFinishMixin {
    private static final Logger LOG = LoggerFactory.getLogger("blind_perception");

    @Inject(require = 0, method = "finishUsingItem", at = @At("HEAD"), cancellable = true)
    private void blind$finishRitual(Level level, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!self.is(Items.STICK)) return;
        if (!(user instanceof ServerPlayer player)) return;
        if (Blindness.isBlind(player)) return;
        LOG.info("Persistent dark perception enabled for {}", player.getName().getString());

        Blindness.setInnate(player, true);
        player.setHealth(1.0F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.7F, 0.55F);
        cir.setReturnValue(self);
    }
}
