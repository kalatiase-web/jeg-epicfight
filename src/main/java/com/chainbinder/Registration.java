package com.chainbinder;

import com.chainbinder.entity.StaffAnchor;
import com.chainbinder.item.BindingStaffItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class Registration {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ChainBinder.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ChainBinder.MODID);

    public static final RegistryObject<Item> BINDING_STAFF =
            ITEMS.register("binding_staff", BindingStaffItem::new);

    public static final RegistryObject<EntityType<StaffAnchor>> STAFF_ANCHOR =
            ENTITIES.register("staff_anchor", () -> EntityType.Builder
                    .<StaffAnchor>of(StaffAnchor::new, MobCategory.MISC)
                    .sized(0.4F, 2.0F)
                    .clientTrackingRange(16)
                    .updateInterval(20)
                    .build("staff_anchor"));

    public static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BINDING_STAFF.get());
        }
    }

    private Registration() {}
}
