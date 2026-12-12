package com.blindperception.mixin;

import com.blindperception.client.SoundPatterns;
import com.blindperception.client.SoundPlayback;
import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.Listener;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow @Final private SoundManager soundManager;
    @Shadow @Final private Listener listener;
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    // Register after Minecraft obtains a channel, before it schedules the audio buffer to play.
    @Inject(require = 0, method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V",
            ordinal = 0))
    private void blindPerception$observeSound(SoundInstance sound, CallbackInfo ci) {
        ChannelAccess.ChannelHandle handle = instanceToChannel.get(sound);
        if (handle == null) return;
        Channel source = ((SoundChannelAccessor) (Object) handle).blindPerception$source();
        if (source == null) return;
        WeighedSoundEvents event = soundManager.getSoundEvent(sound.getLocation());
        if (event == null) return;
        SoundPlayback playback = SoundPatterns.observe(sound, event, listener.getListenerPosition());
        if (playback != null) {
            ((SoundPlayback.Source) (Object) source).blindPerception$observe(playback);
        }
    }
}
