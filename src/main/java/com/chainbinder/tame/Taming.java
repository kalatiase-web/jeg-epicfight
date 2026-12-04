package com.chainbinder.tame;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Taming data, stored on the entity itself so it works for any mob from any mod and survives
 * reloads, chunk unloads and being banked inside another mod's storage.
 */
public final class Taming {
    private static final String OWNER = "chainbinder_owner";
    private static final String OWNER_NAME = "chainbinder_owner_name";
    private static final String MOUNTABLE = "chainbinder_mountable";
    private static final String OFF_Y = "chainbinder_mount_y";
    private static final String OFF_Z = "chainbinder_mount_z";
    private static final String OFF_X = "chainbinder_mount_x";
    private static final String FOLLOW = "chainbinder_follow";
    private static final String FLIGHT = "chainbinder_flight";
    private static final String GUARD = "chainbinder_guard";
    private static final String SUBTAME = "chainbinder_subtame";

    /**
     * Mirror of the owner id under the key other pet mods look for when they scan an entity's
     * saved NBT. Writing it means Chain Binder tames turn up in those mods' menus with no
     * dependency in either direction.
     */
    private static final String SHARED_OWNER = "Owner";

    public static final String RIDE_PREV_NO_AI = "chainbinder_ride_prev_noai";
    public static final String RIDE_PREV_NO_GRAV = "chainbinder_ride_prev_nograv";
    public static final String RIDING_FLAG = "chainbinder_being_ridden";
    public static final String VERT_VEL = "chainbinder_vy";
    public static final String ABILITY_UNTIL = "chainbinder_ability_until";
    public static final String ABILITY_CD = "chainbinder_ability_cd";

    /** Flight modes. */
    public static final int FLIGHT_AUTO = 0;
    public static final int FLIGHT_ALWAYS = 1;
    public static final int FLIGHT_NEVER = 2;

    public static boolean isTamed(Entity e) {
        return e != null && e.getPersistentData().hasUUID(OWNER);
    }

    public static UUID ownerOf(Entity e) {
        if (e == null) return null;
        CompoundTag d = e.getPersistentData();
        return d.hasUUID(OWNER) ? d.getUUID(OWNER) : null;
    }

    public static String ownerName(Entity e) {
        return e == null ? "" : e.getPersistentData().getString(OWNER_NAME);
    }

    public static boolean isOwnedBy(Entity e, Player player) {
        if (e == null || player == null) return false;
        UUID owner = ownerOf(e);
        return owner != null && owner.equals(player.getUUID());
    }

    public static boolean sameOwner(Entity a, Entity b) {
        UUID oa = ownerOf(a);
        return oa != null && oa.equals(ownerOf(b));
    }

    public static boolean isMountable(Entity e) {
        return e != null && e.getPersistentData().getBoolean(MOUNTABLE);
    }

    public static boolean follows(Entity e) {
        return e != null && e.getPersistentData().getBoolean(FOLLOW);
    }

    /** Defends the owner: engages anything that threatens them, unprompted. */
    public static boolean guards(Entity e) {
        return e != null && e.getPersistentData().getBoolean(GUARD);
    }

    public static int flightMode(Entity e) {
        return e == null ? FLIGHT_AUTO : e.getPersistentData().getInt(FLIGHT);
    }

    public static double offsetY(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        return d.contains(OFF_Y) ? d.getDouble(OFF_Y) : autoOffsetY(e);
    }

    public static double offsetZ(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        return d.contains(OFF_Z) ? d.getDouble(OFF_Z) : autoOffsetZ(e);
    }

    /** Sideways seat offset, positive to the mob's left. */
    public static double offsetX(LivingEntity e) {
        return e.getPersistentData().getDouble(OFF_X);
    }

    /**
     * First guess at where the back is, from the mob's own collision shape: wide low bodies are
     * quadrupeds and you sit high on them, tall narrow ones are bipeds and you sit at the
     * shoulders. The player then drags the exact spot on the model in the taming UI.
     */
    public static double autoOffsetY(LivingEntity e) {
        float h = e.getBbHeight();
        float w = e.getBbWidth();
        double factor;
        if (w >= h * 1.1F) factor = 0.80D;
        else if (w >= h * 0.7F) factor = 0.74D;
        else if (h > 3.0F) factor = 0.60D;
        else factor = 0.66D;
        return Math.max(0.15D, h * factor);
    }

    public static double autoOffsetZ(LivingEntity e) {
        float w = e.getBbWidth();
        float h = e.getBbHeight();
        return (w >= h * 1.1F) ? -Math.min(0.6D, w * 0.18D) : 0.0D;
    }

    public static void tame(LivingEntity e, Player owner, boolean mountable, double offY, double offZ,
                           double offX, boolean follow, int flight, boolean guard) {
        CompoundTag d = e.getPersistentData();
        d.putUUID(OWNER, owner.getUUID());
        d.putUUID(SHARED_OWNER, owner.getUUID());
        d.putString(OWNER_NAME, owner.getGameProfile().getName());
        apply(e, mountable, offY, offZ, offX, follow, flight, guard);
        if (e instanceof Mob mob) {
            mob.setPersistenceRequired();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
    }

    public static void apply(LivingEntity e, boolean mountable, double offY, double offZ, double offX,
                             boolean follow, int flight, boolean guard) {
        CompoundTag d = e.getPersistentData();
        d.putBoolean(MOUNTABLE, mountable);
        d.putDouble(OFF_Y, offY);
        d.putDouble(OFF_Z, offZ);
        d.putDouble(OFF_X, offX);
        d.putBoolean(FOLLOW, follow);
        d.putInt(FLIGHT, flight);
        d.putBoolean(GUARD, guard);
    }

    /** Something one of your tames summoned mid-fight: yours as well, but not a pet you chose. */
    public static void tameSummon(LivingEntity e, java.util.UUID owner, String ownerName) {
        CompoundTag d = e.getPersistentData();
        d.putUUID(OWNER, owner);
        d.putString(OWNER_NAME, ownerName);
        d.putBoolean(SUBTAME, true);
        d.putBoolean(MOUNTABLE, false);
        d.putBoolean(FOLLOW, false);
        d.putBoolean(GUARD, true);
        if (e instanceof Mob mob) {
            mob.setTarget(null);
            mob.setAggressive(false);
        }
    }

    public static boolean isSubTame(Entity e) {
        return e != null && e.getPersistentData().getBoolean(SUBTAME);
    }

    public static void untame(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        d.remove(OWNER);
        d.remove(SHARED_OWNER);
        d.remove(OWNER_NAME);
        d.remove(MOUNTABLE);
        d.remove(OFF_Y);
        d.remove(OFF_Z);
        d.remove(OFF_X);
        d.remove(FOLLOW);
        d.remove(FLIGHT);
        d.remove(GUARD);
        d.remove(SUBTAME);
        d.remove(RIDING_FLAG);
        d.remove(VERT_VEL);
        d.remove(ABILITY_UNTIL);
    }

    private Taming() {}
}
