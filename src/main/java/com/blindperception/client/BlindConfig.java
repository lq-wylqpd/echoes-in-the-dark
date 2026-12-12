package com.blindperception.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

final class BlindConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FMLPaths.CONFIGDIR.get().resolve("blind-perception.json");

    boolean blackout = true;
    boolean contactSurfaces = true;
    boolean fluidBoundaries = true;
    boolean playerModel = true;
    boolean soundPatterns = true;
    boolean soundNames = true;
    boolean ownFootsteps = true;
    boolean compatibilityNotice = true;
    boolean suppressConflictingOverlays = true;
    boolean pauseShadersWhileBlind = true;
    double contactReach = 0.24;
    double handReach = 0.70;
    float contactSaturation = 0.36f;
    double soundRange = 96.0;
    float patternSize = 1.0f;
    // Keep the existing JSON key for the animation cycle of sounds without a finite buffer.
    float soundLifetimeSeconds = 1.35f;
    int maxPatterns = 6;
    double caneRange = 12;
    int canePointsPerScan = 4096;
    int caneMemoryLimit = 32000;
    float caneBrightness = 1.0f;
    double canePatchSize = 0.125;

    static BlindConfig load() {
        if (Files.notExists(PATH)) {
            BlindConfig defaults = new BlindConfig();
            try {
                Files.createDirectories(PATH.getParent());
                Files.writeString(PATH, GSON.toJson(defaults) + System.lineSeparator());
            } catch (IOException e) {
                LoggerFactory.getLogger("blind_perception").warn("Cannot create {}", PATH, e);
            }
            return defaults;
        }
        try (Reader reader = Files.newBufferedReader(PATH)) {
            BlindConfig config = GSON.fromJson(reader, BlindConfig.class);
            if (config != null) {
                config.contactReach = limit(config.contactReach, 0.02, 1.0, 0.24);
                config.handReach = limit(config.handReach, 0, 1.5, 0.70);
                config.contactSaturation = (float) limit(config.contactSaturation, 0, 1, 0.36);
                config.soundRange = limit(config.soundRange, 1, 256, 96);
                config.patternSize = (float) limit(config.patternSize, 0.25, 3, 1);
                config.soundLifetimeSeconds = (float) limit(config.soundLifetimeSeconds, 0.25, 4, 1.35);
                config.maxPatterns = Math.max(1, Math.min(config.maxPatterns, 32));
                config.caneRange = limit(config.caneRange, 1, 32, 12);
                config.canePointsPerScan = Math.max(64, Math.min(config.canePointsPerScan, 8192));
                config.caneMemoryLimit = Math.max(1, Math.min(config.caneMemoryLimit, 65536));
                config.caneBrightness = (float) limit(config.caneBrightness, 0, 2, 1);
                config.canePatchSize = limit(config.canePatchSize, 0.04, 0.5, 0.125);
                return config;
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("blind_perception").warn("Cannot read {}", PATH, e);
        }
        return new BlindConfig();
    }

    private static double limit(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }
}
