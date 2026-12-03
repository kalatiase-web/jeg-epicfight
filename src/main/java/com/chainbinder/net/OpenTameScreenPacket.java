package com.chainbinder.net;

import com.chainbinder.tame.Taming;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class OpenTameScreenPacket {
    public final int entityId;
    public final boolean settingsMode;
    public final boolean mountable;
    public final double offY;
    public final double offZ;
    public final boolean follow;
    public final double autoY;
    public final double autoZ;

    public OpenTameScreenPacket(int entityId, boolean settingsMode, boolean mountable,
                                double offY, double offZ, boolean follow, double autoY, double autoZ) {
        this.entityId = entityId;
        this.settingsMode = settingsMode;
        this.mountable = mountable;
        this.offY = offY;
        this.offZ = offZ;
        this.follow = follow;
        this.autoY = autoY;
        this.autoZ = autoZ;
    }

    public static OpenTameScreenPacket firstTime(LivingEntity target) {
        return new OpenTameScreenPacket(target.getId(), false, true,
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target), true,
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target));
    }

    public static OpenTameScreenPacket settings(LivingEntity target) {
        return new OpenTameScreenPacket(target.getId(), true, Taming.isMountable(target),
                Taming.offsetY(target), Taming.offsetZ(target), Taming.follows(target),
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target));
    }

    public OpenTameScreenPacket(FriendlyByteBuf buf) {
        this.entityId = buf.readVarInt();
        this.settingsMode = buf.readBoolean();
        this.mountable = buf.readBoolean();
        this.offY = buf.readDouble();
        this.offZ = buf.readDouble();
        this.follow = buf.readBoolean();
        this.autoY = buf.readDouble();
        this.autoZ = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.entityId);
        buf.writeBoolean(this.settingsMode);
        buf.writeBoolean(this.mountable);
        buf.writeDouble(this.offY);
        buf.writeDouble(this.offZ);
        buf.writeBoolean(this.follow);
        buf.writeDouble(this.autoY);
        buf.writeDouble(this.autoZ);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.chainbinder.client.ClientHooks.openTameScreen(this)));
        ctx.get().setPacketHandled(true);
        return true;
    }
}
