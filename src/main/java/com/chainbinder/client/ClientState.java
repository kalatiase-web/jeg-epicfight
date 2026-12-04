package com.chainbinder.client;

import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

/** Small client-only mirror of the bits of server state the renderer needs. */
public final class ClientState {
    /** entity id -> client tick after which we stop drawing chains (refreshed by the server). */
    private static final Map<Integer, Integer> BOUND = new HashMap<>();
    /** When each mob was first seen chained, so the chains can grow out of the ground. */
    private static final Map<Integer, Integer> SINCE = new HashMap<>();
    /** What colour each mob's chains came out in: the colour of the staff that bound it. */
    private static final Map<Integer, Integer> COLOUR = new HashMap<>();

    public static int rideVehicleId = -1;
    public static double rideOffY;
    public static double rideOffZ;
    public static double rideOffX;
    public static float rideYaw;
    public static boolean lastJump;

    public static void setBound(int entityId, boolean bound, int colour) {
        if (bound) {
            SINCE.putIfAbsent(entityId, tick());
            BOUND.put(entityId, tick() + 60);
            COLOUR.put(entityId, colour);
        } else {
            BOUND.remove(entityId);
            SINCE.remove(entityId);
            COLOUR.remove(entityId);
        }
    }

    public static int colourOf(int entityId) {
        Integer c = COLOUR.get(entityId);
        return c == null ? 0xA7D8FF : c;
    }

    /** Ticks since the chains took hold of this mob. */
    public static int boundFor(int entityId) {
        Integer since = SINCE.get(entityId);
        return since == null ? 0 : Math.max(0, tick() - since);
    }

    public static boolean isBound(int entityId) {
        Integer until = BOUND.get(entityId);
        if (until == null) return false;
        if (tick() > until) {
            BOUND.remove(entityId);
            SINCE.remove(entityId);
            COLOUR.remove(entityId);
            return false;
        }
        return true;
    }

    public static void clear() {
        BOUND.clear();
        SINCE.clear();
        COLOUR.clear();
        rideVehicleId = -1;
        lastJump = false;
    }

    private static int tick() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) (mc.level.getGameTime() & 0x3FFFFFFF);
    }

    private ClientState() {}
}
