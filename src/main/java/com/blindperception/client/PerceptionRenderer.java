package com.blindperception.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;

public final class PerceptionRenderer {
    private static final boolean CUSTOM_PLAYER_MODEL =
            ModList.get().isLoaded("yes_steve_model") || ModList.get().isLoaded("ysm");
    private static boolean drawingSelf;
    private static boolean drawingFirstPersonBody;

    private PerceptionRenderer() {}

    public static boolean drawingFirstPersonBody() {
        return drawingFirstPersonBody;
    }

    public static boolean drawingSelf() {
        return drawingSelf;
    }

    public static void render(Camera camera, PoseStack poses, float tickDelta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !BlindClient.isBlind()) {
            return;
        }

        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        if (BlindClient.CONFIG.blackout) {
            // Keep the modded world render lifecycle intact, then replace its output before hands and HUD.
            client.getMainRenderTarget().bindWrite(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            FogRenderer.setupNoFog();
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        if (BlindClient.CONFIG.contactSurfaces && BlindClient.CONFIG.blackout) {
            ContactSurfaces.render(client, camera, poses, buffers, tickDelta);
            ContactColorPass.apply(client.getMainRenderTarget(), BlindClient.CONFIG.contactSaturation);
        }
        CaneMemory.render(client, camera, poses);
        if (BlindClient.CONFIG.playerModel && BlindClient.CONFIG.blackout) {
            renderSelf(client, camera, poses, tickDelta, buffers);
        }
        SoundPatterns.render(client, camera, poses, buffers);
    }

    private static void renderSelf(Minecraft client, Camera camera, PoseStack poses, float tickDelta,
                                   MultiBufferSource.BufferSource buffers) {
        LocalPlayer player = client.player;
        if (player.isSpectator() || player.isInvisible()) {
            return;
        }
        Vec3 eye = camera.getPosition();
        EntityRenderer<? super LocalPlayer> renderer = client.getEntityRenderDispatcher().getRenderer(player);
        Vec3 offset = renderer.getRenderOffset(player, tickDelta);
        boolean firstPerson = !camera.isDetached();
        try (var bodyPass = firstPerson ? FirstPersonCompatibility.begin(player, tickDelta) : null) {
            if (bodyPass != null) {
                offset = offset.add(bodyPass.offset());
            } else if (firstPerson && CUSTOM_PLAYER_MODEL) {
                return; // Custom heads can fill the camera without the model's first-person hook.
            } else if (firstPerson && (player.isSwimming() || player.isFallFlying())) {
                // In horizontal poses the camera sits ahead of the head and body.
                offset = offset.add(player.getLookAngle().multiply(-0.18, 0, -0.18));
            } else if (firstPerson) {
                offset = offset.add(Vec3.directionFromRotation(0, player.getYRot()).scale(-0.19));
            }
            poses.pushPose();
            poses.translate(Mth.lerp(tickDelta, player.xOld, player.getX()) - eye.x + offset.x,
                    Mth.lerp(tickDelta, player.yOld, player.getY()) - eye.y + offset.y,
                    Mth.lerp(tickDelta, player.zOld, player.getZ()) - eye.z + offset.z);
            drawingSelf = true;
            drawingFirstPersonBody = firstPerson;
            try {
                renderer.render(player, Mth.rotLerp(tickDelta, player.yRotO, player.getYRot()), tickDelta,
                        poses, buffers, LightTexture.FULL_BRIGHT);
                buffers.endBatch();
            } finally {
                drawingFirstPersonBody = false;
                drawingSelf = false;
                poses.popPose();
            }
        }
    }
}
