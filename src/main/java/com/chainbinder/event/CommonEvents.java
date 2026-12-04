package com.chainbinder.event;

import com.chainbinder.Config;
import com.chainbinder.ability.Combat;
import com.chainbinder.bind.Binding;
import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.ride.RideHandler;
import com.chainbinder.tame.Targets;
import com.chainbinder.tame.Taming;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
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
            // No target goals means it can never decide to come for you on its own.
            if (Config.STRIP_TARGET_GOALS.get()) Targets.stripTargetGoals(mob);

            LivingEntity target = mob.getTarget();
            boolean unwanted = Targets.unwanted(mob, target);

            // Stand it down rather than blanking the target: see Targets for why that matters.
            if (unwanted && !Taming.follows(mob)) {
                Targets.standDown(mob);
            } else if (unwanted) {
                mob.setAggressive(false);
            }

            if (Taming.follows(mob) && !mob.isVehicle() && !Binding.isBound(mob)
                    && (target == null || unwanted) && mob.tickCount % 20 == 0) {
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
            if (attacker instanceof Mob am) { am.setLastHurtByMob(null); Targets.standDown(am); }
            if (victim instanceof Mob vm) { vm.setLastHurtByMob(null); Targets.standDown(vm); }
            return;
        }

        // your tamed mobs can never hurt you - this also catches mobs from mods that deal damage
        // directly in their own tick instead of going through the targeting system
        if (Config.TAMED_CANNOT_HURT_OWNER.get() && victim instanceof Player p) {
            Entity direct = event.getSource().getDirectEntity();
            if ((attacker != null && Taming.isOwnedBy(attacker, p))
                    || (direct != null && Taming.isOwnedBy(direct, p))) {
                event.setCanceled(true);
                return;
            }
            // An area attack that names nobody, with one of your tames swinging nearby: that is
            // its move catching you by accident, which is the one way they could still kill you.
            if (Config.IMMUNE_TO_PET_AOE.get() && attacker == null && direct == null
                    && !environmental(event.getSource()) && tameFightingNear(p)) {
                event.setCanceled(true);
                return;
            }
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

    /**
     * Keeping a tame off its owner, without ever cancelling the event.
     *
     * This used to cancel the target change outright, and that is what crashed Terramity's Super
     * Sniffer. Mob.setTarget fires this event synchronously, and plenty of mods - MCreator ones
     * especially - are generated as "set my target, then use getTarget()" in the same breath, with
     * no null check in between. Cancel the set and the very next line dereferences null.
     *
     * So: never cancel. Point the mob at a real threat instead where there is one, and otherwise
     * let the set stand - it is cleared at the start of the next tick, before any AI reads it, and
     * a tame can never damage its owner regardless.
     */
    /** Damage the world deals you regardless of any mob: never blocked. */
    private static boolean environmental(DamageSource source) {
        return source.is(DamageTypes.FALL) || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.DROWN) || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.DRY_OUT) || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH);
    }

    private static boolean tameFightingNear(Player owner) {
        AABB box = owner.getBoundingBox().inflate(24.0D);
        return !owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && Taming.isOwnedBy(m, owner)).isEmpty();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity newTarget = event.getNewTarget();
        if (newTarget == null) return;
        LivingEntity self = event.getEntity();
        if (self.level().isClientSide()) return;

        if (newTarget instanceof Player p) {
            if (Taming.isOwnedBy(self, p)) {
                if (Targets.isFragile(self)) return;   // hands off: it reads its own target raw
                LivingEntity instead = nearbyThreat(self, p);
                if (instead != null) event.setNewTarget(instead);
                return;
            }
            // it has not touched you yet, but it has decided to: that is enough
            if (Config.DEFEND_OWNER.get()) {
                Combat.dispatch(p, self);
            }
            return;
        }

        if (Taming.sameOwner(self, newTarget)) {
            if (Targets.isFragile(self)) return;
            // two of yours squaring up: give them something better to do if anything is around
            UUID owner = Taming.ownerOf(self);
            Player player = owner == null ? null : self.level().getPlayerByUUID(owner);
            LivingEntity instead = player == null ? null : nearbyThreat(self, player);
            if (instead != null) event.setNewTarget(instead);
            return;
        }

        // it has gone for one of your tames: that tame answers it, once you are clear
        if (Config.DEFEND_OWNER.get() && Taming.isTamed(newTarget) && !Taming.isTamed(self)) {
            Combat.dispatchPetThreat(newTarget, self);
        }
    }

    /** Something this tame could legitimately be pointed at instead of its owner or a sibling. */
    private static LivingEntity nearbyThreat(LivingEntity pet, Player owner) {
        AABB box = pet.getBoundingBox().inflate(24.0D);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity candidate : pet.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != pet && e != owner && e.isAlive() && !(e instanceof Player)
                        && !Taming.isOwnedBy(e, owner)
                        && (e instanceof net.minecraft.world.entity.monster.Enemy
                        || (e instanceof Mob m && m.getTarget() == owner)))) {
            double d = candidate.distanceToSqr(pet);
            if (d < bestDist) {
                bestDist = d;
                best = candidate;
            }
        }
        return best;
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
