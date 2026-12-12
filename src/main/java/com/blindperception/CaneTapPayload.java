package com.blindperception;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public record CaneTapPayload(ResourceLocation dimension, int playerId, Vec3 origin) {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BlindPerception.ID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    public static void register() {
        CHANNEL.messageBuilder(CaneTapPayload.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CaneTapPayload::encode)
                .decoder(CaneTapPayload::decode)
                .consumerMainThread(CaneTapPayload::handle)
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, CaneTapPayload msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    static void encode(CaneTapPayload msg, FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.dimension);
        buf.writeVarInt(msg.playerId);
        buf.writeDouble(msg.origin.x);
        buf.writeDouble(msg.origin.y);
        buf.writeDouble(msg.origin.z);
    }

    static CaneTapPayload decode(FriendlyByteBuf buf) {
        return new CaneTapPayload(buf.readResourceLocation(), buf.readVarInt(),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
    }

    static void handle(CaneTapPayload msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> com.blindperception.client.BlindClient.receiveCaneTap(msg));
        ctx.get().setPacketHandled(true);
    }
}
