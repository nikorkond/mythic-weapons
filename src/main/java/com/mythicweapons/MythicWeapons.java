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
        HolyRealm.init(); // THE HOLY's water (fluid and block) and himself
        GodScene.init(); // the lesser gods
        ModFluids.FLUID_TYPES.register(modBus); // also puts the blood block into ModBlocks.BLOCKS, so first
        ModFluids.FLUIDS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        RitualBlocks.init(); // the altar blocks go into ModBlocks.BLOCKS and ModItems.ITEMS
        PantheonBlocks.init(); // the gods' statues, the same way
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.BLOCK_ENTITIES.register(modBus); // also adds the altars' block items to ModItems.ITEMS
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        EdgeFlatSource.GENERATORS.register(modBus);
        ModNetwork.register();
        KidsMode.init(); // its game rule
    }
}
