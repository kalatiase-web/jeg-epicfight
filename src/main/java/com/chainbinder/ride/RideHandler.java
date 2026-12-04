package com.chainbinder.ride;

import com.chainbinder.Config;
import com.chainbinder.bind.Binding;
import com.chainbinder.net.JumpPacket;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Riding any mob.
 *
 * The mob is moved directly with {@link Entity#move} and its own gravity is switched off while
 * ridden. Nothing here goes through the mob's {@code travel()}, which is the whole point: mobs
 * from other mods override travel in ways that silently swallow or overwrite applied motion, and
 * that is why "ride anything" usually works on half a mod list and not the other half.
 *
 * Mobs that already drive themselves from their rider (horses and the like) are left alone.
 */
public final class RideHandler {

    /** Does this mob fly under its own power once we stop applying gravity? */
    public static boolean canFly(LivingEntity mob) {
        int mode = Taming.flightMode(mob);
        if (mode == Taming.FLIGHT_ALWAYS) return true;
        if (mode == Taming.FLIGHT_NEVER) return false;
        return autoFlight(mob);
    }

    public static boolean autoFlight(LivingEntity mob) {
        if (mob instanceof FlyingMob || mob instanceof Bat || mob instanceof FlyingAnimal) return true;
        if (mob instanceof Mob m && m.getNavigation() instanceof FlyingPathNavigation) return true;
        CompoundTag d = mob.getPersistentData();
        if (d.getBoolean(Taming.RIDING_FLAG)) return d.getBoolean(Taming.RIDE_PREV_NO_GRAV);
        return mob.isNoGravity();
    }

    public static boolean isSwimmer(LivingEntity mob) {
        return mob instanceof Mob m && m.getNavigation() instanceof WaterBoundPathNavigation;
    }

    /**
     * A mob that already knows how to fly is flown by its own travel physics: we only feed it a
     * velocity each tick and let its own flight code do the rest. Taking over gravity and position
     * for these is what made flight feel broken.
     */
    public static boolean usesOwnFlight(LivingEntity mob) {
        if (Taming.flightMode(mob) == Taming.FLIGHT_NEVER) return false;
        return autoFlight(mob);
    }

    /** True when vanilla already steers this mob from its rider, so we must not fight it. */
    private static boolean nativeControl(LivingEntity mob, Player player) {
        return mob.getControllingPassenger() == player;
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
            d.putDouble(Taming.VERT_VEL, 0.0D);
            if (mob instanceof Mob m) {
                d.putBoolean(Taming.RIDE_PREV_NO_AI, m.isNoAi());
                m.setNoAi(true);
                m.getNavigation().stop();
                m.setTarget(null);
            }
            if (!usesOwnFlight(mob)) mob.setNoGravity(true);
        }

        // force = true, so mobs that normally refuse passengers still take one
        if (!player.startRiding(mob, true)) {
            clearRideState(mob);
            return false;
        }

        // vanilla handles its own mounts better than we can; step back out of the way
        if (nativeControl(mob, player)) {
            clearRideState(mob);
        }

        mob.level().playSound(null, mob.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.NEUTRAL, 0.8F, 1.3F);
        com.chainbinder.net.Net.sendToPlayer(player, new com.chainbinder.net.RideOffsetPacket(
                mob.getId(), Taming.offsetY(mob), Taming.offsetZ(mob), Taming.offsetX(mob)));
        return true;
    }

    /** Hand the mob its own brain and its own gravity back. */
    public static void clearRideState(LivingEntity mob) {
        CompoundTag d = mob.getPersistentData();
        if (!d.getBoolean(Taming.RIDING_FLAG)) return;
        if (mob instanceof Mob m) m.setNoAi(d.getBoolean(Taming.RIDE_PREV_NO_AI));
        mob.setNoGravity(d.getBoolean(Taming.RIDE_PREV_NO_GRAV));
        d.remove(Taming.RIDING_FLAG);
        d.remove(Taming.RIDE_PREV_NO_AI);
        d.remove(Taming.RIDE_PREV_NO_GRAV);
        d.remove(Taming.VERT_VEL);
    }

    /** Called at the end of every server level tick, after all entities have ticked. */
    public static void serverTick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            Entity vehicle = player.getVehicle();
            if (vehicle instanceof LivingEntity mob && Taming.isOwnedBy(mob, player)) {
                if (!nativeControl(mob, player)) {
                    steer(player, mob);
                    place(player, mob, 1.0F);
                }
            }
        }
    }

    private static boolean jumpHeld(Player player) {
        return player.getPersistentData().getBoolean(JumpPacket.FLAG);
    }

    private static double jumpStrength(LivingEntity mob) {
        return mob.getAttribute(Attributes.JUMP_STRENGTH) != null
                ? Math.max(0.45D, mob.getAttributeValue(Attributes.JUMP_STRENGTH)) : 0.52D;
    }

    /**
     * The speed the mob already walks at, untouched. A mob's movement-speed attribute settles to
     * roughly attribute * 1.25 blocks per tick under vanilla ground friction, so using that keeps a
     * ridden mob at exactly the pace it had before it was tamed.
     */
    private static double speedOf(LivingEntity mob, boolean flying) {
        double base = mob.getAttribute(Attributes.MOVEMENT_SPEED) != null
                ? mob.getAttributeValue(Attributes.MOVEMENT_SPEED) : 0.25D;
        double speed = base * 1.25D * (flying ? Config.FLY_SPEED.get() : Config.RIDE_SPEED.get());
        if (flying) speed = Math.max(0.14D, speed);
        return Math.max(0.03D, Math.min(1.4D, speed));
    }

    private static void steer(Player player, LivingEntity mob) {
        float forward = player.zza;
        float strafe = player.xxa;

        mob.setYRot(player.getYRot());
        mob.yRotO = mob.getYRot();
        mob.setYHeadRot(player.getYRot());
        mob.setXRot(player.getXRot() * 0.35F);
        if (mob instanceof Mob m) {
            m.yBodyRot = player.getYRot();
            m.yHeadRotO = m.getYRot();
            // zero the mob's own movement inputs so no leftover travel() maths doubles us up
            m.setXxa(0.0F);
            m.setZza(0.0F);
            m.setYya(0.0F);
            if (m.getTarget() == player) m.setTarget(null);
            // it may have a target, but it does not get to walk to it while you are on its back
            if (!m.isNoAi()) m.setNoAi(true);
            if (!m.getNavigation().isDone()) m.getNavigation().stop();
        }

        boolean ownFlight = usesOwnFlight(mob);
        boolean swimming = isSwimmer(mob) && mob.isInWater();
        boolean nativePhysics = ownFlight || swimming;
        boolean forcedFlight = !ownFlight && Taming.flightMode(mob) == Taming.FLIGHT_ALWAYS;
        boolean vertical = nativePhysics || forcedFlight;

        double speed = speedOf(mob, vertical);

        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 side = new Vec3(-look.z, 0.0D, look.x);
        Vec3 flat = look.scale(forward).add(side.scale(strafe));
        boolean moving = flat.lengthSqr() > 1.0E-4D;
        flat = moving ? flat.normalize().scale(speed) : Vec3.ZERO;

        double climb = 0.0D;
        if (vertical) {
            if (forward != 0.0F) climb = -Math.sin(Math.toRadians(player.getXRot())) * speed * forward;
            if (jumpHeld(player)) climb = speed;
        }

        CompoundTag d = mob.getPersistentData();

        if (nativePhysics) {
            // hand the velocity to the mob and let its own flight or swim physics carry it
            mob.setNoGravity(d.getBoolean(Taming.RIDE_PREV_NO_GRAV) || mob.isNoGravity());
            mob.setDeltaMovement(flat.x, climb, flat.z);
            mob.hasImpulse = true;
            mob.fallDistance = 0.0F;
            if (ownFlight) mob.setOnGround(false);
            d.putDouble(Taming.VERT_VEL, 0.0D);
            return;
        }

        // our own physics: used for walkers, and for a ground mob you have forced into flight
        mob.setNoGravity(true);
        double vy = d.getDouble(Taming.VERT_VEL);
        if (forcedFlight) {
            vy = climb;
            mob.fallDistance = 0.0F;
        } else {
            vy -= 0.08D;
            if (vy < -1.4D) vy = -1.4D;
            if (mob.onGround()) {
                if (jumpHeld(player) || (mob.horizontalCollision && moving)) vy = jumpStrength(mob);
                else vy = -0.02D;
            }
        }

        mob.move(MoverType.SELF, new Vec3(flat.x, vy, flat.z));

        if (mob.onGround() && vy < 0.0D) vy = 0.0D;
        if (mob.verticalCollision && vy > 0.0D) vy = 0.0D;
        d.putDouble(Taming.VERT_VEL, forcedFlight ? 0.0D : vy);

        mob.setDeltaMovement(Vec3.ZERO);
        mob.hasImpulse = true;
        if (forcedFlight) mob.setOnGround(false);
    }

    /**
     * Seat the rider. The offset is the point the player picked on the mob's model, rotated with
     * the body, plus a stride bob and sway so the rider rides the animal's movement instead of
     * hovering rigidly inside it. The bob is derived from world time and the mob's own ground
     * speed, both of which the client has too, so the camera and the server agree.
     */
    public static void place(Player player, LivingEntity mob, float partialTick) {
        Vec3 seat = seatPos(mob, Taming.offsetY(mob), Taming.offsetZ(mob), Taming.offsetX(mob), partialTick);
        player.setPos(seat.x, seat.y, seat.z);
    }

    /** Shared by the server and the client so the camera and the real position agree. */
    public static Vec3 seatPos(LivingEntity mob, double offY, double offZ, double offX, float partialTick) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, mob.getYRot());
        Vec3 side = new Vec3(-forward.z, 0.0D, forward.x);

        double bob = 0.0D;
        double sway = 0.0D;
        if (Config.RIDE_BOB.get()) {
            double dx = mob.getX() - mob.xOld;
            double dz = mob.getZ() - mob.zOld;
            double groundSpeed = Math.sqrt(dx * dx + dz * dz);
            double amp = Math.min(0.16D, groundSpeed * 1.1D) * Math.max(0.6D, Math.min(2.0D, mob.getBbHeight() * 0.6D));
            if (amp > 0.0005D) {
                double phase = (mob.level().getGameTime() + partialTick) * 0.62D + (mob.getId() % 17) * 0.4D;
                bob = Math.sin(phase) * amp;
                sway = Math.cos(phase * 0.5D) * amp * 0.7D;
            }
        }

        return new Vec3(
                mob.getX() + forward.x * offZ + side.x * (offX + sway),
                mob.getY() + offY + bob + 0.06D,
                mob.getZ() + forward.z * offZ + side.z * (offX + sway));
    }

    private RideHandler() {}
}
