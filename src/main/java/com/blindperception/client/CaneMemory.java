package com.blindperception.client;

import com.blindperception.BlindPerception;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CaneMemory {
    private static final int RAYS_PER_TICK = 1024;
    private static final int MAX_PROBES = 1024;
    private static final long WAVE_NANOS = 330_000_000;
    private static final long CREATURE_LIFETIME = 5_000_000_000L;   // 记忆保留 5 秒
    private static final long CREATURE_FADE = 1_200_000_000L;       // 最后 1.2 秒淡出
    private static final long CREATURE_UPLOAD_INTERVAL = 50_000_000L;
    private static final ResourceLocation FOCUS_ITEM = new ResourceLocation("focus", "focus");
    private static final int FOCUS_SCAN_INTERVAL = 12;
    private static final int FOCUS_RAYS = 720;
    private static final int FOCUS_RAYS_PER_TICK = 192;
    private static final int FOCUS_MAX_PROBES = 192;
    private static final double FOCUS_SPREAD = 26.0;
    private static final ArrayDeque<CaneScan> scans = new ArrayDeque<>();
    private static CaneScan focusScan;
    private static int focusCooldown;
    private static final LinkedHashMap<CanePatch, Point> memory = new LinkedHashMap<>();
    private static final Map<CanePatch, Point> creatures = new HashMap<>();
    private static final Map<ResourceLocation, int[]> texturePalettes = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ResourceLocation, int[]> eldest) {
            return size() > 128;
        }
    };
    /** 复用同一个取色器：每次新建都会重新解包贴图，非常吃内存。 */
    private static ScanColors sharedColors;
    private static final long[] revealTimes = new long[BlindClient.CONFIG.caneMemoryLimit];
    private static ClientLevel level;
    private static LocalPlayer player;
    private static VertexBuffer mesh;
    private static VertexBuffer creatureMesh;
    private static Vec3 meshOrigin;
    private static Vec3 creatureMeshOrigin;
    private static int visibleCount;
    private static int visibleCreatures;
    private static long nextCreatureUpload;
    private static long nextCreatureChange = Long.MAX_VALUE;
    private static int revealIndex;
    private static int revealCount;
    private static int nextCaneProbe;
    private static int nextFocusProbe;
    private static boolean dirty;
    private static boolean creaturesDirty;

    private record Point(CaneScan.Mark mark, long revealAt, long expiresAt) {}

    private CaneMemory() {}

    static void receiveTap(Minecraft client, com.blindperception.CaneTapPayload payload) {
        if (updateContext(client) && player.getId() == payload.playerId() && BlindClient.isBlind()
                && level.dimension().location().equals(payload.dimension())) {
            if (scans.size() < 4) {
                scans.addLast(new CaneScan(client, player, payload.origin(),
                        BlindClient.CONFIG.caneRange, BlindClient.CONFIG.canePointsPerScan, texturePalettes));
            }
        }
    }

    static void reload(ResourceManager resources) {
        scans.clear();
        focusScan = null;
        focusCooldown = 0;
        sharedColors = null;
        texturePalettes.clear();
    }

    private static boolean updateContext(Minecraft client) {
        LocalPlayer current = client.player;
        if (client.level == null || current == null || !current.isAlive()) {
            if (level != null) {
                clear();
                level = null;
                player = null;
            }
            return false;
        }
        if (level != client.level || player != current) {
            clear();
            level = client.level;
            player = current;
        }
        return true;
    }

    static void tick(Minecraft client) {
        if (!updateContext(client)) {
            return;
        }
        long now = System.nanoTime();
        creatures.values().removeIf(point -> {
            if (point.expiresAt() > now) {
                return false;
            }
            memory.remove(point.mark().patch());
            creaturesDirty = true;
            return true;
        });
        boolean scanFocus = !client.isPaused() && BlindClient.isBlind() && !player.isSpectator()
                && (isFocus(player.getMainHandItem()) || isFocus(player.getOffhandItem()));
        if (!scanFocus) {
            focusScan = null;
            focusCooldown = 0;
        }
        if (!scanFocus && scans.isEmpty()) {
            return;
        }
        client.getProfiler().push("blindPerceptionCaneScan");
        try {
            int budget = RAYS_PER_TICK;
            if (scanFocus) {
                budget -= tickFocus(client);
            }
            while (budget > 0 && !scans.isEmpty()) {
                CaneScan scan = scans.getFirst();
                if (scan.needsProbes()) {
                    scan.setProbes(probesFor(scan, false));
                }
                budget -= scan.advance(player, budget);
                if (scan.isComplete()) {
                    store(scans.removeFirst());
                }
            }
        } finally {
            client.getProfiler().pop();
        }
    }

    private static boolean isFocus(ItemStack stack) {
        return !stack.isEmpty() && FOCUS_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static int tickFocus(Minecraft client) {
        if (focusCooldown > 0) {
            focusCooldown--;
        }
        if (focusScan == null) {
            if (focusCooldown > 0) {
                return 0;
            }
            Vec3 origin = player.getEyePosition().subtract(0.0, 0.28, 0.0);
            focusScan = new CaneScan(client, player, origin, BlindClient.CONFIG.caneRange + 4,
                    FOCUS_RAYS, player.getLookAngle(), FOCUS_SPREAD, texturePalettes);
            focusScan.setProbes(probesFor(focusScan, true));
            focusCooldown = FOCUS_SCAN_INTERVAL;
        }
        int spent = focusScan.advance(player, FOCUS_RAYS_PER_TICK);
        if (focusScan.isComplete()) {
            store(focusScan);
            focusScan = null;
        }
        return spent;
    }

    private static List<CaneScan.Mark> probesFor(CaneScan scan, boolean focus) {
        var candidates = new ArrayList<CaneScan.Mark>();
        var states = new HashMap<BlockPos, BlockState>();
        for (Point point : memory.values()) {
            CaneScan.Mark mark = point.mark();
            if (!scan.canProbe(mark.position())) {
                continue;
            }
            CaneScan.BlockSource source = mark.block();
            if (source == null) {
                candidates.add(mark);
                continue;
            }
            BlockState current = states.computeIfAbsent(source.position(), pos ->
                    level.hasChunkAt(pos) ? level.getBlockState(pos) : null);
            if (current != null && current != source.state()) {
                candidates.add(mark);
            }
        }
        int limit = focus ? FOCUS_MAX_PROBES : MAX_PROBES;
        // Rotate through the backlog so occluded marks cannot starve the other candidates.
        int nextProbe = 0;
        if (candidates.size() > limit) {
            int start = (focus ? nextFocusProbe : nextCaneProbe) % candidates.size();
            var batch = new ArrayList<CaneScan.Mark>(limit);
            for (int i = 0; i < limit; i++) {
                batch.add(candidates.get((start + i) % candidates.size()));
            }
            nextProbe = (start + limit) % candidates.size();
            candidates = batch;
        }
        if (focus) {
            nextFocusProbe = nextProbe;
        } else {
            nextCaneProbe = nextProbe;
        }
        return candidates;
    }

    private static void store(CaneScan scan) {
        long now = System.nanoTime();
        for (CaneScan.Mark old : scan.erased()) {
            Point current = memory.get(old.patch());
            // A concurrent sweep may have replaced this mark after the probe was scheduled.
            if (current != null && current.mark() == old) {
                remove(old.patch());
            }
        }
        int order = 0;
        int total = Math.max(1, scan.hits().size());
        for (CaneScan.Mark hit : scan.hits()) {
            Point previous = memory.get(hit.patch());
            if (previous != null && !hit.isCreature() && hit.block().equals(previous.mark().block())) {
                continue;
            }
            if (previous == null && memory.size() == BlindClient.CONFIG.caneMemoryLimit) {
                remove(memory.keySet().iterator().next());
            }
            long observed = scan.uniformTiming()
                    ? now + (long) ((order++ / (double) total) * 520_000_000L)
                    : now + (long) (scan.relativeDistance(hit.position()) * WAVE_NANOS);
            if (hit.isCreature()) {
                boolean alreadySeen = previous != null && previous.mark().isCreature();
                Point point = alreadySeen
                        ? new Point(previous.mark(), Math.min(observed, previous.revealAt()), observed + CREATURE_LIFETIME)
                        : new Point(hit, observed, observed + CREATURE_LIFETIME);
                memory.put(hit.patch(), point);
                creatures.put(hit.patch(), point);
                creaturesDirty = true;
                dirty |= previous != null && !alreadySeen;
            } else {
                creaturesDirty |= creatures.remove(hit.patch()) != null;
                memory.put(hit.patch(), new Point(hit, observed, Long.MAX_VALUE));
                dirty = true;
            }
        }
    }

    private static final it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap<net.minecraft.world.entity.LivingEntity> lastReveal
            = new it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap<>();

    /** 生物发出声音时，在它身上随机撒点，让玩家"听见"轮廓。density: 1=叫声 0.4=脚步 */
    static void revealFromSound(net.minecraft.world.entity.LivingEntity entity, float density) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !BlindClient.isBlind()) return;
        long now = System.nanoTime();
        if (lastReveal.size() > 64) lastReveal.clear();
        if (now - lastReveal.getLong(entity) < 450_000_000L) return;
        lastReveal.put(entity, now);

        net.minecraft.world.phys.AABB bounds = entity.getBoundingBox();
        if (sharedColors == null) sharedColors = new ScanColors(client, texturePalettes);
        ScanColors colors = sharedColors;
        var random = client.level.random;

        int max = Math.round(26 * density);
        int count = 8 + random.nextInt(Math.max(4, max));
        int n = 0;
        for (int k = 0; k < count; k++) {
            // 随机挑一个面，面上随机取点，带抖动
            net.minecraft.core.Direction face = net.minecraft.core.Direction.values()[random.nextInt(6)];
            double u = random.nextDouble();
            double v = random.nextDouble();
            double jitter = 0.35;   // 让点散开，不要网格状
            if (random.nextBoolean()) u = Math.min(0.98, Math.max(0.02, u + (random.nextDouble() - 0.5) * jitter));
            if (random.nextBoolean()) v = Math.min(0.98, Math.max(0.02, v + (random.nextDouble() - 0.5) * jitter));
            Vec3 pos = pointOnFace(bounds, face, u, v);
            // 让一部分点略微离开表面，避免看起来像贴膜
            if (random.nextFloat() < 0.25f) {
                pos = pos.add((random.nextDouble() - 0.5) * 0.08,
                              (random.nextDouble() - 0.5) * 0.08,
                              (random.nextDouble() - 0.5) * 0.08);
            }
            CanePatch patch = CanePatch.at(pos, face, bounds);
            if (memory.containsKey(patch)) continue;
            int rgb = colors.entity(entity, n++ + random.nextInt(16));
            // 颜色抖动，避免整只生物一个色
            int r = Math.max(0, Math.min(255, ((rgb >> 16) & 0xFF) + random.nextInt(25) - 12));
            int g = Math.max(0, Math.min(255, ((rgb >> 8) & 0xFF) + random.nextInt(25) - 12));
            int b = Math.max(0, Math.min(255, (rgb & 0xFF) + random.nextInt(25) - 12));
            int jittered = (r << 16) | (g << 8) | b;
            long life = CREATURE_LIFETIME + (long) ((random.nextDouble() - 0.5) * 1_200_000_000L);
            Point point = new Point(new CaneScan.Mark(pos, jittered, patch, null), now, now + life);
            if (memory.size() == BlindClient.CONFIG.caneMemoryLimit) {
                remove(memory.keySet().iterator().next());
            }
            memory.put(patch, point);
            creatures.put(patch, point);
            creaturesDirty = true;
        }
        if (creatures.size() > 12_000) {
            var it = creatures.keySet().iterator();
            while (it.hasNext() && creatures.size() > 10_000) {
                CanePatch key = it.next();
                it.remove();
                memory.remove(key);
            }
        }
    }

    private static Vec3 pointOnFace(net.minecraft.world.phys.AABB b, net.minecraft.core.Direction face, double u, double v) {
        double x, y, z;
        switch (face.getAxis()) {
            case X -> {
                x = face.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? b.maxX : b.minX;
                y = b.minY + (b.maxY - b.minY) * v;
                z = b.minZ + (b.maxZ - b.minZ) * u;
            }
            case Y -> {
                y = face.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? b.maxY : b.minY;
                x = b.minX + (b.maxX - b.minX) * u;
                z = b.minZ + (b.maxZ - b.minZ) * v;
            }
            default -> {
                z = face.getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? b.maxZ : b.minZ;
                x = b.minX + (b.maxX - b.minX) * u;
                y = b.minY + (b.maxY - b.minY) * v;
            }
        }
        return new Vec3(x, y, z);
    }

    private static void remove(CanePatch patch) {
        Point point = memory.remove(patch);
        if (point != null) {
            if (point.mark().isCreature()) {
                creatures.remove(patch);
                creaturesDirty = true;
            } else {
                dirty = true;
            }
        }
    }

    static void render(Minecraft client, Camera camera, PoseStack poses) {
        if (!updateContext(client) || memory.isEmpty() || BlindClient.CONFIG.caneBrightness == 0) {
            return;
        }
        var shader = GameRenderer.getPositionColorShader();
        if (shader == null) {
            return;
        }
        client.getProfiler().push("blindPerceptionCanePoints");
        try {
            Vec3 eye = camera.getPosition();
            long now = System.nanoTime();
            if (dirty) {
                upload(eye, now);
            }
            while (revealIndex < revealCount && revealTimes[revealIndex] <= now) {
                visibleCount++;
                revealIndex++;
            }
            if (creatures.isEmpty()) {
                visibleCreatures = 0;
            } else if (now >= nextCreatureUpload && (creaturesDirty || now >= nextCreatureChange)) {
                uploadCreatures(eye, now);
            }
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            try {
                if (visibleCount > 0) {
                    Matrix4f view = new Matrix4f(poses.last().pose()).translate((float) (meshOrigin.x - eye.x),
                            (float) (meshOrigin.y - eye.y), (float) (meshOrigin.z - eye.z));
                    draw(mesh, shader, view, visibleCount);
                }
                if (visibleCreatures > 0) {
                    RenderSystem.depthMask(false);
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    Matrix4f view = new Matrix4f(poses.last().pose()).translate((float) (creatureMeshOrigin.x - eye.x),
                            (float) (creatureMeshOrigin.y - eye.y), (float) (creatureMeshOrigin.z - eye.z));
                    try {
                        draw(creatureMesh, shader, view, visibleCreatures);
                    } finally {
                        RenderSystem.disableBlend();
                    }
                }
            } finally {
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
            }
        } finally {
            client.getProfiler().pop();
        }
    }

    private static void draw(VertexBuffer buffer, ShaderInstance shader, Matrix4f view, int quads) {
        shader.MODEL_VIEW_MATRIX.set(view);
        shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        shader.COLOR_MODULATOR.set(1.0f, 1.0f, 1.0f, 1.0f);
        buffer.bind();
        try {
            shader.apply();
            var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            int count = VertexFormat.Mode.QUADS.indexCount(quads * 4);
            indices.bind(count);
            RenderSystem.drawElements(GL11.GL_TRIANGLES, count, indices.type().asGLType);
        } finally {
            shader.clear();
            VertexBuffer.unbind();
        }
    }

    private static void upload(Vec3 eye, long now) {
        if (mesh == null) {
            mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        }
        meshOrigin = eye;
        visibleCount = 0;
        revealIndex = 0;
        revealCount = 0;
        var vertices = Tesselator.getInstance().getBuilder();
        vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float brightness = BlindClient.CONFIG.caneBrightness;
        var revealing = new ArrayList<Point>();
        for (Point point : memory.values()) {
            if (point.mark().isCreature()) {
                continue;
            }
            if (point.revealAt() > now) {
                revealing.add(point);
            } else {
                writePoint(vertices, point.mark(), eye, brightness, 255);
                visibleCount++;
            }
        }
        // Append the wave in reveal order so each frame can draw a longer prefix of the same buffer.
        revealing.sort(Comparator.comparingLong(Point::revealAt));
        for (Point point : revealing) {
            writePoint(vertices, point.mark(), eye, brightness, 255);
            revealTimes[revealCount++] = point.revealAt();
        }
        mesh.bind();
        mesh.upload(vertices.end());
        VertexBuffer.unbind();
        dirty = false;
    }

    private static void uploadCreatures(Vec3 eye, long now) {
        creatureMeshOrigin = eye;
        nextCreatureUpload = now + CREATURE_UPLOAD_INTERVAL;
        nextCreatureChange = Long.MAX_VALUE;
        creaturesDirty = false;
        var vertices = Tesselator.getInstance().getBuilder();
        vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        visibleCreatures = 0;
        for (Point point : creatures.values()) {
            if (point.revealAt() > now) {
                nextCreatureChange = Math.min(nextCreatureChange, point.revealAt());
                continue;
            }
            int alpha = Math.round(255 * Mth.clamp((point.expiresAt() - now) / (float) CREATURE_FADE, 0, 1));
            if (alpha > 0) {
                nextCreatureChange = Math.min(nextCreatureChange,
                        Math.max(nextCreatureUpload, point.expiresAt() - CREATURE_FADE));
                writePoint(vertices, point.mark(), eye, BlindClient.CONFIG.caneBrightness, alpha);
                visibleCreatures++;
            }
        }
        var data = vertices.endOrDiscardIfEmpty();
        if (data != null) {
            if (creatureMesh == null) {
                creatureMesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            creatureMesh.bind();
            creatureMesh.upload(data);
            VertexBuffer.unbind();
        }
    }

    private static void writePoint(BufferBuilder vertices, CaneScan.Mark point, Vec3 origin, float brightness, int alpha) {
        int rgb = point.rgb();
        point.patch().write(vertices, origin, channel(rgb >> 16, brightness), channel(rgb >> 8, brightness),
                channel(rgb, brightness), alpha);
    }

    private static int channel(int value, float brightness) {
        return Mth.clamp(Math.round((value & 255) * brightness), 0, 255);
    }

    private static void clear() {
        scans.clear();
        focusScan = null;
        focusCooldown = 0;
        sharedColors = null;
        texturePalettes.clear();
        lastReveal.clear();
        memory.clear();
        creatures.clear();
        visibleCount = 0;
        visibleCreatures = 0;
        nextCreatureUpload = 0;
        nextCreatureChange = Long.MAX_VALUE;
        revealIndex = 0;
        revealCount = 0;
        nextCaneProbe = 0;
        nextFocusProbe = 0;
        dirty = false;
        creaturesDirty = false;
    }

    static void close() {
        clear();
        if (mesh != null) {
            mesh.close();
            mesh = null;
        }
        if (creatureMesh != null) {
            creatureMesh.close();
            creatureMesh = null;
        }
    }
}
