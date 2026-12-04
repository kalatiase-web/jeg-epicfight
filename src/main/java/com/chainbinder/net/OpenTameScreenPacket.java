package com.chainbinder.net;

import com.chainbinder.ride.RideHandler;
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
    public final int flight;
    public final boolean guard;
    public final boolean autoFlies;
    public final double offX;
    public final float seatYaw;

    public OpenTameScreenPacket(int entityId, boolean settingsMode, boolean mountable,
                                double offY, double offZ, boolean follow, double autoY, double autoZ,
                                int flight, boolean guard, boolean autoFlies, double offX, float seatYaw) {
        this.entityId = entityId;
        this.settingsMode = settingsMode;
        this.mountable = mountable;
        this.offY = offY;
        this.offZ = offZ;
        this.follow = follow;
        this.autoY = autoY;
        this.autoZ = autoZ;
        this.flight = flight;
        this.guard = guard;
        this.autoFlies = autoFlies;
        this.offX = offX;
        this.seatYaw = seatYaw;
    }

    public static OpenTameScreenPacket firstTime(LivingEntity target) {
        return new OpenTameScreenPacket(target.getId(), false, true,
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target), true,
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target),
                Taming.FLIGHT_AUTO, true, RideHandler.autoFlight(target), 0.0D, 0.0F);
    }

    public static OpenTameScreenPacket settings(LivingEntity target) {
        return new OpenTameScreenPacket(target.getId(), true, Taming.isMountable(target),
                Taming.offsetY(target), Taming.offsetZ(target), Taming.follows(target),
                Taming.autoOffsetY(target), Taming.autoOffsetZ(target),
                Taming.flightMode(target), Taming.guards(target), RideHandler.autoFlight(target),
                Taming.offsetX(target), Taming.seatYaw(target));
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
        this.flight = buf.readVarInt();
        this.guard = buf.readBoolean();
        this.autoFlies = buf.readBoolean();
        this.offX = buf.readDouble();
        this.seatYaw = buf.readFloat();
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
        buf.writeVarInt(this.flight);
        buf.writeBoolean(this.guard);
        buf.writeBoolean(this.autoFlies);
        buf.writeDouble(this.offX);
        buf.writeFloat(this.seatYaw);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.chainbinder.client.ClientHooks.openTameScreen(this)));
        ctx.get().setPacketHandled(true);
        return true;
    }
}
