package com.chainbinder.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sent to the rider so the client seats the player in exactly the same spot the server does.
 * Without this the camera and the server position drift apart and riding looks wrong.
 */
public class RideOffsetPacket {
    public final int vehicleId;
    public final double offY;
    public final double offZ;
    public final double offX;

    public RideOffsetPacket(int vehicleId, double offY, double offZ, double offX) {
        this.vehicleId = vehicleId;
        this.offY = offY;
        this.offZ = offZ;
        this.offX = offX;
    }

    public RideOffsetPacket(FriendlyByteBuf buf) {
        this.vehicleId = buf.readVarInt();
        this.offY = buf.readDouble();
        this.offZ = buf.readDouble();
        this.offX = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.vehicleId);
        buf.writeDouble(this.offY);
        buf.writeDouble(this.offZ);
        buf.writeDouble(this.offX);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.chainbinder.client.ClientHooks.setRideOffset(this.vehicleId, this.offY, this.offZ, this.offX)));
        ctx.get().setPacketHandled(true);
        return true;
    }
}
