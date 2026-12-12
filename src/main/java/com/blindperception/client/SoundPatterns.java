package com.blindperception.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class SoundPatterns {
    private static final int MAX_CANDIDATES = 96;
    private static final long RELEASE_MILLIS = 90;
    private static final int RING_SEGMENTS = 64;
    private static final double RING_STEP = (2 * Math.PI) / RING_SEGMENTS;
    private static final List<Pulse> PULSES = new ArrayList<>();
    private static ClientLevel level;

    private SoundPatterns() {}

    private enum Tone {
        HOSTILE(0xff514c), HAZARD(0xff9a3e), WATER(0x43deed), CREATURE(0xc3df63),
        OWN_STEP(0xffffff), OTHER(0xd8baff);

        final int rgb;

        Tone(int rgb) {
            this.rgb = rgb;
        }
    }

    private record Pulse(ResourceLocation id, Vec3 position, Component label, Tone tone, long at,
                         SoundPlayback playback) {
        boolean expired(long now) {
            SoundPlayback.Timing timing = playback.timing();
            if (timing.stop() >= 0) return now - timing.stop() >= RELEASE_MILLIS;
            return timing.start() < 0 && now - at > 4_000;
        }
    }

    private record Draw(Pulse pulse, float x, float y, float radius, float phase, float alpha, double age) {}

    static void tick(Minecraft client) {
        if (level != client.level || !BlindClient.isBlind() || !BlindClient.CONFIG.soundPatterns) {
            level = client.level;
            PULSES.clear();
            return;
        }
        long now = Util.getMillis();
        PULSES.removeIf(pulse -> pulse.expired(now));
    }

    public static SoundPlayback observe(SoundInstance sound, WeighedSoundEvents event, Vec3 listener) {
        Minecraft client = Minecraft.getInstance();
        if (!BlindClient.CONFIG.soundPatterns || !BlindClient.isBlind() || client.level == null
                || sound.isRelative() || sound.getSource() == SoundSource.MUSIC || sound.getVolume() <= 0) {
            return null;
        }

        Vec3 position = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        double engineRange = Math.max(1, sound.getVolume()) * sound.getSound().getAttenuationDistance();
        if (sound.getAttenuation() != SoundInstance.Attenuation.NONE
                && listener.distanceToSqr(position) >= engineRange * engineRange) {
            return null;
        }

        SoundPlayback playback = new SoundPlayback();
        if (client.isSameThread()) {
            if (!capture(client, sound, event, position, playback)) return null;
        } else {
            ClientLevel world = client.level;
            client.execute(() -> {
                if (client.level == world && BlindClient.isBlind()) capture(client, sound, event, position, playback);
            });
        }
        return playback;
    }

    private static boolean capture(Minecraft client, SoundInstance sound, WeighedSoundEvents event,
                                   Vec3 position, SoundPlayback playback) {
        BlindConfig config = BlindClient.CONFIG;
        if (level != client.level) {
            level = client.level;
            PULSES.clear();
        }
        Vec3 listener = client.player.position();
        double distSqr = listener.distanceToSqr(position);
        if (!Double.isFinite(distSqr) || distSqr > config.soundRange * config.soundRange) {
            return false;
        }
        ResourceLocation id = sound.getLocation();
        String path = id.getPath();
        boolean ownStep = sound.getSource() == SoundSource.PLAYERS && path.contains(".step")
                && distSqr < 0.035;
        if (ownStep && !config.ownFootsteps) {
            return false;
        }

        Tone tone = ownStep ? Tone.OWN_STEP : classify(path, sound.getSource());
        long now = Util.getMillis();
        if (PULSES.stream().anyMatch(pulse -> now - pulse.at < 85 && pulse.id.equals(id)
                && pulse.position.distanceToSqr(position) < 0.0625)) {
            return false;
        }
        boolean voice = path.startsWith("entity.");
        boolean step = !ownStep && (path.contains(".step") || path.contains("footsteps"));
        if (voice || step) {
            var box = new net.minecraft.world.phys.AABB(position, position).inflate(step ? 1.0 : 1.4);
            for (net.minecraft.world.entity.LivingEntity entity : client.level.getEntitiesOfClass(
                    net.minecraft.world.entity.LivingEntity.class, box)) {
                if (entity == client.player) continue;
                CaneMemory.revealFromSound(entity, step ? 0.45f : 1.0f);
                break;
            }
        }
        if (PULSES.size() >= MAX_CANDIDATES) {
            Pulse farthest = PULSES.stream().max(Comparator.comparingDouble(pulse ->
                    pulse.position.distanceToSqr(listener))).orElseThrow();
            if (farthest.position.distanceToSqr(listener) < distSqr) {
                return false;
            }
            PULSES.remove(farthest);
        }
        Vec3 anchor = path.startsWith("entity.") && tone != Tone.OWN_STEP ? position.add(0, 0.65, 0) : position;
        Component label = tone == Tone.OWN_STEP ? null : name(id, event);
        PULSES.add(new Pulse(id, anchor, label, tone, now, playback));
        return true;
    }

    private static Tone classify(String path, SoundSource source) {
        if (path.contains("explode") || path.startsWith("block.lava.") || path.startsWith("block.fire.")
                || path.startsWith("entity.lightning_bolt.") || path.startsWith("item.firecharge.")
                || path.startsWith("entity.generic.burn") || path.startsWith("block.campfire.")) {
            return Tone.HAZARD;
        }
        if (source == SoundSource.WEATHER || path.startsWith("block.water.") || path.startsWith("ambient.underwater")
                || path.contains(".swim") || path.contains(".splash") || path.contains("bubble_column")) {
            return Tone.WATER;
        }
        if (source == SoundSource.HOSTILE) return Tone.HOSTILE;
        if (source == SoundSource.NEUTRAL || path.startsWith("entity.") && source == SoundSource.PLAYERS) {
            return Tone.CREATURE;
        }
        return Tone.OTHER;
    }

    private static Component name(ResourceLocation id, WeighedSoundEvents event) {
        if (id.getNamespace().equals("minecraft")) {
            String key = switch (id.getPath()) {
                case "entity.zombie.ambient" -> "zombie";
                case "block.lava.pop" -> "lava_pop";
                case "weather.rain", "weather.rain.above" -> "rain";
                case "block.water.ambient" -> "water";
                default -> null;
            };
            if (key != null) return Component.translatable("blind_perception.sound." + key);
        }
        Component subtitle = event.getSubtitle();
        return subtitle == null ? Component.literal(id.getPath().replace('.', ' ').replace('_', ' ')) : subtitle;
    }

    static void render(Minecraft client, Camera camera, PoseStack poses, MultiBufferSource.BufferSource buffers) {
        BlindConfig config = BlindClient.CONFIG;
        if (!config.soundPatterns || PULSES.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        Vec3 listener = client.player.position();
        Vec3 eye = camera.getPosition();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4f worldToClip = new Matrix4f(projection).mul(poses.last().pose());
        float aspect = (float) client.getWindow().getWidth() / Math.max(1, client.getWindow().getHeight());
        List<Draw> visible = new ArrayList<>();
        int worldLimit = config.maxPatterns;
        boolean hasOwnStep = false;
        List<Pulse> candidates = PULSES.stream()
                .sorted(Comparator.<Pulse>comparingDouble(pulse -> pulse.position.distanceToSqr(listener))
                        .thenComparing(Comparator.comparingLong(Pulse::at).reversed()))
                .toList();
        for (Pulse pulse : candidates) {
            double distance = listener.distanceTo(pulse.position);
            SoundPlayback.Timing timing = pulse.playback.timing();
            if (distance > config.soundRange || timing.start() < 0) continue;

            long elapsed = timing.elapsed(now);
            if (elapsed < 0) continue;
            float release = timing.stop() < 0 ? 1 : 1 - ease((float) (now - timing.stop()) / RELEASE_MILLIS);
            if (release <= 0) continue;

            double age = elapsed / 1000.0;
            float phase;
            if (timing.durationMillis() > 0) {
                phase = Math.min(1, (float) elapsed / timing.durationMillis());
            } else {
                double cycle = age / config.soundLifetimeSeconds;
                phase = (float) (cycle - Math.floor(cycle));
            }
            float alpha = ease(elapsed / 55f) * release;
            if (pulse.tone == Tone.OWN_STEP) {
                if (!hasOwnStep) {
                    visible.add(new Draw(pulse, 0, -0.65f, Math.min(0.25f, 0.103f * config.patternSize),
                            phase, alpha * 0.60f, age));
                    hasOwnStep = true;
                }
                continue;
            }
            if (worldLimit <= 0) continue;
            Vec3 delta = pulse.position.subtract(eye);
            Vector4f clip = worldToClip.transform(new Vector4f((float) delta.x, (float) delta.y, (float) delta.z, 1));
            if (clip.w <= 0.025f) continue;
            float radius = Mth.clamp(1.12f / (0.52f + (float) distance * 0.54f) * config.patternSize, 0.038f, 0.83f);
            float x = clip.x / clip.w * aspect;
            float y = clip.y / clip.w;
            if (distance < 2.3 && Math.abs(x) < 2 * aspect && Math.abs(y) < 2) {
                x = Mth.clamp(x, -aspect + radius * 0.65f, aspect - radius * 0.65f);
                y = Mth.clamp(y, -1 + radius * 0.65f, 1 - radius * 0.65f);
            }
            if (Math.abs(x) > aspect + radius || Math.abs(y) > 1 + radius) continue;
            visible.add(new Draw(pulse, x, y, radius, phase, alpha, age));
            worldLimit--;
        }

        if (visible.isEmpty()) return;
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().ortho(-aspect, aspect, -1, 1, -10, 10), VertexSorting.ORTHOGRAPHIC_Z);
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder vertices = Tesselator.getInstance().getBuilder();
            vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = visible.size() - 1; i >= 0; i--) {
                drawPattern(visible.get(i), vertices);
            }
            BufferUploader.drawWithShader(vertices.end());

            if (config.soundNames) {
                for (Draw draw : visible) {
                    if (draw.pulse.label == null || draw.alpha < 0.04f) continue;
                    drawName(client.font, buffers, draw);
                }
                buffers.endBatch();
            }
        } finally {
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    private static void drawPattern(Draw draw, BufferBuilder vertices) {
        int color = draw.pulse.tone.rgb;
        for (int arc = 0; arc < 3; arc++) {
            float life = (draw.phase - 0.16f * arc) / 0.66f;
            if (life <= 0 || life >= 1) continue;

            float radius = Mth.lerp(life, 0.33f, 0.76f);
            float opacity = draw.alpha * ease(life / 0.20f) * (1 - ease((life - 0.48f) / 0.52f));
            float sweep = Mth.lerp(ease(life), 0.43f, 0.60f);
            for (int side = 0; side < 2; side++) {
                double middle = Math.PI * side;
                for (int i = 0; i < 14; i++) {
                    double a = middle - sweep + 2 * sweep * i / 14;
                    double b = middle - sweep + 2 * sweep * (i + 1) / 14;
                    stroke(vertices, draw, a, b, radius, radius, 0.052f, color, opacity * 0.24f);
                    stroke(vertices, draw, a, b, radius, radius, 0.020f, color, opacity);
                }
            }
        }

        float radius = ringPoint(draw, 0);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float next = ringPoint(draw, (i + 1) % RING_SEGMENTS);
            double a = i * RING_STEP;
            double b = (i + 1) * RING_STEP;
            stroke(vertices, draw, a, b, radius, next, 0.040f, color, draw.alpha * 0.23f);
            stroke(vertices, draw, a, b, radius, next, 0.013f, color, draw.alpha * 0.83f);
            radius = next;
        }
    }

    private static float ringPoint(Draw draw, int i) {
        double angle = i * RING_STEP;
        double time = draw.age * 15 + (draw.pulse.at & 255) / 29.0;
        double ripple = 0.028 * Math.sin(6 * angle - time)
                + 0.034 * Math.sin(17 * angle + time * 1.3)
                + 0.023 * Math.sin(27 * angle - time * 1.7);
        return 0.86f + 0.08f * ease(draw.phase) + (float) ripple;
    }

    private static float ease(float value) {
        float clamped = Mth.clamp(value, 0, 1);
        return clamped * clamped * (3 - 2 * clamped);
    }

    private static void stroke(BufferBuilder vertices, Draw draw, double a, double b, float from, float to,
                               float width, int color, float alpha) {
        float half = width / 2;
        float cosA = (float) Math.cos(a), sinA = (float) Math.sin(a);
        float cosB = (float) Math.cos(b), sinB = (float) Math.sin(b);
        add(vertices, draw, cosA * (from - half), sinA * (from - half), color, alpha);
        add(vertices, draw, cosA * (from + half), sinA * (from + half), color, alpha);
        add(vertices, draw, cosB * (to + half), sinB * (to + half), color, alpha);
        add(vertices, draw, cosB * (to - half), sinB * (to - half), color, alpha);
    }

    private static void add(BufferBuilder vertices, Draw draw, float x, float y, int rgb, float alpha) {
        vertices.vertex(draw.x + x * draw.radius, draw.y + y * draw.radius, 0)
                .color((rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255, (int) (255 * alpha))
                .endVertex();
    }

    private static void drawName(Font font, MultiBufferSource buffers, Draw draw) {
        Component label = draw.pulse.label;
        int width = font.width(label);
        if (width == 0) return;
        float size = draw.radius * Math.min(0.027f, 0.63f / width);
        float fade = Math.min(1, draw.alpha * 1.16f);
        int color = ((int) (fade * 255) << 24) | draw.pulse.tone.rgb;
        Matrix4f text = new Matrix4f().translation(draw.x, draw.y, 0).scale(size, -size, 1);
        font.drawInBatch(label, -width / 2f, -4f, color, false, text, buffers,
                Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
    }
}
