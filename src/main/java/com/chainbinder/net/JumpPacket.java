package com.chainbinder.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * LivingEntity#jumping is protected, so the jump key is reported straight from the client instead.
 * Only sent when the state actually flips, so it costs a couple of packets per jump.
 */
public class JumpPacket {
    public static final String FLAG = "chainbinder_jump";

    public final boolean jumping;

    public JumpPacket(boolean jumping) {
        this.jumping = jumping;
    }

    public JumpPacket(FriendlyByteBuf buf) {
        this.jumping = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(this.jumping);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            player.getPersistentData().putBoolean(FLAG, this.jumping);
        });
        ctx.get().setPacketHandled(true);
        return true;
    }
}
