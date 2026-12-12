package com.blindperception.client;

import com.blindperception.mixin.SpriteContentsAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class ScanColors {
    private static final int TRANSPARENT = -1;
    private static final int[] UNKNOWN_ENTITY = {0xb8a99a};
    private static final int PALETTE_GRID = 32;
    private static final double FACE_EPSILON = 1e-5;

    record BlockInk(int rgb, CanePatch patch, BlockState state) {}

    private final Minecraft client;
    private final CollisionContext collisionContext;
    private final RandomSource random = RandomSource.create(0);
    private final Map<BlockPos, BlockSample> blocks = new HashMap<>();
    private final Map<SpriteContents, Integer> firstFrames = new IdentityHashMap<>();
    private final Map<LivingEntity, int[]> entityPalettes = new WeakHashMap<>();
    private final Map<ResourceLocation, int[]> texturePalettes;

    ScanColors(Minecraft client, Map<ResourceLocation, int[]> texturePalettes) {
        this.client = client;
        this.texturePalettes = texturePalettes;
        collisionContext = CollisionContext.of(client.player);
    }

    BlockInk block(BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = client.level.getBlockState(pos);
        BlockSample block = blocks.get(pos);
        if (block == null || block.state != state) {
            block = new BlockSample(pos.immutable(), state);
            blocks.put(block.pos, block);
        }
        Vec3 local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        Direction face = hit.getDirection();
        int rgb = block.colorAt(local.subtract(block.offset), face);
        if (rgb < 0) {
            return null;
        }
        AABB bounds = block.boundsAt(local, face).move(pos);
        return new BlockInk(rgb, CanePatch.at(hit.getLocation(), face, bounds), state);
    }

    int entity(LivingEntity entity, int ray) {
        int[] palette = entityPalettes.computeIfAbsent(entity, this::entityPalette);
        return palette[Math.floorMod(Mth.murmurHash3Mixer(ray), palette.length)];
    }

    private int[] entityPalette(LivingEntity entity) {
        var renderer = client.getEntityRenderDispatcher().getRenderer(entity);
        int[] colors = texturePalettes.computeIfAbsent(renderer.getTextureLocation(entity), this::readPalette);
        if (colors.length == 0 && entity instanceof Player) {
            colors = texturePalettes.computeIfAbsent(DefaultPlayerSkin.getDefaultSkin(entity.getUUID()), this::readPalette);
        }
        return colors.length == 0 ? UNKNOWN_ENTITY : colors;
    }

    private int[] readPalette(ResourceLocation texture) {
        try (var stream = client.getResourceManager().open(texture); var image = NativeImage.read(stream)) {
            int width = Math.min(PALETTE_GRID, image.getWidth());
            int height = Math.min(PALETTE_GRID, image.getHeight());
            int[] palette = new int[width * height];
            int count = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int texel = image.getPixelRGBA((2 * x + 1) * image.getWidth() / (2 * width),
                            (2 * y + 1) * image.getHeight() / (2 * height));
                    if ((texel >>> 24) >= 128) {
                        palette[count++] = toRgb(texel);
                    }
                }
            }
            return Arrays.copyOf(palette, count);
        } catch (IOException e) {
            return new int[0];
        }
    }

    private int spriteColor(TextureAtlasSprite sprite, double u, double v) {
        SpriteContents contents = sprite.contents();
        NativeImage image = ((SpriteContentsAccessor) contents).blindPerception$getOriginalImage();
        int width = contents.width();
        int height = contents.height();
        int framesPerRow = image.getWidth() / width;
        int frameCount = framesPerRow * (image.getHeight() / height);
        // Vanilla reports 1 for a static sprite; only animated sheets have frame offsets.
        int frame = frameCount == 1 ? 0 : firstFrames.computeIfAbsent(contents, key ->
                key.getUniqueFrames().filter(index -> index >= 0 && index < frameCount).findFirst().orElse(0));
        int x = Mth.clamp((int) (u * width), 0, width - 1) + frame % framesPerRow * width;
        int y = Mth.clamp((int) (v * height), 0, height - 1) + frame / framesPerRow * height;
        int texel = image.getPixelRGBA(x, y);
        return (texel >>> 24) > 0 ? toRgb(texel) : TRANSPARENT;
    }

    // NativeImage stores ABGR. The memory mesh uses RGB.
    private static int toRgb(int abgr) {
        return (abgr & 255) << 16 | abgr & 0xff00 | (abgr >> 16) & 255;
    }

    private static int tint(int rgb, int tint) {
        int red = (rgb >> 16 & 255) * (tint >> 16 & 255) / 255;
        int green = (rgb >> 8 & 255) * (tint >> 8 & 255) / 255;
        int blue = (rgb & 255) * (tint & 255) / 255;
        return red << 16 | green << 8 | blue;
    }

    private final class BlockSample {
        private final BlockPos pos;
        private final BlockState state;
        private final BakedModel model;
        private final Vec3 offset;
        private final Map<Direction, List<Face>> sides = new EnumMap<>(Direction.class);
        private final List<Face> general;
        private final List<AABB> outline;
        private final Map<Integer, Integer> tints = new HashMap<>();

        BlockSample(BlockPos pos, BlockState state) {
            this.pos = pos;
            this.state = state;
            model = client.getBlockRenderer().getBlockModel(state);
            offset = state.getOffset(client.level, pos);
            general = faces(null);
            outline = state.getShape(client.level, pos, collisionContext).toAabbs();
        }

        AABB boundsAt(Vec3 hit, Direction face) {
            Direction.Axis axis = face.getAxis();
            for (AABB box : outline) {
                double plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(axis) : box.min(axis);
                if (Math.abs(hit.get(axis) - plane) <= FACE_EPSILON
                        && hit.x >= box.minX - FACE_EPSILON && hit.x <= box.maxX + FACE_EPSILON
                        && hit.y >= box.minY - FACE_EPSILON && hit.y <= box.maxY + FACE_EPSILON
                        && hit.z >= box.minZ - FACE_EPSILON && hit.z <= box.maxZ + FACE_EPSILON) {
                    return box;
                }
            }
            // Some outline shapes supply an interaction face that differs from their visible box.
            return new AABB(0, 0, 0, 1, 1, 1);
        }

        private List<Face> faces(Direction side) {
            random.setSeed(state.getSeed(pos));
            List<Face> quads = new ArrayList<>();
            for (BakedQuad quad : model.getQuads(state, side, random)) {
                quads.add(new Face(quad));
            }
            return quads;
        }

        int colorAt(Vec3 position, Direction side) {
            List<Face> culled = sides.computeIfAbsent(side, this::faces);
            double nearest = 0.55;
            int color = TRANSPARENT;
            boolean hasSurface = false;
            for (List<Face> faces : List.of(culled, general)) {
                for (Face face : faces) {
                    Sample sample = face.sample(position);
                    if (sample == null || sample.depth() > nearest + 1e-5) {
                        continue;
                    }
                    hasSurface = true;
                    int rgb = spriteColor(face.sprite, sample.u(), sample.v());
                    if (rgb >= 0) {
                        nearest = sample.depth();
                        int tint = tints.computeIfAbsent(face.tintIndex, index ->
                                index < 0 ? -1 : client.getBlockColors().getColor(state, client.level, pos, index));
                        color = tint(rgb, tint);
                    }
                }
            }
            if (hasSurface) {
                return color;
            }
            // Animated block entities and models with nonstandard geometry expose a particle sprite.
            double u = side.getAxis() == Direction.Axis.X ? position.z : position.x;
            double v = side.getAxis() == Direction.Axis.Y ? position.z : 1 - position.y;
            return spriteColor(model.getParticleIcon(), u, v);
        }
    }

    private record TexVertex(Vec3 position, double u, double v) {}
    private record Sample(double depth, double u, double v) {}

    private static final class Face {
        private final TextureAtlasSprite sprite;
        private final int tintIndex;
        private final Triangle first;
        private final Triangle second;

        Face(BakedQuad quad) {
            sprite = quad.getSprite();
            tintIndex = quad.getTintIndex();
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            TexVertex[] vertices = new TexVertex[4];
            for (int i = 0; i < vertices.length; i++) {
                int index = i * stride;
                Vec3 position = new Vec3(Float.intBitsToFloat(data[index]), Float.intBitsToFloat(data[index + 1]),
                        Float.intBitsToFloat(data[index + 2]));
                double u = (Float.intBitsToFloat(data[index + 4]) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
                double v = (Float.intBitsToFloat(data[index + 5]) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
                vertices[i] = new TexVertex(position, u, v);
            }
            first = new Triangle(vertices[0], vertices[1], vertices[2]);
            second = new Triangle(vertices[0], vertices[2], vertices[3]);
        }

        Sample sample(Vec3 position) {
            Sample sample = first.sample(position);
            return sample != null ? sample : second.sample(position);
        }
    }

    private static final class Triangle {
        private final TexVertex a, b, c;
        private final Vec3 ab, ac, normal;
        private final double uu, uv, vv, det;

        Triangle(TexVertex a, TexVertex b, TexVertex c) {
            this.a = a;
            this.b = b;
            this.c = c;
            ab = b.position().subtract(a.position());
            ac = c.position().subtract(a.position());
            normal = ab.cross(ac).normalize();
            uu = ab.dot(ab);
            uv = ab.dot(ac);
            vv = ac.dot(ac);
            det = uu * vv - uv * uv;
        }

        Sample sample(Vec3 position) {
            if (det <= 1e-12) {
                return null;
            }
            Vec3 delta = position.subtract(a.position());
            // Coordinates of the perpendicular projection onto the model triangle.
            double du = delta.dot(ab);
            double dv = delta.dot(ac);
            double wb = (vv * du - uv * dv) / det;
            double wc = (uu * dv - uv * du) / det;
            double wa = 1 - wb - wc;
            if (wa < -1e-5 || wb < -1e-5 || wc < -1e-5) {
                return null;
            }
            return new Sample(Math.abs(delta.dot(normal)), wa * a.u() + wb * b.u() + wc * c.u(),
                    wa * a.v() + wb * b.v() + wc * c.v());
        }
    }
}
