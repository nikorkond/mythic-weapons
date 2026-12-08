package com.mythicweapons.item;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Material of all mythic weapons: netherite-level, repaired with netherite ingots. */
public final class MythicTier implements Tier {
    public static final MythicTier INSTANCE = new MythicTier();

    @Override public int getUses() { return 2500; }
    @Override public float getSpeed() { return 9f; }
    @Override public float getAttackDamageBonus() { return 0f; }
    @Override public int getLevel() { return 4; }
    @Override public int getEnchantmentValue() { return 15; }
    @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.NETHERITE_INGOT); }

    private MythicTier() {}
}
