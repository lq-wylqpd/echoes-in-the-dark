package com.blindperception.client;

import com.blindperception.BlindPerception;
import com.blindperception.Blindness;
import com.blindperception.CaneTapPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod.EventBusSubscriber(modid = BlindPerception.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BlindClient {
    static final BlindConfig CONFIG = BlindConfig.load();

    static {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft client = Minecraft.getInstance();
            Compatibility.tick(client);
            SoundPatterns.tick(client);
            CaneMemory.tick(client);
        });
        modBus.addListener(ContactColorPass::register);
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) CaneMemory::reload));
        MinecraftForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> {
            ContactColorPass.close();
            CaneMemory.close();
        });
    }

    public static void receiveCaneTap(CaneTapPayload payload) {
        CaneMemory.receiveTap(Minecraft.getInstance(), payload);
    }

    public static boolean isBlind() {
        return Blindness.isBlind(Minecraft.getInstance().player);
    }

    public static boolean blackout() {
        return CONFIG.blackout && isBlind();
    }
}
