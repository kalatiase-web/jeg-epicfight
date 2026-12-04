package com.chainbinder;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue RADIUS;
    public static final ForgeConfigSpec.IntValue ANCHOR_DURATION;
    public static final ForgeConfigSpec.IntValue STAFF_COOLDOWN;
    public static final ForgeConfigSpec.IntValue BIND_GRACE;
    public static final ForgeConfigSpec.DoubleValue RIDE_SPEED;
    public static final ForgeConfigSpec.DoubleValue FLY_SPEED;
    public static final ForgeConfigSpec.BooleanValue BIND_BOSSES;
    public static final ForgeConfigSpec.BooleanValue HOLD_IN_AIR;
    public static final ForgeConfigSpec.BooleanValue TAMED_CANNOT_HURT_OWNER;
    public static final ForgeConfigSpec.BooleanValue OWNER_CANNOT_HURT_TAMED;
    public static final ForgeConfigSpec.IntValue MAX_TAMED;
    public static final ForgeConfigSpec.IntValue FOLLOW_RANGE;
    public static final ForgeConfigSpec.BooleanValue RENDER_CHAINS;
    public static final ForgeConfigSpec.BooleanValue TAMED_DONT_FIGHT;
    public static final ForgeConfigSpec.BooleanValue STRIP_TARGET_GOALS;
    public static final ForgeConfigSpec.BooleanValue IMMUNE_TO_PET_AOE;
    public static final ForgeConfigSpec.BooleanValue RESTORE_ON_DEATH;
    public static final ForgeConfigSpec.BooleanValue DEFEND_OWNER;
    public static final ForgeConfigSpec.BooleanValue RETALIATE;
    public static final ForgeConfigSpec.DoubleValue DEFEND_RANGE;
    public static final ForgeConfigSpec.BooleanValue AUTO_ABILITY;
    public static final ForgeConfigSpec.BooleanValue RIDE_BOB;
    public static final ForgeConfigSpec.BooleanValue ALLOW_ALREADY_TAMEABLE;
    public static final ForgeConfigSpec.IntValue ABILITY_COOLDOWN;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> TAME_EXEMPT_MODS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> TAME_DENY_MODS;
    public static final ForgeConfigSpec.BooleanValue ADOPT_SUMMONS;
    public static final ForgeConfigSpec.DoubleValue SUMMON_RADIUS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("staff");
        RADIUS = b.comment("Radius in blocks of the binding pulse.")
                .defineInRange("radius", 24, 4, 192);
        ANCHOR_DURATION = b.comment("How long the embedded staff stays in the ground, in ticks (20 = 1s).")
                .defineInRange("anchorDurationTicks", 1200, 20, 72000);
        STAFF_COOLDOWN = b.comment("Cooldown on the staff after the anchor expires or is pulled, in ticks.")
                .defineInRange("staffCooldownTicks", 200, 0, 72000);
        BIND_GRACE = b.comment("How long mobs stay chained after the anchor is gone, in ticks.")
                .defineInRange("bindGraceTicks", 100, 0, 1200);
        BIND_BOSSES = b.comment("Allow the pulse to chain the Ender Dragon and the Wither.")
                .define("bindBosses", false);
        HOLD_IN_AIR = b.comment("Chains hold flying mobs where they are instead of letting them fall.")
                .define("holdFlyersInAir", true);
        b.pop();

        b.push("taming");
        MAX_TAMED = b.comment("Maximum mobs one player may have bound at once. 0 = unlimited.")
                .defineInRange("maxTamedPerPlayer", 0, 0, 10000);
        TAMED_CANNOT_HURT_OWNER = b.comment("Your tamed mobs can never damage you, even modded ones that bypass targeting.")
                .define("tamedCannotHurtOwner", true);
        IMMUNE_TO_PET_AOE = b.comment("Also block damage that names no attacker while one of your tames is fighting",
                        "nearby. Area attacks from generated mods often leave the attacker blank, which is",
                        "how a tame's own move kills you while it is aiming at something else.",
                        "Environmental damage - falling, drowning, the void and so on - still applies.")
                .define("immuneToPetAreaAttacks", true);
        RESTORE_ON_DEATH = b.comment("Bring your tames back when you respawn if they vanished on your death.",
                        "Mobs built to exist only while hunting a player delete themselves when that",
                        "player dies, which otherwise loses the tame and its vault entry for good.")
                .define("restoreTamesOnDeath", true);
        OWNER_CANNOT_HURT_TAMED = b.comment("You cannot damage your own tamed mobs unless you are sneaking.")
                .define("ownerCannotHurtTamed", true);
        FOLLOW_RANGE = b.comment("How far a following tamed mob will trail behind you before it is teleported to you.")
                .defineInRange("followTeleportRange", 40, 8, 256);
        TAMED_DONT_FIGHT = b.comment("Your tamed mobs can never damage each other.")
                .define("tamedCannotFightEachOther", true);
        ALLOW_ALREADY_TAMEABLE = b.comment("Allow binding mobs that already have a taming system of their own.",
                        "Off by default: two ownership systems on one mob is what makes these mods misbehave.")
                .define("allowAlreadyTameableMobs", false);
        TAME_EXEMPT_MODS = b.comment("Mod ids whose mobs may always be bound, even if they look tameable.",
                        "Use this for mods whose mobs carry owner-ish tags but have no real taming system.")
                .defineList("tamingCheckExemptMods", java.util.List.of("cataclysm"),
                        o -> o instanceof String);
        TAME_DENY_MODS = b.comment("Mod ids whose mobs are never bindable, whatever their tags look like.",
                        "A backstop for a mod whose taming leaves no trace in an entity's NBT.",
                        "Empty by default on purpose: the per-mob check below is more accurate than a",
                        "whole-mod ban, which would also block that mod's untameable bosses.")
                .defineList("tamingSystemMods", java.util.List.of(), o -> o instanceof String);
        ADOPT_SUMMONS = b.comment("Anything your tamed mobs summon in a fight becomes a tame of yours too.")
                .define("adoptSummons", true);
        SUMMON_RADIUS = b.comment("How close to a tame a new mob must appear to count as its summon.")
                .defineInRange("summonRadius", 10.0D, 2.0D, 48.0D);
        b.pop();

        b.push("combat");
        STRIP_TARGET_GOALS = b.comment("Take a tamed mob's own target-picking goals away entirely.",
                        "This is what makes a tame unable to aggro you at all: with no target goals it",
                        "never chooses a target by itself, and Chain Binder hands it threats instead.",
                        "Turning this off lets a tame pick its own fights, you included.")
                .define("stripTargetGoals", true);
        DEFEND_OWNER = b.comment("Tamed mobs engage anything that targets you, without being told.")
                .define("defendOwner", true);
        RETALIATE = b.comment("Tamed mobs go after whatever you hit.")
                .define("retaliate", true);
        DEFEND_RANGE = b.comment("How far from you a tame will answer a threat.")
                .defineInRange("defendRange", 32.0D, 4.0D, 128.0D);
        AUTO_ABILITY = b.comment("Tamed mobs keep firing their own attacks at their target, ridden or not.")
                .define("autoAbility", true);
        ABILITY_COOLDOWN = b.comment("Ticks between those automatic attacks.")
                .defineInRange("abilityCooldownTicks", 30, 5, 600);
        b.pop();

        b.push("riding");
        RIDE_BOB = b.comment("Add a stride bob and sway to the rider. Off: the rider is locked rigidly",
                        "to the chosen point and moves only as the mob's body actually moves.")
                .define("rideBodyMotion", false);
        RIDE_SPEED = b.comment("Multiplier on a ridden mob's own natural walking speed. 1.0 keeps it exactly as it was.")
                .defineInRange("groundSpeedMultiplier", 1.0D, 0.1D, 10.0D);
        FLY_SPEED = b.comment("Multiplier on a ridden flying mob's natural speed. 1.0 keeps it exactly as it was.")
                .defineInRange("flySpeedMultiplier", 1.0D, 0.1D, 10.0D);
        b.pop();

        b.push("client");
        RENDER_CHAINS = b.comment("Render real chain models on chained mobs. Turn off if you want particles only.")
                .define("renderChains", true);
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
