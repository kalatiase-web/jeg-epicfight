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

        // A mob you are riding must never walk itself anywhere. It keeps the target so its
        // attacks still land, but its AI stays off and the automatic attack tick does the work.
        if (mob.isVehicle()) {
            if (!mob.isNoAi()) mob.setNoAi(true);
            mob.getNavigation().stop();
        }
    }

    /**
     * Something has gone for one of your tames instead of you. Pet Vault can make a tame immune to
     * damage, so it may never be hit and never retaliate on its own - this is what gets it moving.
     * Threats on you always outrank threats on your pets.
     */
    public static void dispatchPetThreat(LivingEntity pet, LivingEntity threat) {
        if (pet == null || pet.level().isClientSide()) return;
        java.util.UUID ownerId = Taming.ownerOf(pet);
        if (ownerId == null) return;
        Player owner = pet.level().getPlayerByUUID(ownerId);
        if (owner == null) return;
        if (!validThreat(threat, owner)) return;
        if (hasOwnerThreat(owner)) return;   // you come first
        assign(pet, threat);
    }

    /** Is anything currently locked onto the player themselves? */
    private static boolean hasOwnerThreat(Player owner) {
        AABB box = owner.getBoundingBox().inflate(Config.DEFEND_RANGE.get());
        return !owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && !Taming.isOwnedBy(m, owner) && m.getTarget() == owner).isEmpty();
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
     * Every second: work out what the pack should be fighting.
     *
     * First tier is anything locked onto you - they all pile onto the nearest one of those.
     * Only when you are clear does the second tier matter: anything attacking one of your tames,
     * which each tame answers for itself. That ordering is deliberate; a pet that cannot be hurt
     * would otherwise keep the whole pack busy while something chews on you.
     */
    public static void sweep(Player owner) {
        if (!Config.DEFEND_OWNER.get()) return;

        List<LivingEntity> pets = petsOf(owner);
        if (pets.isEmpty()) return;

        AABB box = owner.getBoundingBox().inflate(Config.DEFEND_RANGE.get());

        // ---- tier one: threats on you
        List<LivingEntity> onOwner = new ArrayList<>(owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && !Taming.isOwnedBy(m, owner) && m.getTarget() == owner));

        if (!onOwner.isEmpty()) {
            LivingEntity nearest = nearestTo(onOwner, owner);
            if (nearest != null) {
                for (LivingEntity pet : pets) assign(pet, nearest);
            }
            return;
        }

        // ---- tier two: threats on your tames
        List<LivingEntity> onPets = new ArrayList<>(owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && !Taming.isOwnedBy(m, owner)
                        && m.getTarget() != null && Taming.isOwnedBy(m.getTarget(), owner)));

        if (!onPets.isEmpty()) {
            for (LivingEntity pet : pets) {
                LivingEntity mine = null;
                for (LivingEntity threat : onPets) {
                    if (threat instanceof Mob m && m.getTarget() == pet) {
                        mine = threat;
                        break;
                    }
                }
                assign(pet, mine != null ? mine : nearestTo(onPets, owner));
            }
            return;
        }

        // ---- nothing new: keep whatever fight is already going, focused on the nearest of them
        List<LivingEntity> current = new ArrayList<>();
        for (LivingEntity pet : pets) {
            if (pet instanceof Mob mob && validThreat(mob.getTarget(), owner)) current.add(mob.getTarget());
        }
        if (current.isEmpty()) return;
        LivingEntity nearest = nearestTo(current, owner);
        if (nearest != null) {
            for (LivingEntity pet : pets) assign(pet, nearest);
        }
    }

    private static LivingEntity nearestTo(List<LivingEntity> candidates, Player owner) {
        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double d = candidate.distanceToSqr(owner);
            if (d < best) {
                best = d;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private Combat() {}
}
