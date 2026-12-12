package com.blindperception;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

public interface Blindness {
    boolean blindPerception$isInnate();
    void blindPerception$setInnate(boolean value);

    static boolean isBlind(Player player) {
        return player != null && (isInnate(player)
                || player.getItemBySlot(EquipmentSlot.HEAD).is(BlindPerception.BLINDFOLD.get()));
    }

    static boolean isInnate(Player player) {
        return ((Blindness) player).blindPerception$isInnate();
    }

    /** Server-side starting state for a future world creation flow. */
    static void setInnate(Player player, boolean value) {
        ((Blindness) player).blindPerception$setInnate(value);
    }
}
