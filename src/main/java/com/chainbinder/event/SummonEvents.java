package com.chainbinder.event;

import com.chainbinder.Config;
import com.chainbinder.tame.Taming;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

/**
 * Some mobs call in help. If the one doing the calling is yours, what it calls in is yours too.
 *
 * Two ways in. The reliable one is the summon naming its summoner, either through vanilla's
 * traceable-owner interface or an owner-ish UUID in its own tags, which is what most mods write.
 * Failing that, a hostile mob that appears out of nowhere right next to a tame that is mid-fight
 * is taken as that tame's summon.
 */
public final class SummonEvents {

    private static final String[] SUMMONER_KEYS = {
            "Owner", "OwnerUUID", "ownerUUID", "OwnerId", "owner",
            "Summoner", "SummonerUUID", "summoner", "Master", "MasterUUID", "ParentUUID", "Creator"
    };

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;

        // Scrub the bare "Owner" tag older builds wrote into ForgeData. This runs as the entity
        // loads in, before any of its own tick code, so a mob tamed by an older build is cleaned
        // rather than handing its own mod a tag it will read as its own.
        if (event.getEntity() instanceof LivingEntity existing) {
            Taming.stripLegacyOwner(existing);
        }

        if (!Config.ADOPT_SUMMONS.get()) return;
        if (!(event.getEntity() instanceof Mob fresh)) return;

        // brand new only: chunk loading fires this too, for mobs that have been around for ages
        if (fresh.tickCount > 2) return;
        if (Taming.isTamed(fresh)) return;
        if (fresh instanceof TamableAnimal tame && tame.getOwnerUUID() != null) return;

        LivingEntity summoner = linkedSummoner(fresh);
        if (summoner == null) summoner = nearbyFightingTame(fresh);
        if (summoner == null) return;

        UUID owner = Taming.ownerOf(summoner);
        if (owner == null) return;

        Taming.tameSummon(fresh, owner, Taming.ownerName(summoner));
    }

    /** The summon itself tells us who made it. */
    private static LivingEntity linkedSummoner(Mob fresh) {
        if (fresh instanceof TraceableEntity traceable
                && traceable.getOwner() instanceof LivingEntity direct
                && Taming.isTamed(direct)) {
            return direct;
        }

        UUID link = null;
        try {
            CompoundTag tag = new CompoundTag();
            fresh.saveWithoutId(tag);
            for (String key : SUMMONER_KEYS) {
                if (tag.hasUUID(key)) {
                    link = tag.getUUID(key);
                    break;
                }
                if (tag.contains(key, Tag.TAG_STRING)) {
                    try {
                        link = UUID.fromString(tag.getString(key));
                        break;
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        if (link == null) return null;

        AABB box = fresh.getBoundingBox().inflate(48.0D);
        for (LivingEntity candidate : fresh.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> Taming.isTamed(e))) {
            if (candidate.getUUID().equals(link)) return candidate;
        }
        return null;
    }

    /** No link in its tags: a hostile thing appearing beside a tame that is fighting. */
    private static LivingEntity nearbyFightingTame(Mob fresh) {
        if (!(fresh instanceof Enemy)) return null;

        double radius = Config.SUMMON_RADIUS.get();
        AABB box = fresh.getBoundingBox().inflate(radius);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity raw : fresh.level().getEntities(fresh, box, e -> e instanceof LivingEntity && Taming.isTamed(e))) {
            if (!(raw instanceof Mob tame)) continue;
            if (tame.getTarget() == null && !tame.isAggressive()) continue;
            double d = tame.distanceToSqr(fresh);
            if (d < bestDist) {
                bestDist = d;
                best = tame;
            }
        }
        return best;
    }

    private SummonEvents() {}
}
