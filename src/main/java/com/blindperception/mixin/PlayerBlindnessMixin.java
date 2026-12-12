package com.blindperception.mixin;

import com.blindperception.Blindness;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerBlindnessMixin implements Blindness {
    @Unique
    private static final EntityDataAccessor<Boolean> blindPerception$innate =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final String blindPerception$saveKey = "blind_perception:innate";

    @Inject(require = 0, method = "defineSynchedData", at = @At("TAIL"))
    private void blindPerception$define(CallbackInfo ci) {
        ((Player) (Object) this).getEntityData().define(blindPerception$innate, false);
    }

    @Inject(require = 0, method = "addAdditionalSaveData", at = @At("TAIL"))
    private void blindPerception$save(CompoundTag tag, CallbackInfo ci) {
        tag.putBoolean(blindPerception$saveKey, blindPerception$isInnate());
    }

    @Inject(require = 0, method = "readAdditionalSaveData", at = @At("TAIL"))
    private void blindPerception$load(CompoundTag tag, CallbackInfo ci) {
        blindPerception$setInnate(tag.getBoolean(blindPerception$saveKey));
    }

    @Override
    public boolean blindPerception$isInnate() {
        return ((Player) (Object) this).getEntityData().get(blindPerception$innate);
    }

    @Override
    public void blindPerception$setInnate(boolean value) {
        ((Player) (Object) this).getEntityData().set(blindPerception$innate, value);
    }
}
