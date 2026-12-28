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
    public static final RegistryObject<Item> BLOOD_OF_PREY = ITEMS.register("blood_of_prey", com.mythicweapons.item.BloodOfPreyItem::new);
    public static final RegistryObject<Item> FURY_POTION = ITEMS.register("fury_potion", com.mythicweapons.item.FuryPotionItem::new);
    public static final RegistryObject<Item> BLOOD_POTION =ITEMS.register("blood_potion", com.mythicweapons.item.BloodPotionItem::new);
    public static final RegistryObject<Item> BLOOD_CANDLE = ITEMS.register("blood_candle", com.mythicweapons.item.BloodCandleItem::new);
    public static final RegistryObject<Item> BLOOD_ALTAR_MANUAL = ITEMS.register("blood_altar_manual", com.mythicweapons.item.BloodManualItem::new);
    /** Holy Water, small, medium and large. */
    public static final java.util.List<RegistryObject<Item>> HOLY_WATER = java.util.stream.Stream.of(com.mythicweapons.item.HolyWaterItem.Size.values())
            .map(size -> ITEMS.<Item>register("holy_water_" + size.name().toLowerCase(java.util.Locale.ROOT), () -> new com.mythicweapons.item.HolyWaterItem(size))).toList();
    /** The crosses: wooden, silver, golden. */
    public static final java.util.List<RegistryObject<Item>> CROSSES = java.util.stream.Stream.of(com.mythicweapons.item.CrossItem.Kind.values())
            .map(kind -> ITEMS.<Item>register(kind.name().toLowerCase(java.util.Locale.ROOT) + "_cross", () -> new com.mythicweapons.item.CrossItem(kind))).toList();
    /** Alyg's cloth, for his order. */
    public static final RegistryObject<Item> BLINDFOLD = ITEMS.register("blindfold", com.mythicweapons.item.BlindfoldItem::new);
    public static final RegistryObject<Item> BLOOD_COMPASS = ITEMS.register("blood_compass", com.mythicweapons.item.BloodCompassItem::new);
    public static final RegistryObject<Item> HEART_JAR =ITEMS.register("heart_jar", () -> new com.mythicweapons.item.HeartJarItem(false));
    public static final RegistryObject<Item> HEART_JAR_FILLED = ITEMS.register("heart_jar_filled", () -> new com.mythicweapons.item.HeartJarItem(true));


    /** Only the owner sees the mod's tabs (client/CreativeAccess): empty, the game hides a tab. */
    private static boolean shown() {
        return net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient() && com.mythicweapons.client.CreativeAccess.allowed();
    }

    /** The mythic weapons and their altars. */
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mythicweapons"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> new ItemStack(VOID_EDGE.get()))
            .displayItems((params, out) -> {
                if (!shown()) return;
                out.accept(ROOTSPEAR.get());
                out.accept(CRIMSON_CLEAVER.get());
                out.accept(VOID_EDGE.get());
                out.accept(STORM_HAMMER.get());
                for (var altar : ModBlocks.ALTAR_ITEMS) out.accept(altar.get());
            })
            .build());

    /** Everything of the Blood Ring: the ring, the vessel's things, the blood altar and the blood moon. */
    public static final RegistryObject<CreativeModeTab> BLOOD_TAB = TABS.register("blood", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mythicweapons.blood"))
            .withTabsBefore(new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "main"))
            .icon(() -> new ItemStack(BLOOD_RING.get()))
            .displayItems((params, out) -> {
                if (!shown()) return;
                out.accept(BLOOD_RING.get());
                out.accept(com.mythicweapons.item.BloodVialItem.filled());
                out.accept(BLOOD_OF_PREY.get());
                out.accept(BLOOD_CANDLE.get());
                out.accept(BLOOD_COMPASS.get());
                out.accept(BLOOD_ALTAR_MANUAL.get());
                out.accept(FURY_POTION.get());
                out.accept(HEART_JAR.get());
                out.accept(RitualBlocks.SACRIFICIAL_BONE_ITEM.get());
                out.accept(RitualBlocks.BLOOD_HEART_ITEM.get());
            })
            .build());

    public static Item goldenCross() {
        return CROSSES.get(com.mythicweapons.item.CrossItem.Kind.GOLDEN.ordinal()).get();
    }

    /** The Inquisitors: the Pantheon's statues, the holy water and the crosses. */
    public static final RegistryObject<CreativeModeTab> INQUISITOR_TAB = TABS.register("inquisitors", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mythicweapons.inquisitors"))
            .withTabsBefore(new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood"))
            .icon(() -> new ItemStack(PantheonBlocks.THE_HOLY.get()))
            .displayItems((params, out) -> {
                if (!shown()) return;
                for (var statue : PantheonBlocks.STATUE_ITEMS) out.accept(statue.get());
                for (var water : HOLY_WATER) out.accept(water.get());
                for (var cross : CROSSES) out.accept(cross.get());
                out.accept(BLINDFOLD.get());
            })
            .build());

    private ModItems() {}
}
