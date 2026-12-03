package com.chainbinder.ride;

import com.chainbinder.Config;
import com.chainbinder.bind.Binding;
import com.chainbinder.tame.Taming;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Lets a player ride any mob, steer it, and sit on the part of it that counts as its back.
 */
public final class RideHandler {

    public static boolean isFlyer(LivingEntity mob) {
        if (mob instanceof FlyingMob || mob instanceof Bat) return true;
        if (mob instanceof Mob m && m.getNavigation() instanceof FlyingPathNavigation) return true;
        if (mob.getPersistentData().getBoolean(Taming.RIDING_FLAG)) {
            return mob.getPersistentData().getBoolean(Taming.RIDE_PREV_NO_GRAV);
        }
        return mob.isNoGravity();
    }

    public static boolean isSwimmer(LivingEntity mob) {
        return mob instanceof Mob m && m.getNavigation() instanceof WaterBoundPathNavigation;
    }

    public static boolean tryMount(ServerPlayer player, LivingEntity mob) {
        if (!Taming.isOwnedBy(mob, player)) return false;
        if (!Taming.isMountable(mob)) {
            player.displayClientMessage(Component.translatable("chainbinder.msg.not_mountable",
                    mob.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (mob.isVehicle() || player.isPassenger()) return false;

        Binding.release(mob);

        CompoundTag d = mob.getPersistentData();
        if (!d.getBoolean(Taming.RIDING_FLAG)) {
            d.putBoolean(Taming.RIDING_FLAG, true);
            d.putBoolean(Taming.RIDE_PREV_NO_GRAV, mob.isNoGravity());
            if (mob instanceof Mob m) {
                d.putBoolean(Taming.RIDE_PREV_NO_AI, m.isNoAi());
                m.setNoAi(true);
                m.getNavigation().stop();
                m.setTarget(null);
            }
            if (isFlyer(mob)) mob.setNoGravity(true);
        }

        // force = true, so mobs that normally refuse passengers still take one
        boolean ok = player.startRiding(mob, true);
        if (!ok) {
            clearRideState(mob);
            return false;
        }
        mob.level().playSound(null, mob.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.NEUTRAL, 0.8F, 1.3F);
        com.chainbinder.net.Net.sendToPlayer(player, new com.chainbinder.net.RideOffsetPacket(
                mob.getId(), Taming.offsetY(mob), Taming.offsetZ(mob)));
        return true;
    }

    /** Hand the mob its own brain back. */
    public static void clearRideState(LivingEntity mob) {
        CompoundTag d = mob.getPersistentData();
        if (!d.getBoolean(Taming.RIDING_FLAG)) return;
        if (mob instanceof Mob m) m.setNoAi(d.getBoolean(Taming.RIDE_PREV_NO_AI));
        mob.setNoGravity(d.getBoolean(Taming.RIDE_PREV_NO_GRAV));
        d.remove(Taming.RIDING_FLAG);
        d.remove(Taming.RIDE_PREV_NO_AI);
        d.remove(Taming.RIDE_PREV_NO_GRAV);
    }

    /** Called at the end of every server level tick. */
    public static void serverTick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            Entity vehicle = player.getVehicle();
            if (vehicle instanceof LivingEntity mob && Taming.isOwnedBy(mob, player)) {
                steer(player, mob);
                place(player, mob);
            }
        }
    }

    /**
     * Movement. The vanilla client already sends its movement input whenever the player is a
     * passenger, so xxa / zza / jumping are filled in server side for free - the same route horses
     * use - and this works for any mob without touching the mob's own code.
     */
    private static void steer(Player player, LivingEntity mob) {
        float forward = player.zza;
        float strafe = player.xxa;

        mob.setYRot(player.getYRot());
        mob.yRotO = mob.getYRot();
        mob.setYHeadRot(player.getYRot());
        if (mob instanceof Mob m) {
            m.yBodyRot = player.getYRot();
            m.setTarget(null);
        }
        mob.setXRot(player.getXRot() * 0.35F);

        boolean flyer = isFlyer(mob);
        boolean swimming = isSwimmer(mob) && mob.isInWater();
        double base = mob.getAttribute(Attributes.MOVEMENT_SPEED) != null
                ? mob.getAttributeValue(Attributes.MOVEMENT_SPEED) : 0.25D;
        double speed = base * 2.2D * (flyer || swimming ? Config.FLY_SPEED.get() : Config.RIDE_SPEED.get());
        speed = Math.max(0.08D, Math.min(1.4D, speed));

        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 side = new Vec3(-look.z, 0.0D, look.x);
        Vec3 flat = look.scale(forward).add(side.scale(strafe));
        if (flat.lengthSqr() > 1.0E-4D) flat = flat.normalize().scale(speed);
        else flat = Vec3.ZERO;

        Vec3 current = mob.getDeltaMovement();

        if (flyer || swimming) {
            // pitch flies you up and down, jump key climbs, sneak is reserved for dismounting
            double vertical = 0.0D;
            if (forward != 0.0F) {
                vertical = -Math.sin(Math.toRadians(player.getXRot())) * speed * forward;
            }
            if (jumpHeld(player)) vertical = speed;
            mob.setDeltaMovement(flat.x, vertical, flat.z);
            mob.setOnGround(false);
            mob.fallDistance = 0.0F;
        } else {
            double y = current.y;
            boolean wantsJump = jumpHeld(player);
            // auto-hop a one block ledge instead of grinding into it
            if (!wantsJump && mob.horizontalCollision && flat.lengthSqr() > 1.0E-4D) wantsJump = true;
            if (wantsJump && mob.onGround()) {
                double jump = mob.getAttribute(Attributes.JUMP_STRENGTH) != null
                        ? mob.getAttributeValue(Attributes.JUMP_STRENGTH) : 0.42D;
                y = Math.max(0.42D, jump);
                mob.setOnGround(false);
            }
            mob.setDeltaMovement(flat.x, y, flat.z);
        }

        mob.setSpeed((float) speed);
        mob.hasImpulse = true;
    }

    private static boolean jumpHeld(Player player) {
        return player.getPersistentData().getBoolean(com.chainbinder.net.JumpPacket.FLAG);
    }

    /**
     * Put the rider on the mob's back. The offset is worked out from the mob's own collision shape
     * and then whatever the player tuned in the UI, so it lines up on mobs this mod has never seen.
     */
    public static void place(Player player, LivingEntity mob) {
        double offY = Taming.offsetY(mob);
        double offZ = Taming.offsetZ(mob);
        Vec3 forward = Vec3.directionFromRotation(0.0F, mob.getYRot());
        double x = mob.getX() + forward.x * offZ;
        double z = mob.getZ() + forward.z * offZ;
        player.setPos(x, mob.getY() + offY, z);
    }

    private RideHandler() {}
}
