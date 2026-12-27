package com.mythicweapons;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Just Enough Items: none of the mod's items (weapons, altars, ring, jar...) nor its blood can be found in the list.
 * JEI finds this class by its annotation and only when JEI is installed; without JEI it is never loaded.
 */
@JeiPlugin
public class JeiHide implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation(MythicWeapons.MOD_ID, "hide");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        List<ItemStack> items = ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e -> e.getKey().location().getNamespace().equals(MythicWeapons.MOD_ID))
                .map(e -> new ItemStack(e.getValue()))
                .filter(s -> !s.isEmpty())
                .toList();
        if (!items.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, items);

        List<FluidStack> fluids = ForgeRegistries.FLUIDS.getEntries().stream()
                .filter(e -> e.getKey().location().getNamespace().equals(MythicWeapons.MOD_ID))
                .map(e -> new FluidStack(e.getValue(), 1000))
                .filter(s -> !s.isEmpty())
                .toList();
        if (!fluids.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(ForgeTypes.FLUID_STACK, fluids);
    }
}
