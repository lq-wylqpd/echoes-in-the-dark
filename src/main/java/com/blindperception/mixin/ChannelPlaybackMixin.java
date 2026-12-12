package com.blindperception.mixin;

import com.blindperception.client.SoundPlayback;
import com.mojang.blaze3d.audio.Channel;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
abstract class ChannelPlaybackMixin implements SoundPlayback.Source {
    @Shadow @Final private int source;
    @Unique private volatile SoundPlayback blindPerception$playback;

    @Override
    public void blindPerception$observe(SoundPlayback playback) {
        blindPerception$playback = playback;
    }

    @Inject(require = 0, method = "play", at = @At("TAIL"))
    private void blindPerception$start(CallbackInfo ci) {
        SoundPlayback playback = blindPerception$playback;
        if (playback == null) return;

        long durationMillis = 0;
        int buffer = AL10.alGetSourcei(source, AL10.AL_BUFFER);
        if (buffer != 0 && AL10.alGetSourcei(source, AL10.AL_LOOPING) == AL10.AL_FALSE) {
            int bytes = AL10.alGetBufferi(buffer, AL10.AL_SIZE);
            int bits = AL10.alGetBufferi(buffer, AL10.AL_BITS);
            int channels = AL10.alGetBufferi(buffer, AL10.AL_CHANNELS);
            int rate = AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY);
            float pitch = AL10.alGetSourcef(source, AL10.AL_PITCH);
            double bitsPerSecond = (double) bits * channels * rate * pitch;
            if (bitsPerSecond > 0) durationMillis = Math.round(8000.0 * bytes / bitsPerSecond);
        }
        playback.start(durationMillis);
    }

    @Inject(require = 0, method = "pause", at = @At("TAIL"))
    private void blindPerception$pause(CallbackInfo ci) {
        if (blindPerception$playback != null) blindPerception$playback.pause();
    }

    @Inject(require = 0, method = "unpause", at = @At("TAIL"))
    private void blindPerception$resume(CallbackInfo ci) {
        if (blindPerception$playback != null) blindPerception$playback.resume();
    }

    @Inject(require = 0, method = {"stop", "destroy"}, at = @At("HEAD"))
    private void blindPerception$stop(CallbackInfo ci) {
        if (blindPerception$playback != null) blindPerception$playback.stop();
    }
}
