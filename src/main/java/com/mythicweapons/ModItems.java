package com.mythicweapons;

import com.mythicweapons.item.BloodRingItem;
import com.mythicweapons.item.CrimsonCleaverItem;
import com.mythicweapons.item.RootspearItem;
import com.mythicweapons.item.StormHammerItem;
import com.mythicweapons.item.VoidEdgeItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MythicWeapons.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MythicWeapons.MOD_ID);

    public static final RegistryObject<Item> ROOTSPEAR = ITEMS.register("rootspear", RootspearItem::new);
    public static final RegistryObject<Item> CRIMSON_CLEAVER = ITEMS.register("crimson_cleaver", CrimsonCleaverItem::new);
    public static final RegistryObject<Item> VOID_EDGE = ITEMS.register("void_edge", VoidEdgeItem::new);
    public static final RegistryObject<Item> STORM_HAMMER = ITEMS.register("storm_hammer", StormHammerItem::new);

    public static final RegistryObject<Item> BLOOD_RING = ITEMS.register("blood_ring", BloodRingItem::new);
    public static final RegistryObject<Item> BLOOD_VIAL = ITEMS.register("blood_vial", com.mythicweapons.item.BloodVialItem::new);
    public static final RegistryObject<Item> HEART_JAR = ITEMS.register("heart_jar", () -> new com.mythicweapons.item.HeartJarItem(false));
    public static final RegistryObject<Item> HEART_JAR_FILLED = ITEMS.register("heart_jar_filled", () -> new com.mythicweapons.item.HeartJarItem(true));


    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mythicweapons"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> new ItemStack(VOID_EDGE.get()))
            .displayItems((params, out) -> {
                out.accept(ROOTSPEAR.get());
                out.accept(CRIMSON_CLEAVER.get());
                out.accept(VOID_EDGE.get());
                out.accept(STORM_HAMMER.get());
                out.accept(BLOOD_RING.get());
                out.accept(com.mythicweapons.item.BloodVialItem.filled());
                out.accept(HEART_JAR.get());
                out.accept(RitualBlocks.SACRIFICIAL_BONE_ITEM.get());
                out.accept(RitualBlocks.BLOOD_HEART_ITEM.get());
                for (var altar : ModBlocks.ALTAR_ITEMS) out.accept(altar.get());
            })
            .build());

    private ModItems() {}
}
