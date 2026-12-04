package com.chainbinder.ability;

import com.chainbinder.tame.Taming;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Makes a tamed mob use what it has.
 *
 * There is no generic "ability" interface in Minecraft, so this works three ways and in this
 * order: a known signature attack, anything implementing vanilla's ranged-attack interface, and
 * otherwise the mob's own AI with a target handed to it - which is what makes abilities from mods
 * this file has never heard of fire correctly, since the mod's own goals do the work.
 */
public final class Abilities {

    private static final double REACH = 96.0D;

    public static void use(ServerPlayer player) {
        LivingEntity mob = pickMob(player);
        if (mob == null) {
            player.displayClientMessage(Component.translatable("chainbinder.msg.no_pet")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }

        HitResult look = trace(player);
        LivingEntity target = look instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity le
                ? le : nearestInFront(player, mob);
        if (target == null) target = nearestHostile(player, mob);
        Vec3 aim = target != null
                ? target.getEyePosition()
                : look.getLocation();

        boolean riding = player.getVehicle() == mob;

        if (target != null) {
            Combat.assign(mob, target);
        }

        boolean fired = fire(mob, target, aim);

        if (fired) {
            return;
        }
        if (target != null) {
            // No hard-coded attack for this one. Off the saddle its own AI can run and do whatever
            // it knows; in the saddle it keeps the target but stays under your control.
            if (!riding) Combat.openAbilityWindow(mob, 60);
            player.displayClientMessage(Component.translatable("chainbinder.msg.sic",
                    mob.getDisplayName(), target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        } else {
            player.displayClientMessage(Component.translatable("chainbinder.msg.no_target")
                    .withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** Clear orders: stop fighting. */
    public static void recall(ServerPlayer player) {
        for (LivingEntity mob : owned(player, 48.0D)) {
            if (mob instanceof Mob m) {
                // stand it down without blanking the target other mods may read unguarded
                m.setLastHurtByMob(null);
                com.chainbinder.tame.Targets.standDown(m);
            }
        }
        player.displayClientMessage(Component.translatable("chainbinder.msg.recall")
                .withStyle(ChatFormatting.GRAY), true);
    }

    /** Used by the auto-combat tick: aim at a target the mob already has. */
    public static boolean fireAt(LivingEntity mob, LivingEntity target) {
        return fire(mob, target, target.getEyePosition());
    }

    /**
     * Fires this mob's signature attack. Returns false when there is nothing hard-coded for it,
     * which is the signal to fall back to the mob's own AI.
     */
    public static boolean fire(LivingEntity mob, LivingEntity target, Vec3 aim) {
        Level level = mob.level();
        if (target != null && !mob.isVehicle() && mob instanceof Mob aimer) {
            // face it, or its own ranged attack leaves at whatever angle it happened to be at
            Vec3 toTarget = target.position().subtract(mob.position());
            float yaw = (float) (Math.atan2(toTarget.z, toTarget.x) * (180.0D / Math.PI)) - 90.0F;
            aimer.setYRot(yaw);
            aimer.yBodyRot = yaw;
            aimer.setYHeadRot(yaw);
            aimer.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    target.getEyePosition());
        }
        Vec3 eye = mob.getEyePosition();
        Vec3 dir = aim.subtract(eye);
        if (dir.lengthSqr() < 1.0E-4D) return false;
        dir = dir.normalize();

        if (mob instanceof Ghast ghast) {
            LargeFireball fb = new LargeFireball(level, ghast, dir.x, dir.y, dir.z, ghast.getExplosionPower());
            fb.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
            level.addFreshEntity(fb);
            level.playSound(null, mob.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return true;
        }
        if (mob instanceof Blaze blaze) {
            for (int i = 0; i < 3; i++) {
                SmallFireball fb = new SmallFireball(level, blaze,
                        dir.x + level.random.nextGaussian() * 0.05D, dir.y, dir.z + level.random.nextGaussian() * 0.05D);
                fb.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
                level.addFreshEntity(fb);
            }
            level.playSound(null, mob.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return true;
        }
        if (mob instanceof WitherBoss wither) {
            WitherSkull skull = new WitherSkull(level, wither, dir.x, dir.y, dir.z);
            skull.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
            level.addFreshEntity(skull);
            level.playSound(null, mob.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return true;
        }
        if (mob instanceof Shulker shulker && target != null) {
            level.addFreshEntity(new ShulkerBullet(level, shulker, target, Direction.Axis.Y));
            level.playSound(null, mob.blockPosition(), SoundEvents.SHULKER_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return true;
        }
        if (mob instanceof EnderMan) {
            Player rider = mob.getPassengers().isEmpty() || !(mob.getPassengers().get(0) instanceof Player p)
                    ? null : p;
            mob.teleportTo(aim.x, aim.y, aim.z);
            if (rider != null) com.chainbinder.ride.RideHandler.place(rider, mob, 1.0F);
            level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
            return true;
        }
        if (mob instanceof Creeper creeper) {
            for (Entity passenger : creeper.getPassengers()) {
                if (passenger instanceof Player p) p.stopRiding();
            }
            creeper.ignite();
            return true;
        }

        // anything that can shoot, vanilla or modded. Some implementations read getTarget()
        // internally rather than the argument, so set it first.
        if (mob instanceof RangedAttackMob ranged && target != null) {
            if (mob instanceof Mob m && m.getTarget() != target) m.setTarget(target);
            ranged.performRangedAttack(target, 1.0F);
            mob.swing(InteractionHand.MAIN_HAND, true);
            return true;
        }

        // in melee range: a real swing with this mob's own damage and effects
        if (mob instanceof Mob m && target != null) {
            double reach = mob.getBbWidth() + 3.0D;
            if (mob.distanceToSqr(target) <= reach * reach) {
                m.swing(InteractionHand.MAIN_HAND, true);
                m.doHurtTarget(target);
                return true;
            }
        }
        return false;
    }

    private static LivingEntity pickMob(ServerPlayer player) {
        if (player.getVehicle() instanceof LivingEntity veh && Taming.isOwnedBy(veh, player)) return veh;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : owned(player, 32.0D)) {
            double d = e.distanceToSqr(player);
            if (d < bestDist) { bestDist = d; best = e; }
        }
        return best;
    }

    private static List<LivingEntity> owned(ServerPlayer player, double range) {
        AABB box = player.getBoundingBox().inflate(range);
        return player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && Taming.isOwnedBy(e, player));
    }

    private static HitResult trace(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));

        EntityHitResult entityHit = null;
        double closest = REACH * REACH;
        AABB search = player.getBoundingBox().expandTowards(player.getLookAngle().scale(REACH)).inflate(3.0D);
        for (Entity e : player.level().getEntities(player, search,
                e -> e instanceof LivingEntity && e.isPickable() && e != player
                        && !Taming.isOwnedBy(e, player))) {
            var clip = e.getBoundingBox().inflate(0.4D).clip(eye, end);
            if (clip.isPresent()) {
                double d = eye.distanceToSqr(clip.get());
                if (d < closest) { closest = d; entityHit = new EntityHitResult(e, clip.get()); }
            }
        }
        if (entityHit != null) return entityHit;

        return player.level().clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private static LivingEntity nearestInFront(Player player, LivingEntity mob) {
        Vec3 look = player.getLookAngle();
        AABB box = player.getBoundingBox().expandTowards(look.scale(48.0D)).inflate(8.0D);
        LivingEntity best = null;
        double bestDot = 0.3D;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e != mob && e.isAlive() && !Taming.isOwnedBy(e, player))) {
            Vec3 to = e.position().subtract(player.position()).normalize();
            double dot = to.dot(look);
            if (dot > bestDot) { bestDot = dot; best = e; }
        }
        return best;
    }

    /** Last resort: whatever hostile thing is nearest, so the key always does something. */
    private static LivingEntity nearestHostile(Player player, LivingEntity mob) {
        AABB box = player.getBoundingBox().inflate(24.0D);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e != mob && e.isAlive() && !(e instanceof Player)
                        && !Taming.isOwnedBy(e, player)
                        && (e instanceof net.minecraft.world.entity.monster.Enemy
                        || (e instanceof Mob m && m.getTarget() == player)))) {
            double d = e.distanceToSqr(player);
            if (d < bestDist) { bestDist = d; best = e; }
        }
        return best;
    }

    private Abilities() {}
}
