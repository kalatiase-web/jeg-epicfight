package com.chainbinder.bind;

import com.chainbinder.Config;
import com.chainbinder.tame.Taming;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Everything about "chained in place". State lives in the entity's own Forge persistent data so it
 * survives chunk unloads, world reloads and works on any mob from any mod without needing a mixin.
 */
public final class Binding {
    private static final String BOUND_UNTIL = "chainbinder_bound_until";
    private static final String PREV_NO_AI = "chainbinder_prev_noai";
    private static final String PREV_NO_GRAV = "chainbinder_prev_nograv";
    private static final String CHAIN_RGB = "chainbinder_chain_rgb";
    private static final String ANCHOR_X = "chainbinder_anchor_x";
    private static final String ANCHOR_Y = "chainbinder_anchor_y";
    private static final String ANCHOR_Z = "chainbinder_anchor_z";

    /** Can the pulse touch this entity at all? */
    public static boolean canBind(LivingEntity e, Player caster) {
        if (e == null || !e.isAlive() || e instanceof Player) return false;
        if (e.isSpectator()) return false;
        if (!Config.BIND_BOSSES.get() && (e instanceof EnderDragon || e instanceof WitherBoss)) return false;
        // leave the caster's own pets alone, there is no point freezing your own mount
        return !Taming.isOwnedBy(e, caster);
    }

    public static boolean isBound(Entity e) {
        if (e == null) return false;
        CompoundTag d = e.getPersistentData();
        return d.contains(BOUND_UNTIL) && e.level().getGameTime() < d.getLong(BOUND_UNTIL);
    }

    public static void bind(LivingEntity e, int ticks, Vec3 anchor, int colour) {
        CompoundTag d = e.getPersistentData();
        long until = e.level().getGameTime() + ticks;

        if (!d.contains(BOUND_UNTIL)) {
            // first time: remember what we are about to override so we can hand it back exactly
            d.putBoolean(PREV_NO_GRAV, e.isNoGravity());
            if (e instanceof Mob mob) {
                d.putBoolean(PREV_NO_AI, mob.isNoAi());
                mob.setNoAi(true);
                mob.setAggressive(false);
                mob.getNavigation().stop();
            }
            if (Config.HOLD_IN_AIR.get()) e.setNoGravity(true);
        }
        if (d.getLong(BOUND_UNTIL) < until) d.putLong(BOUND_UNTIL, until);
        d.putInt(CHAIN_RGB, colour);
        if (anchor != null) {
            d.putDouble(ANCHOR_X, anchor.x);
            d.putDouble(ANCHOR_Y, anchor.y);
            d.putDouble(ANCHOR_Z, anchor.z);
        }
    }

    public static void release(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        if (!d.contains(BOUND_UNTIL)) return;
        if (e instanceof Mob mob) mob.setNoAi(d.getBoolean(PREV_NO_AI));
        e.setNoGravity(d.getBoolean(PREV_NO_GRAV));
        d.remove(BOUND_UNTIL);
        d.remove(PREV_NO_AI);
        d.remove(PREV_NO_GRAV);
        d.remove(ANCHOR_X);
        d.remove(ANCHOR_Y);
        d.remove(ANCHOR_Z);
        d.remove(CHAIN_RGB);
        if (!e.level().isClientSide()) {
            com.chainbinder.net.Net.sendToTracking(e, new com.chainbinder.net.BoundStatePacket(e.getId(), false, 0));
        }
    }

    /** Called every tick for every living entity on the server. */
    public static void tick(LivingEntity e) {
        CompoundTag d = e.getPersistentData();
        if (!d.contains(BOUND_UNTIL)) return;

        if (e.level().getGameTime() >= d.getLong(BOUND_UNTIL)) {
            release(e);
            return;
        }

        // Pin it. Mobs from other mods often move themselves in their own tick instead of through the
        // goal system, so zeroing motion every tick is what actually makes this reliable.
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = false;
        e.setJumping(false);
        if (e instanceof Mob mob) {
            mob.setZza(0.0F);
            mob.setXxa(0.0F);
            mob.setYya(0.0F);
            mob.setSpeed(0.0F);
            mob.getNavigation().stop();
            mob.setAggressive(false);
            if (!mob.isNoAi()) mob.setNoAi(true);
        }
    }

    public static int chainColour(Entity e) {
        CompoundTag d = e.getPersistentData();
        return d.contains(CHAIN_RGB) ? d.getInt(CHAIN_RGB) : 0xA7D8FF;
    }

    public static Vec3 anchorOf(Entity e) {
        CompoundTag d = e.getPersistentData();
        if (!d.contains(ANCHOR_X)) return null;
        return new Vec3(d.getDouble(ANCHOR_X), d.getDouble(ANCHOR_Y), d.getDouble(ANCHOR_Z));
    }

    private Binding() {}
}
