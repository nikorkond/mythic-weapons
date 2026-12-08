package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(MythicWeapons.MOD_ID)
public final class MythicWeapons {
    public static final String MOD_ID = "mythicweapons";

    public MythicWeapons(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        ModNetwork.register();
    }
}
