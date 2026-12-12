package com.blindperception;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * Survival vision recovery for persistent dark perception mode:
 * - Eating an Enchanted Golden Apple immediately restores normal vision.
 * - Combining Golden Apple + Night Vision (either eating a Golden Apple while having Night Vision,
 *   or drinking a Potion of Night Vision while having Regeneration) restores normal vision.
 * - Eating a Golden Carrot while having Regeneration also restores normal vision.
 */
public final class BlindRecovery {

    private BlindRecovery() {}

    static void onFinishUseItem(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!Blindness.isInnate(player)) return;

        ItemStack stack = event.getItem();
        if (canRestoreSight(player, stack)) {
            restoreSight(player);
        }
    }

    private static boolean canRestoreSight(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            return true;
        }
        if (stack.is(Items.GOLDEN_APPLE) && player.hasEffect(MobEffects.NIGHT_VISION)) {
            return true;
        }
        if (stack.is(Items.GOLDEN_CARROT) && player.hasEffect(MobEffects.REGENERATION)) {
            return true;
        }
        if (stack.is(Items.POTION) && player.hasEffect(MobEffects.REGENERATION)) {
            for (MobEffectInstance effect : PotionUtils.getMobEffects(stack)) {
                if (effect.getEffect() == MobEffects.NIGHT_VISION) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void restoreSight(ServerPlayer player) {
        Blindness.setInnate(player, false);
        player.displayClientMessage(Component.translatable("message.blind_perception.cured"), false);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7f, 1.25f);
        level.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getEyeY(), player.getZ(),
                18, 0.35, 0.25, 0.35, 0.04);
    }
}
