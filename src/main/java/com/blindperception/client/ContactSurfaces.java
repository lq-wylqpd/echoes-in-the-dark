package com.blindperception.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

final class ContactSurfaces {
    private static final Direction[] SIDES = Direction.values();
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    private static final RenderType TRANSLUCENT = RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
    private static final float BRIGHTNESS = 0.94f;
    private static final double EPSILON = 0.001;

    private ContactSurfaces() {}

    static void render(Minecraft client, Camera camera, PoseStack poses, MultiBufferSource.BufferSource buffers,
                       float tickDelta) {
        BlindConfig config = BlindClient.CONFIG;
        AABB body = client.player.getBoundingBox();
        Pose pose = client.player.getPose();
        boolean canReach = config.handReach > 0 && (pose == Pose.STANDING || pose == Pose.CROUCHING);
        double handHeight = body.minY + (pose == Pose.CROUCHING ? 0 : 1);
        AABB hand = canReach ? new AABB(body.minX, handHeight, body.minZ, body.maxX, handHeight, body.maxZ) : null;
        ContactArea area = new ContactArea(body, hand, config.contactReach, config.handReach);
        AABB bodySearch = body.inflate(config.contactReach);
        AABB handSearch = hand == null ? null : hand.inflate(config.handReach, config.contactReach, config.handReach);
        AABB search = handSearch == null ? bodySearch : bodySearch.minmax(handSearch);
        Vec3 eye = camera.getPosition();
        RandomSource random = RandomSource.create(0);
        BlockPos start = BlockPos.containing(search.minX, search.minY - 0.5, search.minZ);
        BlockPos end = BlockPos.containing(search.maxX, search.maxY, search.maxZ);

        for (BlockPos pos : BlockPos.betweenClosed(start, end)) {
            BlockState state = client.level.getBlockState(pos);
            RenderShape shape = state.getRenderShape();
            if (shape == RenderShape.INVISIBLE || !closeToCollision(client, pos, state, bodySearch, handSearch)) {
                continue;
            }
            ContactArea localArea = area.move(-pos.getX(), -pos.getY(), -pos.getZ());
            if (shape == RenderShape.MODEL) {
                renderBlock(client, poses, buffers, eye, localArea, random, pos, state);
            } else if (shape == RenderShape.ENTITYBLOCK_ANIMATED) {
                AnimatedContactSurfaces.render(client, pos, eye, localArea, poses, buffers, tickDelta);
            }
        }
        buffers.endBatch(SOLID);
        buffers.endBatch(TRANSLUCENT);

        if (!config.fluidBoundaries) {
            return;
        }
        BlockPos fluidStart = BlockPos.containing(bodySearch.minX, bodySearch.minY, bodySearch.minZ);
        BlockPos fluidEnd = BlockPos.containing(bodySearch.maxX, bodySearch.maxY, bodySearch.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(fluidStart, fluidEnd)) {
            BlockState state = client.level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (fluid.isEmpty()) {
                continue;
            }
            FluidFaces faces = new FluidFaces(body.move(-pos.getX(), -pos.getY(), -pos.getZ()),
                    config.contactReach, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
            client.getBlockRenderer().renderLiquid(pos, client.level, faces, state, fluid);
            if (faces.visible.isEmpty()) {
                continue;
            }
            poses.pushPose();
            poses.translate(pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z);
            faces.draw(poses.last(), buffers.getBuffer(TRANSLUCENT));
            poses.popPose();
        }
        buffers.endBatch(TRANSLUCENT);
    }

    private static boolean closeToCollision(Minecraft client, BlockPos pos, BlockState state,
                                            AABB bodySearch, AABB handSearch) {
        for (AABB part : state.getCollisionShape(client.level, pos).toAabbs()) {
            AABB bounds = part.move(pos);
            if (bodySearch.intersects(bounds) || handSearch != null && handSearch.intersects(bounds)) {
                return true;
            }
        }
        return false;
    }

    private static void renderBlock(Minecraft client, PoseStack poses, MultiBufferSource.BufferSource buffers,
                                    Vec3 eye, ContactArea area, RandomSource random, BlockPos pos, BlockState state) {
        BakedModel model = client.getBlockRenderer().getBlockModel(state);
        RenderType layer = ItemBlockRenderTypes.getChunkRenderType(state) == RenderType.translucent()
                ? TRANSLUCENT : SOLID;
        long seed = state.getSeed(pos);
        Vec3 offset = state.getOffset(client.level, pos);
        poses.pushPose();
        poses.translate(pos.getX() - eye.x + offset.x, pos.getY() - eye.y + offset.y, pos.getZ() - eye.z + offset.z);
        ContactArea localArea = area.move(-offset.x, -offset.y, -offset.z);

        for (Direction direction : SIDES) {
            if (Block.shouldRenderFace(state, client.level, pos, direction, pos.relative(direction))) {
                random.setSeed(seed);
                for (BakedQuad quad : model.getQuads(state, direction, random)) {
                    drawBlockQuad(quad, poses.last(), buffers, layer, client, state, pos, localArea);
                }
            }
        }
        random.setSeed(seed);
        for (BakedQuad quad : model.getQuads(state, null, random)) {
            drawBlockQuad(quad, poses.last(), buffers, layer, client, state, pos, localArea);
        }
        poses.popPose();
    }

    private static void drawBlockQuad(BakedQuad quad, PoseStack.Pose pose, MultiBufferSource.BufferSource buffers,
                                      RenderType layer, Minecraft client, BlockState state, BlockPos pos, ContactArea area) {
        int[] data = quad.getVertices();
        int stride = data.length / 4;
        Bounds bounds = new Bounds();
        for (int i = 0; i < data.length; i += stride) {
            bounds.include(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]),
                    Float.intBitsToFloat(data[i + 2]));
        }
        if (!area.includes(bounds, quad.getDirection())) {
            return;
        }
        int tint = quad.isTinted() ? client.getBlockColors().getColor(state, client.level, pos, quad.getTintIndex()) : -1;
        float red = ((tint >>> 16) & 255) / 255f * BRIGHTNESS;
        float green = ((tint >>> 8) & 255) / 255f * BRIGHTNESS;
        float blue = (tint & 255) / 255f * BRIGHTNESS;
        buffers.getBuffer(layer).putBulkData(pose, quad, red, green, blue, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }

