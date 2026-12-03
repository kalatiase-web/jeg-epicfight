package com.chainbinder.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Soft hook into the Pet Vault mod.
 *
 * Chain Binder writes the owner id under "Owner" inside the entity's ForgeData, which is one of
 * the keys Pet Vault's deep scan looks for, so tames show up in the vault on their own. This class
 * just pokes that scan the moment a mob is tamed instead of waiting for the next login, and tells
 * the vault to forget a pet you set free. All by reflection, so Chain Binder still loads perfectly
 * well with Pet Vault absent.
 */
public final class PetVaultBridge {

    private static final String MODID = "petvault";

    private static boolean resolved;
    private static boolean available;
    private static Method scanFor;      // ServerEvents.scanFor(ServerPlayer, boolean)
    private static Method sync;         // PetSync.sync(ServerPlayer)
    private static Method managerGet;   // PetManager.get(MinecraftServer)
    private static Method forget;       // PetManager.forget(UUID, UUID)

    private static synchronized boolean resolve() {
        if (resolved) return available;
        resolved = true;
        try {
            if (!ModList.get().isLoaded(MODID)) return false;
            Class<?> events = Class.forName("com.petvault.event.ServerEvents");
            Class<?> petSync = Class.forName("com.petvault.net.PetSync");
            Class<?> manager = Class.forName("com.petvault.server.PetManager");

            scanFor = events.getMethod("scanFor", ServerPlayer.class, boolean.class);
            sync = petSync.getMethod("sync", ServerPlayer.class);
            managerGet = manager.getMethod("get", MinecraftServer.class);
            forget = manager.getMethod("forget", UUID.class, UUID.class);
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
        return available;
    }

    public static boolean present() {
        return resolve();
    }

    /** Register a freshly tamed mob with the vault straight away. */
    public static void onTamed(ServerPlayer player, LivingEntity mob) {
        if (!resolve()) return;
        try {
            scanFor.invoke(null, player, true);
            sync.invoke(null, player);
        } catch (Throwable ignored) {}
    }

    /** Drop a released mob out of the vault. */
    public static void onReleased(ServerPlayer player, LivingEntity mob) {
        if (!resolve()) return;
        try {
            MinecraftServer server = player.getServer();
            if (server == null) return;
            Object petManager = managerGet.invoke(null, server);
            forget.invoke(petManager, player.getUUID(), mob.getUUID());
            sync.invoke(null, player);
        } catch (Throwable ignored) {}
    }

    private PetVaultBridge() {}
}
