package com.chainbinder.event;

import com.chainbinder.Config;
import com.chainbinder.ability.Combat;
import com.chainbinder.bind.Binding;
import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.ride.RideHandler;
import com.chainbinder.tame.Taming;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

public final class CommonEvents {

    /* ------------------------------------------------------------------ chained + tamed upkeep */

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity instanceof Player) return;

        Binding.tick(entity);

        if (!Taming.isTamed(entity)) return;

        Taming.stripLegacyOwner(entity);

        // the mob was being ridden and the rider is gone (dismount, logout, death): give it back
        if (entity.getPersistentData().getBoolean(Taming.RIDING_FLAG) && !entity.isVehicle()) {
            RideHandler.clearRideState(entity);
        }

        Combat.tick(entity);

        if (entity instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            if (target instanceof Player p && Taming.isOwnedBy(mob, p)) {
                mob.setTarget(null);
                mob.setAggressive(false);
            } else if (target != null && Taming.sameOwner(mob, target)) {
                mob.setTarget(null);
            }

            if (Taming.follows(mob) && !mob.isVehicle() && !Binding.isBound(mob)
                    && mob.getTarget() == null && mob.tickCount % 20 == 0) {
                follow(mob);
            }
        }
    }

    private static void follow(Mob mob) {
        UUID owner = Taming.ownerOf(mob);
        if (owner == null) return;
        Player player = mob.level().getPlayerByUUID(owner);
        if (player == null || player.isSpectator()) return;

        double dist = mob.distanceTo(player);
        int tp = Config.FOLLOW_RANGE.get();
        if (dist > tp) {
            Vec3 behind = player.position().subtract(player.getLookAngle().scale(2.0D));
            mob.moveTo(behind.x, player.getY(), behind.z, mob.getYRot(), mob.getXRot());
            mob.getNavigation().stop();
        } else if (dist > 7.0D) {
            mob.getNavigation().moveTo(player, 1.0D);
        }
    }

    /* ------------------------------------------------------------------ damage rules + revenge */

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        LivingEntity victim = event.getEntity();

        // chained mobs cannot land a hit, even standing inside their hitbox
        if (attacker instanceof LivingEntity && Binding.isBound(attacker)) {
            event.setCanceled(true);
            return;
        }

        // two of your own tames never hurt each other, however the damage was dealt
        if (Config.TAMED_DONT_FIGHT.get() && attacker != null && Taming.sameOwner(attacker, victim)) {
            event.setCanceled(true);
            if (attacker instanceof Mob am) { am.setTarget(null); am.setLastHurtByMob(null); }
            if (victim instanceof Mob vm) { vm.setTarget(null); vm.setLastHurtByMob(null); }
            return;
        }

        // your tamed mobs can never hurt you - this also catches mobs from mods that deal damage
        // directly in their own tick instead of going through the targeting system
        if (Config.TAMED_CANNOT_HURT_OWNER.get() && victim instanceof Player p
                && attacker != null && Taming.isOwnedBy(attacker, p)) {
            event.setCanceled(true);
            return;
        }

        // and you cannot swat your own pet by accident; sneak if you really mean it
        if (Config.OWNER_CANNOT_HURT_TAMED.get() && attacker instanceof Player p
                && Taming.isOwnedBy(victim, p) && !p.isShiftKeyDown()) {
            event.setCanceled(true);
            return;
        }

        if (victim.level().isClientSide()) return;

        // something hit you: every tame in range answers it
        if (victim instanceof Player hurt && attacker instanceof LivingEntity threat
                && Config.DEFEND_OWNER.get()) {
            Combat.dispatch(hurt, threat);
        }

        // you hit something: every tame in range piles on
        if (attacker instanceof Player hitter && Config.RETALIATE.get()
                && !Taming.isOwnedBy(victim, hitter)) {
            Combat.dispatch(hitter, victim);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity newTarget = event.getNewTarget();
        if (newTarget == null) return;
        LivingEntity self = event.getEntity();

        if (newTarget instanceof Player p) {
            if (Taming.isOwnedBy(self, p)) {
                event.setCanceled(true);
                return;
            }
            // it has not touched you yet, but it has decided to: that is enough
            if (!self.level().isClientSide() && Config.DEFEND_OWNER.get()) {
                Combat.dispatch(p, self);
            }
        }
        if (Taming.sameOwner(self, newTarget)) {
            event.setCanceled(true);
            return;
        }
        // it has gone for one of your tames: that tame answers it, once you are clear
        if (!self.level().isClientSide() && Config.DEFEND_OWNER.get()
                && Taming.isTamed(newTarget) && !Taming.isTamed(self)) {
            Combat.dispatchPetThreat(newTarget, self);
        }
        if (Binding.isBound(self)) {
            event.setCanceled(true);
        }
    }

    /* ------------------------------------------------------------------ mounting and settings */

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        if (!player.getItemInHand(event.getHand()).isEmpty()) return;
        if (!Taming.isOwnedBy(target, player)) return;

        if (player.level().isClientSide()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!(player instanceof ServerPlayer sp)) return;

        if (player.isShiftKeyDown()) {
            Net.sendToPlayer(sp, OpenTameScreenPacket.settings(target));
        } else {
            RideHandler.tryMount(sp, target);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /* ------------------------------------------------------------------ riding, after everything */

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel server)) return;

        RideHandler.serverTick(server);

        // catch anything already locked onto a player that never fired a target-change event
        if (server.getGameTime() % 20 == 0) {
            for (ServerPlayer player : server.players()) {
                Combat.sweep(player);
            }
        }
    }

    private CommonEvents() {}
}
