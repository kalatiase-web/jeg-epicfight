package com.chainbinder.event;

import com.chainbinder.Config;
import com.chainbinder.tame.Taming;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps your tames when you die.
 *
 * A mob written to exist only while it is hunting a player deletes itself the moment that player
 * dies. Tamed, that quietly destroys the creature and leaves a vault entry pointing at nothing. So
 * every tame in range is written down when its owner dies, and anything that is genuinely gone is
 * rebuilt from that snapshot when they respawn - same UUID, same state, so a vault entry still
 * matches it.
 */
public final class DeathGuard {

    private record Pending(List<CompoundTag> saved, long recheckAt) {}

    private static final Map<UUID, List<CompoundTag>> SNAPSHOTS = new HashMap<>();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!Config.RESTORE_ON_DEATH.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        List<CompoundTag> saved = new ArrayList<>();
        AABB box = player.getBoundingBox().inflate(192.0D);
        for (LivingEntity tame : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && Taming.isOwnedBy(e, player))) {
            CompoundTag tag = new CompoundTag();
            if (tame.save(tag)) saved.add(tag);
        }
        if (!saved.isEmpty()) SNAPSHOTS.put(player.getUUID(), saved);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!Config.RESTORE_ON_DEATH.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        List<CompoundTag> saved = SNAPSHOTS.remove(player.getUUID());
        if (saved == null || saved.isEmpty()) return;

        restoreMissing(player, saved);
        // some of them only delete themselves a moment later, so look again shortly
        PENDING.put(player.getUUID(), new Pending(saved, player.level().getGameTime() + 100L));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        PENDING.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) return true;
            if (player.level().getGameTime() < entry.getValue().recheckAt()) return false;
            restoreMissing(player, entry.getValue().saved());
            return true;
        });
    }

    private static void restoreMissing(ServerPlayer player, List<CompoundTag> saved) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel level = player.serverLevel();

        for (CompoundTag tag : saved) {
            UUID id = tag.hasUUID("UUID") ? tag.getUUID("UUID") : null;
            if (id != null && stillAlive(server, id)) continue;

            try {
                Entity revived = EntityType.loadEntityRecursive(tag, level, entity -> {
                    entity.moveTo(player.getX(), player.getY(), player.getZ(),
                            entity.getYRot(), entity.getXRot());
                    return entity;
                });
                if (revived != null) {
                    revived.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    level.addFreshEntity(revived);
                }
            } catch (Exception ignored) {
                // a mob that refuses to come back is not worth a crash
            }
        }
    }

    private static boolean stillAlive(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity found = level.getEntity(id);
            if (found != null && found.isAlive()) return true;
        }
        return false;
    }

    private DeathGuard() {}
}
