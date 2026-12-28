package com.mythicweapons;

import com.mythicweapons.block.StatueBlock;
import com.mythicweapons.block.StatueBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

/**
 * The Pantheon of the Inquisitors: the statues of THE HOLY and the four lesser gods. You talk to THE
 * HOLY (HolyRealm) and some of the lesser gods (LesserGod, GodScene) through them. Meshes, textures and icons: tools/gen-statues.mjs.
 */
public final class PantheonBlocks {
    /** The statues' items, in creative-tab order. */
    public static final List<RegistryObject<Item>> STATUE_ITEMS = new ArrayList<>();

    public static final RegistryObject<Block> THE_HOLY = statue("the_holy", () -> StatueBlock.main("the_holy"));
    public static final RegistryObject<Block> XIUHTECUHTLI = statue("xiuhtecuhtli", () -> StatueBlock.lesser("xiuhtecuhtli"));
    public static final RegistryObject<Block> NESTIS = statue("nestis", () -> StatueBlock.lesser("nestis"));
    public static final RegistryObject<Block> KAIROS = statue("kairos", () -> StatueBlock.lesser("kairos"));
    public static final RegistryObject<Block> ALYG = statue("alyg", () -> StatueBlock.lesser("alyg"));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<StatueBlockEntity>> STATUE_ENTITY = ModBlocks.BLOCK_ENTITIES.register("statue",
            () -> BlockEntityType.Builder.of(StatueBlockEntity::new, THE_HOLY.get(), XIUHTECUHTLI.get(), NESTIS.get(),
                    KAIROS.get(), ALYG.get()).build(null));

    /** A cauldron with Holy Water, or with water waiting for the rite (HolyRite). It has no item: a cauldron becomes one. */
    public static final RegistryObject<Block> CAULDRON = ModBlocks.BLOCKS.register("holy_cauldron", com.mythicweapons.block.HolyCauldronBlock::new);
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.mythicweapons.block.HolyCauldronBlockEntity>> CAULDRON_ENTITY = ModBlocks.BLOCK_ENTITIES.register("holy_cauldron",
            () -> BlockEntityType.Builder.of(com.mythicweapons.block.HolyCauldronBlockEntity::new, CAULDRON.get()).build(null));

    private static RegistryObject<Block> statue(String god, Supplier<Block> make) {
        RegistryObject<Block> block = ModBlocks.BLOCKS.register(god + "_statue", make);
        STATUE_ITEMS.add(ModItems.ITEMS.register(god + "_statue", () -> new StatueItem(block.get())));
        return block;
    }

    /** Says whose statue it is and how much room it takes. */
    private static final class StatueItem extends BlockItem {
        StatueItem(Block block) { super(block, new Item.Properties().rarity(Rarity.EPIC)); }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable(getDescriptionId() + ".look").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            boolean main = ((StatueBlock) getBlock()).size() == 3;
            tooltip.add(Component.translatable("tooltip.mythicweapons.statue.size", main ? 3 : 2, main ? 3 : 2, main ? 5 : 3)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Loads the class (so the blocks are in the registers before they are registered). */
    public static void init() {}

    private PantheonBlocks() {}
}
