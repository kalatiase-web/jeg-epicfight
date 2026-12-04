package com.chainbinder.ability;

import com.chainbinder.Config;
import com.chainbinder.bind.Binding;
import com.chainbinder.ride.RideHandler;
import com.chainbinder.tame.Taming;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Makes tamed mobs fight for you: they go after whatever you hit and whatever decides to come for
 * you, they all focus the threat standing closest to you, and they keep using their own attacks on
 * it whether or not you are riding them.
 */
public final class Combat {

    private static List<LivingEntity> petsOf(Player owner) {
        AABB box = owner.getBoundingBox().inflate(Config.DEFEND_RANGE.get());
        return owner.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != owner && e.isAlive() && Taming.isOwnedBy(e, owner));
    }

    private static boolean validThreat(LivingEntity threat, Player owner) {
        return threat != null && threat.isAlive() && threat != owner
                && !(threat instanceof Player) && !Taming.isOwnedBy(threat, owner);
    }

    /**
     * One threat has shown itself. Every tame in range is pointed at whichever threat is nearest
     * to you - including ones they were already fighting - so they all focus the same thing
     * instead of each wandering off after a different mob.
     */
    public static void dispatch(Player owner, LivingEntity threat) {
        if (owner == null || owner.level().isClientSide()) return;
        if (!validThreat(threat, owner)) return;

        List<LivingEntity> pets = petsOf(owner);
        if (pets.isEmpty()) return;

        LivingEntity best = threat;
        double bestDist = threat.distanceToSqr(owner);

        for (LivingEntity pet : pets) {
            if (!(pet instanceof Mob mob)) continue;
            LivingEntity current = mob.getTarget();
            if (!validThreat(current, owner)) continue;
            double d = current.distanceToSqr(owner);
            if (d < bestDist) {
                bestDist = d;
                best = current;
            }
        }

        for (LivingEntity pet : pets) {
            assign(pet, best);
        }
    }

    /** Point one tame at one target and make sure it is in a state to act on it. */
    public static void assign(LivingEntity pet, LivingEntity threat) {
        if (!(pet instanceof Mob mob) || threat == null || pet == threat) return;
        if (Binding.isBound(mob)) return;
        if (Taming.sameOwner(mob, threat)) return;

        // a mob left with its AI switched off by an interrupted ride can never fight; fix it here
        if (mob.isNoAi() && !mob.isVehicle()) {
            RideHandler.clearRideState(mob);
            if (mob.isNoAi()) mob.setNoAi(false);
        }

        if (mob.getTarget() != threat) mob.setTarget(threat);
        mob.setAggressive(true);
        mob.setLastHurtByMob(threat);

        // while you are steering it, its AI is off - hand it back briefly so the mob's own
        // ability goals get to run too, then it goes back under your control
        if (mob.isVehicle()) openAbilityWindow(mob, 100);
    }

    /** Temporarily restores a ridden mob's AI so its own abilities can fire. */
    public static void openAbilityWindow(LivingEntity mob, int ticks) {
        CompoundTag d = mob.getPersistentData();
        long until = mob.level().getGameTime() + ticks;
        if (d.getLong(Taming.ABILITY_UNTIL) < until) d.putLong(Taming.ABILITY_UNTIL, until);
        if (mob instanceof Mob m && m.isNoAi()) m.setNoAi(false);
    }

    /** Runs every tick for a tamed mob: manages the window above and keeps the fight going. */
    public static void tick(LivingEntity pet) {
        CompoundTag d = pet.getPersistentData();
        if (d.contains(Taming.ABILITY_UNTIL)
                && pet.level().getGameTime() >= d.getLong(Taming.ABILITY_UNTIL)) {
            d.remove(Taming.ABILITY_UNTIL);
            if (pet.isVehicle() && pet instanceof Mob m
                    && d.getBoolean(Taming.RIDING_FLAG) && !m.isNoAi()) {
                m.setNoAi(true);
            }
        }

        if (!(pet instanceof Mob mob) || !Config.AUTO_ABILITY.get()) return;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;
        if (mob.distanceToSqr(target) > 64.0D * 64.0D) return;

        long now = pet.level().getGameTime();
        if (now < d.getLong(Taming.ABILITY_CD)) return;

        // Fire the mob's own attack ourselves. A mob you are riding has no AI running at all, and
        // plenty of modded mobs never get round to their signature attack on their own, so this is
        // what actually makes special abilities happen.
        boolean fired = mob.hasLineOfSight(target) && Abilities.fireAt(mob, target);
        d.putLong(Taming.ABILITY_CD, now + (fired ? Config.ABILITY_COOLDOWN.get() : 20));
    }

    /**
     * Every second: find everything hostile that is locked onto you, and put all of your tames on
     * the nearest one.
     */
    public static void sweep(Player owner) {
        if (!Config.DEFEND_OWNER.get()) return;

        List<LivingEntity> pets = petsOf(owner);
        if (pets.isEmpty()) return;

        AABB box = owner.getBoundingBox().inflate(Config.DEFEND_RANGE.get());
        List<LivingEntity> threats = new ArrayList<>(owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && !Taming.isOwnedBy(m, owner) && m.getTarget() == owner));

        // anything the pets are already fighting still counts as a threat
        for (LivingEntity pet : pets) {
            if (pet instanceof Mob mob && validThreat(mob.getTarget(), owner)) {
                threats.add(mob.getTarget());
            }
        }
        if (threats.isEmpty()) return;

        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity threat : threats) {
            double d = threat.distanceToSqr(owner);
            if (d < best) {
                best = d;
                nearest = threat;
            }
        }
        if (nearest == null) return;

        for (LivingEntity pet : pets) {
            assign(pet, nearest);
        }
    }

    private Combat() {}
}
