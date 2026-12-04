package com.chainbinder.tame;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One rule, learned the hard way: never set another mob's target to null.
 *
 * Terramity's Super Sniffer tick procedure reads getTarget() and calls getX() on the result with no
 * null check. Forge fires LivingTickEvent at the top of LivingEntity.tick, immediately before the
 * baseTick that runs that procedure, so clearing a target there put a null under its feet on the
 * very next instruction. Plenty of generated mod code is written the same way.
 *
 * So a tame is kept off its owner by taking away the pursuit and the aggression, and by the fact
 * that it cannot damage its owner at all - never by blanking the field other mods read.
 */
public final class Targets {

    private static final Map<Class<?>, Boolean> FRAGILE = new ConcurrentHashMap<>();

    /**
     * Mods whose entity code is generated rather than written tend to read their own target
     * without checking it. Their targets are left strictly alone.
     */
    public static boolean isFragile(Entity entity) {
        if (entity == null) return false;
        return FRAGILE.computeIfAbsent(entity.getClass(), c -> {
            String name = c.getName();
            return name.startsWith("net.mcreator.") || name.contains(".mcreator.");
        });
    }

    /**
     * Stand a mob down without blanking its target: stop the chase, drop the aggression, leave the
     * reference where other code can still read it.
     */
    public static void standDown(LivingEntity entity) {
        if (!(entity instanceof Mob mob)) return;
        mob.setAggressive(false);
        if (!mob.getNavigation().isDone()) mob.getNavigation().stop();
        mob.setZza(0.0F);
        mob.setXxa(0.0F);
    }

    /** True when this target is one the mob should not be going after. */
    public static boolean unwanted(Mob mob, LivingEntity target) {
        if (target == null) return false;
        if (target instanceof net.minecraft.world.entity.player.Player p) {
            return Taming.isOwnedBy(mob, p);
        }
        return Taming.sameOwner(mob, target);
    }

    /**
     * Takes a tamed mob's target-picking goals away. Those goals are the only thing that makes a
     * mob decide, by itself, that you are worth attacking - the Super Sniffer for instance never
     * sets a target anywhere in its own code, it only reads the one its goals chose. Strip them
     * and the mob cannot aggro its owner at all, while nothing of its target field is ever blanked.
     *
     * Goals are rebuilt every time the entity is constructed, so this has to be re-applied each
     * time a tame loads in, which is why it runs from the tick handler.
     */
    public static void stripTargetGoals(Mob mob) {
        try {
            if (mob.targetSelector.getAvailableGoals().isEmpty()) return;
            mob.targetSelector.removeAllGoals(goal -> true);
        } catch (Throwable ignored) {
            // a mob with an unusual goal setup is not worth crashing over
        }
    }

    private Targets() {}
}
