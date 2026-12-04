package com.chainbinder.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Tells nearby clients that a mob is chained, so they can draw the chains on it. */
public class BoundStatePacket {
    public final int entityId;
    public final boolean bound;
    public final int colour;

    public BoundStatePacket(int entityId, boolean bound, int colour) {
        this.entityId = entityId;
        this.bound = bound;
        this.colour = colour;
    }

    public BoundStatePacket(FriendlyByteBuf buf) {
        this.entityId = buf.readVarInt();
        this.bound = buf.readBoolean();
        this.colour = buf.readInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.entityId);
        buf.writeBoolean(this.bound);
        buf.writeInt(this.colour);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.chainbinder.client.ClientHooks.setBound(this.entityId, this.bound, this.colour)));
        ctx.get().setPacketHandled(true);
        return true;
    }
}
