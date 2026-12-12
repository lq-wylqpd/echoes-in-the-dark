package com.blindperception.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

public final class Compatibility {
    private static boolean shown;
    private static Boolean maskOverlaysForSession;
    private static boolean shadersOffForSession;
    private static boolean shadersSuspended;
    private static boolean vanillaHands;

    private Compatibility() {}

    public static boolean hideOverlay() {
        boolean enabled = maskOverlaysForSession == null
                ? BlindClient.CONFIG.suppressConflictingOverlays : maskOverlaysForSession;
        return enabled && BlindClient.isBlind();
    }

    public static boolean suppressIrisShaders() {
        return shadersSuspended;
    }

    public static boolean bypassIrisPresentation() {
        return BlindClient.CONFIG.pauseShadersWhileBlind && BlindClient.blackout();
    }

    public static boolean useVanillaHands() {
        return vanillaHands;
    }

    public static void setVanillaHands(boolean enabled) {
        vanillaHands = enabled;
    }

    public static void onTitle(TitleScreen title) {
        if (shown || !BlindClient.CONFIG.compatibilityNotice) return;
        Minecraft client = Minecraft.getInstance();
        client.tell(() -> {
            if (client.screen == title) showNotice(client, title);
        });
    }

    private static void showNotice(Minecraft client, Screen parent) {
        if (shown || !BlindClient.CONFIG.compatibilityNotice) return;
        List<String> mods = new ArrayList<>();
        if (ModList.get().isLoaded("jade")) mods.add("Jade");
        if (ModList.get().isLoaded("torohealth")) mods.add("ToroHealth");
        if (ModList.get().isLoaded("enhancedvisuals")) mods.add("EnhancedVisuals");
        boolean hasOverlays = !mods.isEmpty();
        if (isIrisOrOculusLoaded()) mods.add("Iris/Oculus");
        shown = true;
        if (!mods.isEmpty()) {
            client.setScreen(new Notice(parent, String.join(" · ", mods), hasOverlays));
        }
    }

    static void tick(Minecraft client) {
        if (!shown && client.level != null && client.player != null && client.screen == null) {
            showNotice(client, null);
        }
    }

    private static boolean isIrisOrOculusLoaded() {
        return ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus");
    }

    private static boolean setShadersSuspended(boolean value) {
        if (shadersSuspended == value) {
            return true;
        }
        shadersSuspended = value;
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Method destroy = iris.getDeclaredMethod("destroyEverything");
            Method load = iris.getMethod("loadShaderpack");
            destroy.setAccessible(true);
            destroy.invoke(null);
            load.invoke(null);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            shadersSuspended = !value;
            LoggerFactory.getLogger("blind_perception").warn("Could not switch the Iris runtime shader pipeline", e);
            return false;
        }
    }

    private static final class Notice extends Screen {
        private final Screen parent;
        private final String mods;
        private final boolean hasOverlays;
        private boolean shaderFailure;
        private MultiLineLabel body = MultiLineLabel.EMPTY;

        Notice(Screen parent, String mods, boolean hasOverlays) {
            super(Component.translatable("blind_perception.compat.title"));
            this.parent = parent;
            this.mods = mods;
            this.hasOverlays = hasOverlays;
        }

        @Override
        protected void init() {
            body = MultiLineLabel.create(font, Component.translatable("blind_perception.compat.body"), width - 36);
            int y = height / 2 + 12;
            int x = width / 2 - 107;
            if (hasOverlays) {
                addRenderableWidget(Button.builder(overlayButton(), button -> {
                    boolean current = maskOverlaysForSession == null
                            ? BlindClient.CONFIG.suppressConflictingOverlays : maskOverlaysForSession;
                    maskOverlaysForSession = !current;
                    button.setMessage(overlayButton());
                }).bounds(x, y, 214, 20).build());
                y += 24;
            }
            if (isIrisOrOculusLoaded()) {
                addRenderableWidget(Button.builder(irisButton(), button -> {
                    boolean off = !shadersOffForSession;
                    shaderFailure = !setShadersSuspended(off);
                    if (!shaderFailure) shadersOffForSession = off;
                    button.setMessage(irisButton());
                }).bounds(x, y, 214, 20).build());
                y += 24;
            }
            addRenderableWidget(Button.builder(Component.translatable("gui.done"),
                    button -> onClose()).bounds(x, y, 214, 20).build());
        }

        private Component overlayButton() {
            boolean enabled = maskOverlaysForSession == null
                    ? BlindClient.CONFIG.suppressConflictingOverlays : maskOverlaysForSession;
            return Component.translatable(enabled ? "blind_perception.compat.hud_on" : "blind_perception.compat.hud_off");
        }

        private Component irisButton() {
            return Component.translatable(shadersOffForSession
                    ? "blind_perception.compat.iris_restore" : "blind_perception.compat.iris_off");
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float tickDelta) {
            super.render(graphics, mouseX, mouseY, tickDelta);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 51, 0xffffff);
            graphics.drawCenteredString(font, mods, width / 2, height / 2 - 34, 0xe4cbff);
            body.renderCentered(graphics, width / 2, height / 2 - 18, 10, 0xd8d5de);
            if (shaderFailure) {
                graphics.drawCenteredString(font, Component.translatable("blind_perception.compat.iris_failed"),
                        width / 2, height / 2 - 4, 0xff8278);
            }
        }

        @Override
        public void onClose() {
            if (minecraft != null) minecraft.setScreen(parent);
        }
    }
}
