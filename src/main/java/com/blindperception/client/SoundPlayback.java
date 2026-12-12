package com.blindperception.client;

import net.minecraft.Util;

/** Written by Minecraft's audio executor and read by the renderer. */
public final class SoundPlayback {
    public interface Source {
        void blindPerception$observe(SoundPlayback playback);
    }

    private volatile Timing timing = new Timing(-1, -1, -1, 0, 0);

    record Timing(long start, long pause, long stop, long pausedMillis, long durationMillis) {
        long elapsed(long now) {
            long end = pause >= 0 ? pause : stop >= 0 ? stop : now;
            return end - start - pausedMillis;
        }
    }

    Timing timing() {
        return timing;
    }

    public void start(long durationMillis) {
        timing = new Timing(Util.getMillis(), -1, -1, 0, durationMillis);
    }

    public void pause() {
        Timing current = timing;
        if (current.start >= 0 && current.pause < 0 && current.stop < 0) {
            timing = new Timing(current.start, Util.getMillis(), -1, current.pausedMillis, current.durationMillis);
        }
    }

    public void resume() {
        Timing current = timing;
        if (current.pause >= 0 && current.stop < 0) {
            long pausedMillis = current.pausedMillis + Util.getMillis() - current.pause;
            timing = new Timing(current.start, -1, -1, pausedMillis, current.durationMillis);
        }
    }

    public void stop() {
        Timing current = timing;
        if (current.stop < 0) {
            timing = new Timing(current.start, current.pause, Util.getMillis(), current.pausedMillis, current.durationMillis);
        }
    }
}
