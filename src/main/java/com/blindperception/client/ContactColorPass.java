package com.blindperception.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL30;

public final class ContactColorPass {
    private static ShaderInstance shader;
    private static boolean queued;
    private static TextureTarget copy;

    private ContactColorPass() {}

    static void register(net.minecraftforge.client.event.RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation("blind_perception", "contact_color"),
                    DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to load contact_color shader", e);
        }
    }

    public static void beginShaderReload() {
        // Fabric 1.20.1 can invoke its registration event once per vanilla shader.
        queued = false;
    }

    static void apply(RenderTarget main, float saturation) {
        if (shader == null || saturation >= 1) return;

        int width = main.viewWidth;
        int height = main.viewHeight;
        if (copy == null) {
            copy = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        } else if (copy.width != width || copy.height != height) {
            copy.resize(width, height, Minecraft.ON_OSX);
        }

        // Keep the main depth buffer for the avatar. Only the contact scene's color is copied.
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, width, height,
                GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);

        ShaderInstance previousShader = RenderSystem.getShader();
        int previousTexture = RenderSystem.getShaderTexture(0);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            shader.safeGetUniform("Saturation").set(saturation);
            BufferBuilder vertices = Tesselator.getInstance().getBuilder();
            vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            vertices.vertex(-1, -1, 0).uv(0, 0).endVertex();
            vertices.vertex(1, -1, 0).uv(1, 0).endVertex();
            vertices.vertex(1, 1, 0).uv(1, 1).endVertex();
            vertices.vertex(-1, 1, 0).uv(0, 1).endVertex();
            BufferUploader.drawWithShader(vertices.end());
        } finally {
            RenderSystem.setShaderTexture(0, previousTexture);
            RenderSystem.setShader(() -> previousShader);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    static void close() {
        if (copy != null) {
            copy.destroyBuffers();
            copy = null;
        }
    }
}
