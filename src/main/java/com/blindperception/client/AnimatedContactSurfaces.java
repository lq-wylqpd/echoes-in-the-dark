package com.blindperception.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

final class AnimatedContactSurfaces {
    private AnimatedContactSurfaces() {}

    static void render(Minecraft client, BlockPos pos, Vec3 eye, ContactSurfaces.ContactArea area, PoseStack poses,
                       MultiBufferSource.BufferSource buffers, float tickDelta) {
        BlockEntity entity = client.level.getBlockEntity(pos);
        if (entity == null) return;
        BlockEntityRenderer<BlockEntity> renderer = client.getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return;

        Map<RenderType, Mesh> layers = new LinkedHashMap<>();
        renderer.render(entity, tickDelta, new PoseStack(),
                layer -> layers.computeIfAbsent(layer, key -> new Mesh(area, key.mode())),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        poses.pushPose();
        poses.translate(pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z);
        for (var layer : layers.entrySet()) {
            if (!layer.getValue().visible.isEmpty()) {
                layer.getValue().draw(poses.last(), buffers.getBuffer(layer.getKey()));
                buffers.endBatch(layer.getKey());
            }
        }
        poses.popPose();
    }

    private record Vertex(float x, float y, float z, int red, int green, int blue, int alpha,
                          float u, float v, int overlayU, int overlayV, int lightU, int lightV,
                          float normalX, float normalY, float normalZ) {}

    /** Model parts have already applied their block-local transforms when they submit vertices. */
    private static final class Mesh implements VertexConsumer {
        private final ContactSurfaces.ContactArea area;
        private final boolean quads;
        private final List<Vertex[]> visible = new ArrayList<>();
        private final Vertex[] pending = new Vertex[4];
        private int index;
        private float x, y, z, u, v, normalX, normalY, normalZ;
        private int red = 255, green = 255, blue = 255, alpha = 255, overlayU, overlayV, lightU, lightV;

        Mesh(ContactSurfaces.ContactArea area, VertexFormat.Mode mode) {
            this.area = area;
            this.quads = mode == VertexFormat.Mode.QUADS;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) x; this.y = (float) y; this.z = (float) z; return this;
        }

        @Override public VertexConsumer color(int red, int green, int blue, int alpha) {
            this.red = red; this.green = green; this.blue = blue; this.alpha = alpha; return this;
        }

        @Override public VertexConsumer uv(float u, float v) { this.u = u; this.v = v; return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { overlayU = u; overlayV = v; return this; }
        @Override public VertexConsumer uv2(int u, int v) { lightU = u; lightV = v; return this; }
        @Override public VertexConsumer normal(float x, float y, float z) {
            normalX = x; normalY = y; normalZ = z; return this;
        }

        @Override public void defaultColor(int red, int green, int blue, int alpha) { color(red, green, blue, alpha); }
        @Override public void unsetDefaultColor() { color(255, 255, 255, 255); }

        @Override
        public void endVertex() {
            if (!quads) return;
            pending[index++] = new Vertex(x, y, z, red, green, blue, alpha, u, v,
                    overlayU, overlayV, lightU, lightV, normalX, normalY, normalZ);
            if (index < pending.length) return;
            index = 0;
            ContactSurfaces.Bounds bounds = new ContactSurfaces.Bounds();
            for (Vertex vertex : pending) {
                bounds.include(vertex.x, vertex.y, vertex.z);
            }
            Direction side = Direction.getNearest(normalX, normalY, normalZ);
            if (area.includes(bounds, side)) {
                visible.add(pending.clone());
            }
        }

        void draw(PoseStack.Pose pose, VertexConsumer buffer) {
            for (Vertex[] quad : visible) {
                for (Vertex v : quad) {
                    buffer.vertex(pose.pose(), v.x, v.y, v.z).color(v.red, v.green, v.blue, v.alpha)
                            .uv(v.u, v.v).overlayCoords(v.overlayU, v.overlayV).uv2(v.lightU, v.lightV)
                            .normal(pose.normal(), v.normalX, v.normalY, v.normalZ).endVertex();
                }
            }
        }
    }
}
