package com.chainbinder.ability;

import com.chainbinder.Config;
import com.chainbinder.bind.Binding;
import com.chainbinder.ride.RideHandler;
import com.chainbinder.tame.Taming;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Makes tamed mobs actually fight for you: they go after whatever you hit, and after anything
 * that so much as decides to come for you, without being told.
 */
public final class Combat {

    /** Send every tame in range after one threat. */
    public static void dispatch(Player owner, LivingEntity threat) {
        if (owner == null || threat == null || owner.level().isClientSide()) return;
        if (threat == owner || !threat.isAlive()) return;
        if (Taming.isOwnedBy(threat, owner)) return;   // never your own pet

        double range = Config.DEFEND_RANGE.get();
        AABB box = owner.getBoundingBox().inflate(range);
        List<LivingEntity> pets = owner.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != owner && e.isAlive() && Taming.isOwnedBy(e, owner));

        for (LivingEntity pet : pets) {
            assign(pet, threat);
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

        if (mob.getTarget() != threat) {
            mob.setTarget(threat);
        }
        mob.setAggressive(true);
        mob.setLastHurtByMob(threat);

        // while you are steering it, its AI is off - hand it back briefly so the mob's own
        // ability goals get to run, then it goes back under your control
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
        if (d.contains(Taming.ABILITY_UNTIL)) {
            if (pet.level().getGameTime() >= d.getLong(Taming.ABILITY_UNTIL)) {
                d.remove(Taming.ABILITY_UNTIL);
                // only clamp the AI back off if it is still being ridden
                if (pet.isVehicle() && pet instanceof Mob m
                        && d.getBoolean(Taming.RIDING_FLAG) && !m.isNoAi()) {
                    m.setNoAi(true);
                }
            }
        }

        if (!(pet instanceof Mob mob)) return;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;

        // a ridden mob has no AI of its own driving the attack, so trigger it from here
        if (mob.isVehicle() && Config.AUTO_ABILITY.get() && pet.tickCount % 20 == 0) {
            Abilities.fireAt(mob, target);
        }
    }

    /** Anything hostile that is already locked onto the owner gets answered. */
    public static void sweep(Player owner) {
        if (!Config.DEFEND_OWNER.get()) return;
        double range = Config.DEFEND_RANGE.get();
        AABB box = owner.getBoundingBox().inflate(range);
        for (Mob hostile : owner.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && !Taming.isOwnedBy(m, owner) && m.getTarget() == owner)) {
            dispatch(owner, hostile);
        }
    }

    public static boolean isPet(Entity e, Player owner) {
        return Taming.isOwnedBy(e, owner);
    }

    private Combat() {}
}
