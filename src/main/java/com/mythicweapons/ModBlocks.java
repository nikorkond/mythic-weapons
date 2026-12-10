package com.mythicweapons;

import com.mythicweapons.block.AltarBlock;
import com.mythicweapons.block.AltarBlock.Offering;
import com.mythicweapons.block.AltarBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Blocks: one altar per weapon, each with its offering (what the ritual takes from the inventory). */
public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MythicWeapons.MOD_ID);
    /** The altars' block items, in creative-tab order. */
    public static final List<RegistryObject<Item>> ALTAR_ITEMS = new ArrayList<>();

    public static final RegistryObject<Block> ROOTSPEAR_ALTAR = altar("rootspear", ModItems.ROOTSPEAR, List.of(
            new Offering(() -> Items.EMERALD_BLOCK, 32), new Offering(() -> Items.SNIFFER_EGG, 1),
            new Offering(() -> Items.WILD_ARMOR_TRIM_SMITHING_TEMPLATE, 5), new Offering(() -> Items.NETHERITE_INGOT, 3),
            new Offering(() -> Items.STICK, 2), new Offering(() -> Items.MOSS_BLOCK, 64)));
    public static final RegistryObject<Block> CRIMSON_CLEAVER_ALTAR = altar("crimson_cleaver", ModItems.CRIMSON_CLEAVER, List.of(
            new Offering(() -> Items.BLAZE_ROD, 16), new Offering(() -> Items.NETHER_WART, 32),
            new Offering(() -> Items.GOLD_BLOCK, 32), new Offering(() -> Items.NETHERITE_INGOT, 3),
            new Offering(() -> Items.NETHERITE_SCRAP, 3), new Offering(() -> Items.NETHER_STAR, 1)));
    public static final RegistryObject<Block> VOID_EDGE_ALTAR = altar("void_edge", ModItems.VOID_EDGE, List.of(
            new Offering(() -> Items.ENDER_CHEST, 8), new Offering(() -> Items.ENDER_PEARL, 16),
            new Offering(() -> Items.NETHERITE_SWORD, 1), new Offering(() -> Items.ECHO_SHARD, 16),
            new Offering(() -> Items.NETHERITE_INGOT, 2), new Offering(() -> Items.AMETHYST_SHARD, 64)));
    public static final RegistryObject<Block> STORM_HAMMER_ALTAR = altar("storm_hammer", ModItems.STORM_HAMMER, List.of(
            new Offering(() -> Items.IRON_BLOCK, 32), new Offering(() -> Items.COPPER_BLOCK, 64),
            new Offering(() -> Items.LIGHTNING_ROD, 16), new Offering(() -> Items.STICK, 2),
            new Offering(() -> Items.NETHERITE_INGOT, 3), new Offering(() -> Items.REDSTONE_BLOCK, 16)));

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MythicWeapons.MOD_ID);
    /** One block entity type shared by all altars (it only draws the floating offering). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<AltarBlockEntity>> ALTAR_ENTITY = BLOCK_ENTITIES.register("altar",
            () -> BlockEntityType.Builder.of(AltarBlockEntity::new, ROOTSPEAR_ALTAR.get(), CRIMSON_CLEAVER_ALTAR.get(),
                    VOID_EDGE_ALTAR.get(), STORM_HAMMER_ALTAR.get()).build(null));

    private static RegistryObject<Block> altar(String weapon, Supplier<Item> result, List<Offering> offerings) {
        String name = weapon + "_altar";
        RegistryObject<Block> block = BLOCKS.register(name, () -> new AltarBlock(weapon, result, offerings));
        ALTAR_ITEMS.add(ModItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties().rarity(Rarity.EPIC))));
        return block;
    }

    private ModBlocks() {}
}
