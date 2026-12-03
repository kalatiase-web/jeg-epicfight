package com.chainbinder.net;

import com.chainbinder.ability.Abilities;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class AbilityPacket {
    public static final int USE = 0;
    public static final int RECALL = 1;

    public final int action;

    public AbilityPacket(int action) {
        this.action = action;
    }

    public AbilityPacket(FriendlyByteBuf buf) {
        this.action = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.action);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            if (this.action == RECALL) Abilities.recall(player);
            else Abilities.use(player);
        });
        ctx.get().setPacketHandled(true);
        return true;
    }
}
