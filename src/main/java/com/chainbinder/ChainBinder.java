package com.chainbinder;

import com.chainbinder.event.CommonEvents;
import com.chainbinder.event.DeathGuard;
import com.chainbinder.event.SummonEvents;
import com.chainbinder.net.Net;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ChainBinder.MODID)
public class ChainBinder {
    public static final String MODID = "chainbinder";

    public ChainBinder() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        Registration.ITEMS.register(modBus);
        Registration.ENTITIES.register(modBus);

        modBus.addListener(this::commonSetup);
        modBus.addListener(Registration::addCreative);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        MinecraftForge.EVENT_BUS.register(CommonEvents.class);
        MinecraftForge.EVENT_BUS.register(SummonEvents.class);
        MinecraftForge.EVENT_BUS.register(DeathGuard.class);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(Net::init);
    }
}
