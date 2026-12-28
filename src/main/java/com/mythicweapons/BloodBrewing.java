package com.mythicweapons;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Blood in an ordinary brewing stand: Blood of Prey + Nether Wart = Thick Blood of Prey (NBT Thick), then a Golden
 * Apple three times in a row (NBT Apples counts them) = Potion of Fury (FuryPotionItem); + Enchanted Golden Apple = Potion of Fury II; + Gunpowder = the splash one. Up to three at once, like any brewing. The vessel cannot use brewing stands at all.
 */
public final class BloodBrewing {
    private static final String THICK = "Thick", APPLES = "Apples";
    public static final int APPLES_NEEDED = 3;

    private BloodBrewing() {}

    public static boolean thick(ItemStack stack) {
        return stack.is(ModItems.BLOOD_OF_PREY.get()) && stack.hasTag() && stack.getTag().getBoolean(THICK);
    }

    /** Golden apples brewed into this thick blood so far. */
    public static int apples(ItemStack stack) {
        return thick(stack) ? stack.getTag().getInt(APPLES) : 0;
    }

    private static ItemStack thickBlood(int apples) {
        ItemStack stack = new ItemStack(ModItems.BLOOD_OF_PREY.get());
        stack.getOrCreateTag().putBoolean(THICK, true);
        if (apples > 0) stack.getTag().putInt(APPLES, apples);
        return stack;
    }

    /** One more golden apple: thick blood with one more, or the third one: the Potion of Fury. */
    private static ItemStack withApple(ItemStack in) {
        int n = apples(in) + 1;
        return n >= APPLES_NEEDED ? new ItemStack(ModItems.FURY_POTION.get()) : thickBlood(n);
    }

    /** One brewing step: input (bottle slot) + ingredient (top slot) -> output. */
    private record Step(java.util.function.Predicate<ItemStack> input, net.minecraft.world.item.Item ingredient,
                        java.util.function.UnaryOperator<ItemStack> output) implements IBrewingRecipe {
        @Override public boolean isInput(ItemStack stack) { return input.test(stack); }
        @Override public boolean isIngredient(ItemStack stack) { return stack.is(ingredient); }
        @Override public ItemStack getOutput(ItemStack in, ItemStack ing) {
            return isInput(in) && isIngredient(ing) ? output.apply(in) : ItemStack.EMPTY;
        }
    }

    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            event.enqueueWork(() -> {
                BrewingRecipeRegistry.addRecipe(new Step(s -> s.is(ModItems.BLOOD_OF_PREY.get()) && !thick(s), Items.NETHER_WART, in -> thickBlood(0)));
                BrewingRecipeRegistry.addRecipe(new Step(BloodBrewing::thick, Items.GOLDEN_APPLE, BloodBrewing::withApple));
                BrewingRecipeRegistry.addRecipe(new Step(s -> s.is(ModItems.FURY_POTION.get()) && com.mythicweapons.item.FuryPotionItem.tier(s) == 1,
                        Items.ENCHANTED_GOLDEN_APPLE, com.mythicweapons.item.FuryPotionItem::second));
                BrewingRecipeRegistry.addRecipe(new Step(s -> s.is(ModItems.FURY_POTION.get()) && !com.mythicweapons.item.FuryPotionItem.splash(s),
                        Items.GUNPOWDER, com.mythicweapons.item.FuryPotionItem::toSplash));
            });
        }

        private Setup() {}
    }

    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
    public static final class Guard {
        /** The vessel's blood refuses the brewing stand. */
        @SubscribeEvent
        public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
            if (!Vessel.is(event.getEntity()) || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof BrewingStandBlock)) return;
            if (event.getEntity().isShiftKeyDown() && !event.getEntity().getMainHandItem().isEmpty()) return; // placing a block beside it
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            if (event.getEntity() instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("message.mythicweapons.vessel.brewing")
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
        }

        private Guard() {}
    }
}
