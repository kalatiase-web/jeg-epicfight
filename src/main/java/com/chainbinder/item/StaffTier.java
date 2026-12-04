package com.chainbinder.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.Rarity;

/**
 * The ten staffs, weakest to strongest.
 *
 * Each one binds up to a certain weight of creature. Past that it can still catch something, but
 * the chains may snap - the further past its limit, the likelier they are to. Every staff's chains
 * come out in its own colour, so what is holding a mob tells you what bound it.
 */
public enum StaffTier {
    //     id            tier  colour      power  radius  hold   cooldown  rarity
    EARTH   ("earth",      1, 0xA39A72,     26,    12,     400,   160, Rarity.COMMON),
    NATURE  ("nature",     2, 0x5BE03F,     40,    14,     500,   170, Rarity.COMMON),
    TIDE    ("tide",       3, 0x1EA8E8,     58,    16,     600,   180, Rarity.UNCOMMON),
    FROST   ("frost",      4, 0x7FE3FF,     80,    18,     700,   190, Rarity.UNCOMMON),
    BLAZE   ("blaze",      5, 0xFF5A1A,    108,    20,     800,   200, Rarity.RARE),
    ARCANE  ("arcane",     6, 0xA73CFF,    142,    22,     900,   210, Rarity.RARE),
    SOLAR   ("solar",      7, 0xFFB42B,    186,    24,    1000,   220, Rarity.RARE),
    VOID    ("void",       8, 0x8A2BE2,    242,    26,    1100,   230, Rarity.EPIC),
    ETHEREAL("ethereal",   9, 0x9FFFE0,    314,    28,    1200,   240, Rarity.EPIC),
    CELESTIAL("celestial",10, 0xCFE8FF,    420,    30,    1400,   260, Rarity.EPIC);

    public final String id;
    public final int tier;
    public final int colour;
    public final int power;
    public final int radius;
    public final int holdTicks;
    public final int cooldown;
    public final Rarity rarity;

    StaffTier(String id, int tier, int colour, int power, int radius, int holdTicks, int cooldown, Rarity rarity) {
        this.id = id;
        this.tier = tier;
        this.colour = colour;
        this.power = power;
        this.radius = radius;
        this.holdTicks = holdTicks;
        this.cooldown = cooldown;
        this.rarity = rarity;
    }

    /** The registry name of this staff's item. */
    public String itemId() {
        return this == ARCANE ? "binding_staff" : this.id + "_staff";
    }

    public float red()   { return ((this.colour >> 16) & 0xFF) / 255.0F; }
    public float green() { return ((this.colour >> 8) & 0xFF) / 255.0F; }
    public float blue()  { return (this.colour & 0xFF) / 255.0F; }

    /**
     * How much creature this is. Health is the bulk of it, what it hits for counts for more per
     * point, and sheer size counts for something too.
     */
    public static double weightOf(LivingEntity mob) {
        double health = mob.getMaxHealth();
        double damage = mob.getAttribute(Attributes.ATTACK_DAMAGE) != null
                ? mob.getAttributeValue(Attributes.ATTACK_DAMAGE) : 1.0D;
        double bulk = mob.getBbHeight() * mob.getBbWidth() * 2.0D;
        double boss = (mob instanceof EnderDragon || mob instanceof WitherBoss) ? 150.0D : 0.0D;
        if (!mob.canChangeDimensions()) boss += 60.0D;   // most mods' bosses are flagged this way
        return health + damage * 3.0D + bulk + boss;
    }

    /** 1.0 when this staff holds the creature outright, lower the further past its limit it is. */
    public double holdChance(LivingEntity mob) {
        double weight = weightOf(mob);
        if (weight <= this.power) return 1.0D;
        return Math.max(0.05D, this.power / weight);
    }

    public static StaffTier byOrdinal(int ordinal) {
        StaffTier[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, ordinal))];
    }
}
