package com.chainbinder.tame;

import com.chainbinder.Config;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;

/**
 * Works out whether a mob already belongs to someone else's taming system, so Chain Binder can
 * refuse it instead of bolting a second ownership model onto a mob that already has one.
 */
public final class Tameability {

    /** Taming keys other mods write at the top level of an entity's own NBT. */
    private static final String[] TAME_KEYS = {
            "Owner", "OwnerUUID", "ownerUUID", "owner", "OwnerId", "ownerId",
            "Tame", "Tamed", "IsTamed", "isTamed", "Tamer", "TamedBy", "TameState",
            "OwnerName", "Sitting", "orderedToSit"
    };

    /** Mods the player has told us to bind regardless of what their mobs' tags look like. */
    public static boolean exempt(LivingEntity entity) {
        String namespace = namespaceOf(entity);
        if (namespace.isEmpty()) return false;
        for (String allowed : Config.TAME_EXEMPT_MODS.get()) {
            if (namespace.equalsIgnoreCase(allowed)) return true;
        }
        return false;
    }

    private static String namespaceOf(LivingEntity entity) {
        var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key == null ? "" : key.getNamespace();
    }

    /** Mods the player has banned outright. */
    public static boolean denied(LivingEntity entity) {
        String namespace = namespaceOf(entity);
        if (namespace.isEmpty()) return false;
        for (String banned : Config.TAME_DENY_MODS.get()) {
            if (namespace.equalsIgnoreCase(banned)) return true;
        }
        return false;
    }

    public static boolean hasOwnTamingSystem(LivingEntity entity) {
        if (entity == null) return false;
        if (denied(entity)) return true;
        if (Config.ALLOW_ALREADY_TAMEABLE.get()) return false;
        if (exempt(entity)) return false;

        // vanilla and anything built on vanilla's ownership
        if (entity instanceof TamableAnimal || entity instanceof OwnableEntity) return true;

        // modded systems: look at the entity's own saved tags, but never at ForgeData, which is
        // where Chain Binder keeps its own ownership and where other mods keep unrelated things
        try {
            CompoundTag tag = new CompoundTag();
            entity.saveWithoutId(tag);
            for (String key : TAME_KEYS) {
                if (!tag.contains(key)) continue;
                if (tag.contains(key, Tag.TAG_BYTE) || tag.contains(key, Tag.TAG_INT)) return true;
                if (tag.hasUUID(key)) return true;
                if (tag.contains(key, Tag.TAG_STRING)) return true;
                if (tag.contains(key, Tag.TAG_INT_ARRAY)) return true;
            }
        } catch (Exception ignored) {
            // an entity that will not serialise out of band tells us nothing; let it through
        }
        return false;
    }

    private Tameability() {}
}
