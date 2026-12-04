package com.chainbinder;

import com.chainbinder.entity.StaffAnchor;
import com.chainbinder.item.BindingStaffItem;
import com.chainbinder.item.StaffTier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

public final class Registration {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ChainBinder.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ChainBinder.MODID);

    /** One staff per tier, weakest to strongest. */
    public static final Map<StaffTier, RegistryObject<Item>> STAFFS = new EnumMap<>(StaffTier.class);

    static {
        for (StaffTier tier : StaffTier.values()) {
            STAFFS.put(tier, ITEMS.register(tier.itemId(), () -> new BindingStaffItem(tier)));
        }
    }

    /** The old single staff is the arcane one, so existing saves keep their item. */
    public static final RegistryObject<Item> BINDING_STAFF = STAFFS.get(StaffTier.ARCANE);

    public static Item staffItem(StaffTier tier) {
        RegistryObject<Item> held = STAFFS.get(tier);
        return held == null ? BINDING_STAFF.get() : held.get();
    }

    public static final RegistryObject<EntityType<StaffAnchor>> STAFF_ANCHOR =
            ENTITIES.register("staff_anchor", () -> EntityType.Builder
                    .<StaffAnchor>of(StaffAnchor::new, MobCategory.MISC)
                    .sized(0.4F, 2.0F)
                    .clientTrackingRange(16)
                    .updateInterval(20)
                    .build("staff_anchor"));

    public static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            for (StaffTier tier : StaffTier.values()) {
                event.accept(staffItem(tier));
            }
        }
    }

    private Registration() {}
}
