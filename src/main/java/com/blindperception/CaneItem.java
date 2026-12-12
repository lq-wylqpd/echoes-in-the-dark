package com.blindperception;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class CaneItem extends Item {
    private static final int TAP_INTERVAL = 20;

    CaneItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return new InteractionResultHolder<>(tapHeld(level, player, hand), player.getItemInHand(hand));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player) || !player.isAlive() || player.tickCount % TAP_INTERVAL != 0) {
            return;
        }
        if (!player.onGround()) return;      // 脚离地就不自动敲（跳、坠落、游泳、飞行都不算）
        // Inventory also ticks every unselected slot. Prefer the main hand when both hold a cane.
        InteractionHand hand;
        if (stack == player.getMainHandItem()) {
            hand = InteractionHand.MAIN_HAND;
        } else if (stack == player.getOffhandItem() && !player.getMainHandItem().is(this)) {
            hand = InteractionHand.OFF_HAND;
        } else {
            return;
        }
        tapHeld(level, player, hand);
    }

    /** 脚必须踩在实地上才能敲；跳跃、坠落、游泳、飞行都不行。 */
    static boolean canTapHere(Player player) {
        return player.onGround();
    }

    static InteractionResult tapHeld(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(BlindPerception.CANE.get()) || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (!canTapHere(player)) {
            return InteractionResult.FAIL;
        }
        if (player.getCooldowns().isOnCooldown(stack.getItem())) {
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            player.getCooldowns().addCooldown(stack.getItem(), 8);
            player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WOOD_HIT, player.getSoundSource(), 0.65f, 1.25f);
            if (Blindness.isBlind(player)) {
                CaneTapPayload.sendToPlayer(serverPlayer, new CaneTapPayload(level.dimension().location(),
                        player.getId(), player.position().add(0, 0.38, 0)));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
