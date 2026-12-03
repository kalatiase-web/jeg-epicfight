package com.chainbinder.tame;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Taming data, again stored on the entity itself so it works for any mob from any mod.
 */
public final class Taming {
    private static final String OWNER = "chainbinder_owner";
    private static final String OWNER_NAME = "chainbinder_owner_name";
    private static final String MOUNTABLE = "chainbinder_mountable";
    private static final String OFF_Y = "chainbinder_mount_y";
    private static final String OFF_Z = "chainbinder_mount_z";
    private static final String FOLLOW = "chainbinder_follow";
    public static final String RIDE_PREV_NO_AI = "chainbinder_ride_prev_noai";
    public static final String RIDE_PREV_NO_GRAV = "chainbinder_ride_prev_nograv";
    public static final String RIDING_FLAG = "chainbinder_being_ridden";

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

    public static boolean isMountable(Entity e) {
        return e != null && e.getPersistentData().getBoolean(MOUNTABLE);
    }

    public static boolean follows(Entity e) {
        return e != null && e.getPersistentData().getBoolean(FOLLOW);
    }

    public static double offsetY(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        return d.contains(OFF_Y) ? d.getDouble(OFF_Y) : autoOffsetY(e);
    }

    public static double offsetZ(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        return d.contains(OFF_Z) ? d.getDouble(OFF_Z) : autoOffsetZ(e);
    }

    /**
     * Where "the back" is. There is no reliable way to ask an arbitrary mod's model which bone is a
     * spine, so this reads the mob's collision shape instead: wide-and-low things are quadrupeds and
     * you sit high on them, tall-and-narrow things are bipeds and you sit at shoulder height. The
     * player can nudge both numbers in the UI afterwards, which covers whatever this guesses wrong.
     */
    public static double autoOffsetY(LivingEntity e) {
        float h = e.getBbHeight();
        float w = e.getBbWidth();
        double factor;
        if (w >= h * 1.1F) factor = 0.80D;        // long low body, e.g. a ravager or a spider
        else if (w >= h * 0.7F) factor = 0.74D;   // horse/cow shaped
        else if (h > 3.0F) factor = 0.60D;        // very tall: sit on the shoulders, not the head
        else factor = 0.66D;                      // humanoid
        return Math.max(0.15D, h * factor);
    }

    public static double autoOffsetZ(LivingEntity e) {
        // slightly behind the centre of mass on long bodies, dead centre on compact ones
        float w = e.getBbWidth();
        float h = e.getBbHeight();
        return (w >= h * 1.1F) ? -Math.min(0.6D, w * 0.18D) : 0.0D;
    }

    public static void tame(LivingEntity e, Player owner, boolean mountable, double offY, double offZ, boolean follow) {
        CompoundTag d = e.getPersistentData();
        d.putUUID(OWNER, owner.getUUID());
        d.putString(OWNER_NAME, owner.getGameProfile().getName());
        apply(e, mountable, offY, offZ, follow);
        if (e instanceof Mob mob) {
            mob.setPersistenceRequired();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
    }

    public static void apply(LivingEntity e, boolean mountable, double offY, double offZ, boolean follow) {
        CompoundTag d = e.getPersistentData();
        d.putBoolean(MOUNTABLE, mountable);
        d.putDouble(OFF_Y, offY);
        d.putDouble(OFF_Z, offZ);
        d.putBoolean(FOLLOW, follow);
    }

    public static void untame(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        d.remove(OWNER);
        d.remove(OWNER_NAME);
        d.remove(MOUNTABLE);
        d.remove(OFF_Y);
        d.remove(OFF_Z);
        d.remove(FOLLOW);
        d.remove(RIDING_FLAG);
    }

    private Taming() {}
}
