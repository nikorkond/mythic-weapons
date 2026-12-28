package com.mythicweapons;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.RegistryObject;

/**
 * The Purge altar's blocks: 8 Sacrificial Bones around a Blood Heart. No recipe: they only drop from mobs killed by
 * the Purge wearer during the Purge: bone 20%, heart 10% (BloodRingPower.onDrops).
 */
public final class RitualBlocks {
    public static final RegistryObject<Block> SACRIFICIAL_BONE = ModBlocks.BLOCKS.register("sacrificial_bone",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(2f).sound(SoundType.BONE_BLOCK)
                    .requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> BLOOD_HEART = ModBlocks.BLOCKS.register("blood_heart", com.mythicweapons.block.BloodHeartBlock::new);
    /** Whether the altar around this heart works as a potion table, and its recipe (BloodAltar). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.mythicweapons.block.BloodHeartBlockEntity>> BLOOD_HEART_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("blood_heart", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(com.mythicweapons.block.BloodHeartBlockEntity::new, BLOOD_HEART.get()).build(null));

    public static final RegistryObject<Item> SACRIFICIAL_BONE_ITEM = ModItems.ITEMS.register("sacrificial_bone",
            () -> new LookItem(SACRIFICIAL_BONE.get(), Rarity.UNCOMMON));
    public static final RegistryObject<Item> BLOOD_HEART_ITEM = ModItems.ITEMS.register("blood_heart",
            () -> new LookItem(BLOOD_HEART.get(), Rarity.RARE));

    /** A block item with one line about how it looks. */
    private static final class LookItem extends BlockItem {
        LookItem(Block block, Rarity rarity) { super(block, new Item.Properties().rarity(rarity)); }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level,
                                    java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
            tooltip.add(net.minecraft.network.chat.Component.translatable(getDescriptionId() + ".look")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
        }
    }

    /** Loads the class (so the blocks are in the registers before they are registered). */
    public static void init() {}

    private RitualBlocks() {}
}