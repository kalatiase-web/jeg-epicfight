package com.chainbinder.client;

import com.chainbinder.net.OpenTameScreenPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Entry points called from packet handlers. Client classes only, never touched by the server. */
public final class ClientHooks {

    public static void openTameScreen(OpenTameScreenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(packet.entityId);
        if (!(e instanceof LivingEntity target)) return;
        mc.setScreen(new TameScreen(target, packet));
    }

    public static void setBound(int entityId, boolean bound, int colour) {
        ClientState.setBound(entityId, bound, colour);
    }

    public static void setRideOffset(int vehicleId, double offY, double offZ, double offX, float seatYaw) {
        ClientState.rideVehicleId = vehicleId;
        ClientState.rideOffY = offY;
        ClientState.rideOffZ = offZ;
        ClientState.rideOffX = offX;
        ClientState.rideYaw = seatYaw;
    }

    private ClientHooks() {}
}
