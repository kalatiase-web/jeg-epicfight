package com.chainbinder.ability;

import com.chainbinder.tame.Taming;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Makes a tamed mob use whatever it has.
 *
 * Two routes, because there is no generic "ability" interface in Minecraft:
 *  - a mob you are NOT riding is handed a target, and then uses its own attack goals, which is what
 *    makes this work for mobs from mods this file has never heard of - their own AI fires their own
 *    abilities, breath attacks, spells, summons and all;
 *  - a mob you ARE riding is driven directly, since its AI is switched off while you steer, so we
 *    fire its ranged attack, its special, or its melee swing ourselves.
 */
public final class Abilities {

    private static final double REACH = 64.0D;

    public static void use(ServerPlayer player) {
        LivingEntity mob = pickMob(player);
        if (mob == null) return;

        HitResult look = trace(player);
        LivingEntity target = look instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity le
                ? le : nearestInFront(player, mob);
        Vec3 aim = look.getLocation();

        if (player.getVehicle() == mob) {
            direct(player, mob, target, aim);
        } else if (mob instanceof Mob m) {
            if (target != null && target != player) {
                m.setTarget(target);
                m.setAggressive(true);
                m.setLastHurtByMob(null);
                player.displayClientMessage(Component.translatable("chainbinder.msg.sic",
                        mob.getDisplayName(), target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
            } else {
                direct(player, mob, null, aim);
            }
        }
    }

    /** Clear orders: stop fighting, come back. */
    public static void recall(ServerPlayer player) {
        for (LivingEntity mob : owned(player, 48.0D)) {
            if (mob instanceof Mob m) {
                m.setTarget(null);
                m.setAggressive(false);
                m.getNavigation().stop();
            }
        }
        player.displayClientMessage(Component.translatable("chainbinder.msg.recall")
                .withStyle(ChatFormatting.GRAY), true);
    }

    private static void direct(ServerPlayer player, LivingEntity mob, LivingEntity target, Vec3 aim) {
        Level level = mob.level();
        Vec3 eye = mob.getEyePosition();
        Vec3 dir = aim.subtract(eye).normalize();

        // signature vanilla abilities
        if (mob instanceof Ghast ghast) {
            LargeFireball fb = new LargeFireball(level, ghast, dir.x, dir.y, dir.z, ghast.getExplosionPower());
            fb.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
            level.addFreshEntity(fb);
            level.playSound(null, mob.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return;
        }
        if (mob instanceof Blaze blaze) {
            for (int i = 0; i < 3; i++) {
                SmallFireball fb = new SmallFireball(level, blaze,
                        dir.x + level.random.nextGaussian() * 0.05D, dir.y, dir.z + level.random.nextGaussian() * 0.05D);
                fb.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
                level.addFreshEntity(fb);
            }
            level.playSound(null, mob.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return;
        }
        if (mob instanceof WitherBoss wither) {
            WitherSkull skull = new WitherSkull(level, wither, dir.x, dir.y, dir.z);
            skull.setPos(eye.x + dir.x, eye.y + dir.y, eye.z + dir.z);
            level.addFreshEntity(skull);
            level.playSound(null, mob.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return;
        }
        if (mob instanceof Shulker shulker && target != null) {
            level.addFreshEntity(new ShulkerBullet(level, shulker, target, Direction.Axis.Y));
            level.playSound(null, mob.blockPosition(), SoundEvents.SHULKER_SHOOT, SoundSource.HOSTILE, 2.0F, 1.0F);
            return;
        }
        if (mob instanceof EnderMan) {
            // blink the pair of you to wherever you are looking
            boolean riding = player.getVehicle() == mob;
            mob.teleportTo(aim.x, aim.y, aim.z);
            if (riding) RideHandlerBridge.replace(player, mob);
            level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
            return;
        }
        if (mob instanceof Creeper creeper) {
            if (player.getVehicle() == mob) player.stopRiding();
            creeper.ignite();
            return;
        }

        // anything that can shoot, vanilla or modded, implements this
        if (mob instanceof RangedAttackMob ranged && target != null) {
            ranged.performRangedAttack(target, 1.0F);
            mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            return;
        }

        // otherwise: a straight swing with the mob's own attack damage and effects
        if (mob instanceof Mob m && target != null) {
            double reach = mob.getBbWidth() + 3.0D;
            if (mob.distanceToSqr(target) <= reach * reach) {
                m.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
                m.doHurtTarget(target);
            } else {
                m.setTarget(target);
            }
        }
    }

    private static LivingEntity pickMob(ServerPlayer player) {
        if (player.getVehicle() instanceof LivingEntity veh && Taming.isOwnedBy(veh, player)) return veh;
        List<LivingEntity> mine = owned(player, 32.0D);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : mine) {
            double d = e.distanceToSqr(player);
            if (d < bestDist) { bestDist = d; best = e; }
        }
        return best;
    }

    private static List<LivingEntity> owned(ServerPlayer player, double range) {
        AABB box = player.getBoundingBox().inflate(range);
        return player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && Taming.isOwnedBy(e, player) && e.isAlive());
    }

    private static HitResult trace(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));

        EntityHitResult entityHit = null;
        double closest = REACH * REACH;
        AABB search = player.getBoundingBox().expandTowards(player.getLookAngle().scale(REACH)).inflate(2.0D);
        for (Entity e : player.level().getEntities(player, search,
                e -> e instanceof LivingEntity && e.isPickable() && !Taming.isOwnedBy(e, player) && e != player)) {
            var clip = e.getBoundingBox().inflate(0.3D).clip(eye, end);
            if (clip.isPresent()) {
                double d = eye.distanceToSqr(clip.get());
                if (d < closest) { closest = d; entityHit = new EntityHitResult(e, clip.get()); }
            }
        }
        if (entityHit != null) return entityHit;

        BlockHitResult block = player.level().clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return block;
    }

    private static LivingEntity nearestInFront(Player player, LivingEntity mob) {
        Vec3 look = player.getLookAngle();
        AABB box = player.getBoundingBox().expandTowards(look.scale(32.0D)).inflate(6.0D);
        LivingEntity best = null;
        double bestDot = 0.35D;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e != mob && e.isAlive() && !Taming.isOwnedBy(e, player))) {
            Vec3 to = e.position().subtract(player.position()).normalize();
            double dot = to.dot(look);
            if (dot > bestDot) { bestDot = dot; best = e; }
        }
        return best;
    }

    private Abilities() {}
}