    record ContactArea(AABB body, AABB hand, double bodyReach, double handReach) {
        ContactArea move(double x, double y, double z) {
            return new ContactArea(body.move(x, y, z), hand == null ? null : hand.move(x, y, z), bodyReach, handReach);
        }

        boolean includes(Bounds bounds, Direction side) {
            if (bounds.touches(body, bodyReach) && bounds.faces(body, side)) {
                return true;
            }

            // Hands can feel the top of a nearby ledge even when it is above the player's feet.
            if (hand == null || side != Direction.UP
                    || Bounds.gap(bounds.minY, bounds.maxY, hand.minY, hand.maxY) > bodyReach + EPSILON) {
                return false;
            }
            double x = Bounds.gap(bounds.minX, bounds.maxX, hand.minX, hand.maxX);
            double z = Bounds.gap(bounds.minZ, bounds.maxZ, hand.minZ, hand.maxZ);
            return x * x + z * z <= handReach * handReach + EPSILON * EPSILON;
        }
    }

    static final class Bounds {
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;

        void include(double x, double y, double z) {
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }

        boolean touches(AABB body, double reach) {
            double x = gap(minX, maxX, body.minX, body.maxX);
            double y = gap(minY, maxY, body.minY, body.maxY);
            double z = gap(minZ, maxZ, body.minZ, body.maxZ);
            return x * x + y * y + z * z <= reach * reach + EPSILON * EPSILON;
        }

