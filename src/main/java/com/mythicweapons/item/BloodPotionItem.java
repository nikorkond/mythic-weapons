package com.mythicweapons.item;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A blood potion, made at a blood altar (BloodAltar) with Blood of Prey instead of water: the vanilla potion's effects,
 * but each for only DURATION; the only potions the vessel can drink (Vessel.onStartEating). The effects are custom
 * effects (PotionUtils), so drinking, the tooltip and the colour work as for any potion; NBT BloodPotion keeps which
 * vanilla potion it copies, for its name.
 */
public class BloodPotionItem extends PotionItem {
    public static final int DURATION = 20 * 20;
    private static final String KEY = "BloodPotion", NAME = "BloodName", BOOST = "Boost";

    public BloodPotionItem() {
        super(new Properties().stacksTo(1));
    }

    public static ItemStack of(Potion potion) {
        return of(potion, 0);
    }

    /** The potion, every effect boost levels higher (a tier II altar's; shines). */
    public static ItemStack of(Potion potion, int boost) {
        ItemStack stack = new ItemStack(com.mythicweapons.ModItems.BLOOD_POTION.get());
        ResourceLocation id = ForgeRegistries.POTIONS.getKey(potion);
        if (id != null) stack.getOrCreateTag().putString(KEY, id.toString());
        List<MobEffectInstance> effects = new ArrayList<>();
        for (MobEffectInstance e : potion.getEffects()) {
            effects.add(new MobEffectInstance(e.getEffect(), e.getEffect().isInstantenous() ? 1 : DURATION, e.getAmplifier() + boost));
        }
        PotionUtils.setCustomEffects(stack, effects);
        if (boost > 0) stack.getTag().putBoolean(BOOST, true);
        return stack;
    }

    /** A potion with no vanilla one to copy: one effect for DURATION, named item.mythicweapons.blood_potion.effect.<name>. */
    public static ItemStack custom(String name, net.minecraft.world.effect.MobEffect effect, int amplifier) {
        ItemStack stack = new ItemStack(com.mythicweapons.ModItems.BLOOD_POTION.get());
        stack.getOrCreateTag().putString(NAME, name);
        stack.getTag().putBoolean(BOOST, true);
        PotionUtils.setCustomEffects(stack, List.of(new MobEffectInstance(effect, DURATION, amplifier)));
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(BOOST);
    }

    /** The vanilla potion it copies (for the name), or water. */
    public static Potion copies(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(KEY)) return Potions.WATER;
        Potion p = ForgeRegistries.POTIONS.getValue(ResourceLocation.tryParse(stack.getTag().getString(KEY)));
        return p == null ? Potions.WATER : p;
    }

    /** "Blood Potion of Swiftness": the vanilla potion's name inside ours. */
    @Override
    public Component getName(ItemStack stack) {
        Component vanilla = stack.hasTag() && stack.getTag().contains(NAME)
                ? Component.translatable("item.mythicweapons.blood_potion.effect." + stack.getTag().getString(NAME))
                : Component.translatable(copies(stack).getName("item.minecraft.potion.effect."));
        return Component.translatable("item.mythicweapons.blood_potion.named", vanilla).withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED));
    }
}
