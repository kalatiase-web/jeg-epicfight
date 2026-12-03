package com.chainbinder.net;

import com.chainbinder.ChainBinder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String PROTOCOL = "1";
    public static SimpleChannel CHANNEL;

    public static void init() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(ChainBinder.MODID, "main"),
                () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

        int id = 0;
        CHANNEL.messageBuilder(OpenTameScreenPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenTameScreenPacket::encode)
                .decoder(OpenTameScreenPacket::new)
                .consumerMainThread(OpenTameScreenPacket::handle)
                .add();

        CHANNEL.messageBuilder(TameChoicePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TameChoicePacket::encode)
                .decoder(TameChoicePacket::new)
                .consumerMainThread(TameChoicePacket::handle)
                .add();

        CHANNEL.messageBuilder(AbilityPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AbilityPacket::encode)
                .decoder(AbilityPacket::new)
                .consumerMainThread(AbilityPacket::handle)
                .add();

        CHANNEL.messageBuilder(JumpPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(JumpPacket::encode)
                .decoder(JumpPacket::new)
                .consumerMainThread(JumpPacket::handle)
                .add();

        CHANNEL.messageBuilder(BoundStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BoundStatePacket::encode)
                .decoder(BoundStatePacket::new)
                .consumerMainThread(BoundStatePacket::handle)
                .add();

        CHANNEL.messageBuilder(RideOffsetPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RideOffsetPacket::encode)
                .decoder(RideOffsetPacket::new)
                .consumerMainThread(RideOffsetPacket::handle)
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void sendToTracking(net.minecraft.world.entity.Entity entity, Object msg) {
        if (CHANNEL != null) CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), msg);
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }

    private Net() {}
}
