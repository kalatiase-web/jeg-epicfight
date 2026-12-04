package com.chainbinder.client;

import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

/** Small client-only mirror of the bits of server state the renderer needs. */
public final class ClientState {
    /** entity id -> client tick after which we stop drawing chains (refreshed by the server). */
    private static final Map<Integer, Integer> BOUND = new HashMap<>();

    public static int rideVehicleId = -1;
    public static double rideOffY;
    public static double rideOffZ;
    public static double rideOffX;
    public static boolean lastJump;

    public static void setBound(int entityId, boolean bound) {
        if (bound) BOUND.put(entityId, tick() + 60);
        else BOUND.remove(entityId);
    }

    public static boolean isBound(int entityId) {
        Integer until = BOUND.get(entityId);
        if (until == null) return false;
        if (tick() > until) {
            BOUND.remove(entityId);
            return false;
        }
        return true;
    }

    public static void clear() {
        BOUND.clear();
        rideVehicleId = -1;
        lastJump = false;
    }

    private static int tick() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) (mc.level.getGameTime() & 0x3FFFFFFF);
    }

    private ClientState() {}
}