        boolean faces(AABB body, Direction side) {
            return switch (side) {
                case UP -> body.minY >= minY - EPSILON;
                case DOWN -> body.maxY <= maxY + EPSILON;
                case EAST -> body.minX >= minX - EPSILON;
                case WEST -> body.maxX <= maxX + EPSILON;
                case SOUTH -> body.minZ >= minZ - EPSILON;
                case NORTH -> body.maxZ <= maxZ + EPSILON;
            };
        }

        private static double gap(double min, double max, double bodyMin, double bodyMax) {
            return Math.max(0, Math.max(bodyMin - max, min - bodyMax));
        }
    }

    private record FluidVertex(float x, float y, float z, float u, float v, int red, int green, int blue) {}

    /** Collects the vanilla liquid mesh one quad at a time so only the touched boundary is drawn. */
    private static final class FluidFaces implements VertexConsumer {
        private final AABB body;
        private final double reach;
        private final int xOrigin, yOrigin, zOrigin;
        private final java.util.List<FluidVertex[]> visible = new java.util.ArrayList<>();
        private final Set<java.util.List<Vec3>> drawnPositions = new HashSet<>();
        private final FluidVertex[] pending = new FluidVertex[4];
        private int index;
        private float x, y, z, u, v;
        private int red, green, blue;

        FluidFaces(AABB body, double reach, int xOrigin, int yOrigin, int zOrigin) {
            this.body = body;
            this.reach = reach;
            this.xOrigin = xOrigin;
            this.yOrigin = yOrigin;
            this.zOrigin = zOrigin;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) (x - xOrigin);
            this.y = (float) (y - yOrigin);
            this.z = (float) (z - zOrigin);
            return this;
        }

        @Override public VertexConsumer color(int red, int green, int blue, int alpha) {
            this.red = red;
            this.green = green;
            this.blue = blue;
            return this;
        }

        @Override public VertexConsumer uv(float u, float v) { this.u = u; this.v = v; return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void defaultColor(int red, int green, int blue, int alpha) {}
        @Override public void unsetDefaultColor() {}

        @Override
        public void endVertex() {
            pending[index++] = new FluidVertex(x, y, z, u, v, red, green, blue);
            if (index != pending.length) {
                return;
            }
            index = 0;
            Bounds bounds = new Bounds();
            for (FluidVertex vertex : pending) {
                bounds.include(vertex.x, vertex.y, vertex.z);
            }
            if (bounds.touches(body, reach)) {
                // The vanilla liquid mesh can contain both windings of a surface.
                var sorted = java.util.Arrays.stream(pending).map(vertex -> new Vec3(vertex.x, vertex.y, vertex.z))
                        .sorted(java.util.Comparator.comparingDouble(Vec3::x)
                                .thenComparingDouble(Vec3::y).thenComparingDouble(Vec3::z)).toList();
                if (drawnPositions.add(sorted)) {
                    visible.add(pending.clone());
                }
            }
        }

        void draw(PoseStack.Pose pose, VertexConsumer buffer) {
            Vec3 center = body.getCenter();
            for (FluidVertex[] quad : visible) {
                FluidVertex a = quad[0], b = quad[1], c = quad[2];
                Vec3 normal = new Vec3(b.x - a.x, b.y - a.y, b.z - a.z)
                        .cross(new Vec3(c.x - a.x, c.y - a.y, c.z - a.z)).normalize();
                if (normal.dot(center.subtract(a.x, a.y, a.z)) < 0) {
                    normal = normal.scale(-1);
                }
                for (FluidVertex vertex : quad) {
                    buffer.vertex(pose.pose(), vertex.x, vertex.y, vertex.z)
                            .color(vertex.red, vertex.green, vertex.blue, 205)
                            .uv(vertex.u, vertex.v).overlayCoords(OverlayTexture.NO_OVERLAY)
                            .uv2(LightTexture.FULL_BRIGHT)
                            .normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z)
                            .endVertex();
                }
            }
        }
    }
}
