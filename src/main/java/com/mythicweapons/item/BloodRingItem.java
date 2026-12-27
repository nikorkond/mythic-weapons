package com.mythicweapons.item;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * The Blood Ring artifact, worn in Curios' ring slot: while worn the heart holds only half the blood (-10 max health).
 * Cursed: once on, it cannot be taken off (only in creative) and it stays on through death. Its tooltip only describes how it looks.
 */
public class BloodRingItem extends Item implements ICurioItem {
    public static final int BLOOD_RED = 0xB3001B;
    /** Max health taken while the ring is worn: 10 at every tier (tier II changes the look and the borrowed hearts' time). */
    public static double healthTaken(ItemStack stack) {
        return 10;
    }

    /** The ring's tier, NBT BloodTier: 1 at first, 2 after the Purge (see Purge). */
    public static int tier(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("BloodTier") ? Math.max(1, stack.getTag().getInt("BloodTier")) : 1;
    }

    public static void setTier(ItemStack stack, int tier) {
        stack.getOrCreateTag().putInt("BloodTier", tier);
    }

    /** The way to tier III: die 10 different ways with a tier II ring (NBT Deaths: the damage types already died of). */
    public static final int DEATHS_FOR_III = 10;

    public static List<String> deaths(ItemStack stack) {
        List<String> out = new java.util.ArrayList<>();
        if (stack.hasTag()) {
            net.minecraft.nbt.ListTag list = stack.getTag().getList("Deaths", net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) out.add(list.getString(i));
        }
        return out;
    }

    /** Remembers a way of dying; false if the ring knew it already. */
    public static boolean addDeath(ItemStack stack, String way) {
        if (deaths(stack).contains(way)) return false;
        net.minecraft.nbt.ListTag list = stack.getOrCreateTag().getList("Deaths", net.minecraft.nbt.Tag.TAG_STRING);
        list.add(net.minecraft.nbt.StringTag.valueOf(way));
        stack.getTag().put("Deaths", list);
        return true;
    }

    /** It shimmers once it has drunk at the altar. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return tier(stack) >= 2;
    }

    public BloodRingItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(BLOOD_RED));
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext slot, UUID uuid, ItemStack stack) {
        // The health it takes is kept by BloodRingPower.keepHealthTaken: Curios does not put its modifiers back on
        // the new player after a death, so the ring came back with 20 hearts.
        return HashMultimap.create();
    }

    /** Cursed: it cannot be taken off, except in creative. */
    @Override
    public boolean canUnequip(SlotContext slot, ItemStack stack) {
        return slot.entity() instanceof net.minecraft.world.entity.player.Player p && p.isCreative();
    }

    /** Cursed: it stays on the finger through death. */
    @Override
    public top.theillusivec4.curios.api.type.capability.ICurio.DropRule getDropRule(SlotContext slot,
            net.minecraft.world.damagesource.DamageSource source, int looting, boolean recentlyHit, ItemStack stack) {
        return top.theillusivec4.curios.api.type.capability.ICurio.DropRule.ALWAYS_KEEP;
    }

    /** No "Ring" slot line, no "-10 Max Health": the tooltip only says how it looks. */
    @Override
    public List<Component> getSlotsTooltip(List<Component> tooltips, ItemStack stack) {
        return List.of();
    }

    @Override
    public List<Component> getAttributesTooltip(List<Component> tooltips, ItemStack stack) {
        return List.of();
    }

    @Override
    public boolean showAttributesTooltip(String identifier, ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) {
            tooltip.add(Component.translatable("item.mythicweapons.blood_ring.look." + i)
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
        }
        // the deaths, as notches cut into the band (still only how it looks)
        if (tier(stack) == 2) {
            int n = Math.min(DEATHS_FOR_III, deaths(stack).size());
            tooltip.add(Component.translatable("item.mythicweapons.blood_ring.notches", n, DEATHS_FOR_III)
                    .withStyle(s -> s.withColor(BLOOD_RED).withItalic(true)));
            // the False God's order (FalseGod)
            var tag = stack.hasTag() ? stack.getTag() : new net.minecraft.nbt.CompoundTag();
            Component order = switch (tag.getInt(com.mythicweapons.FalseGod.KEY_QUEST)) {
                case com.mythicweapons.FalseGod.QUEST_REVENGE -> tag.contains(com.mythicweapons.FalseGod.KEY_TARGET_NAME)
                        ? Component.translatable("item.mythicweapons.blood_ring.order.revenge", tag.getString(com.mythicweapons.FalseGod.KEY_TARGET_NAME))
                        : Component.translatable("item.mythicweapons.blood_ring.order.revenge_next");
                case com.mythicweapons.FalseGod.QUEST_OFFERINGS -> Component.translatable("item.mythicweapons.blood_ring.order.offerings",
                        tag.getList(com.mythicweapons.FalseGod.KEY_OFFERINGS, net.minecraft.nbt.Tag.TAG_STRING).size(), com.mythicweapons.FalseGod.OFFERINGS);
                case com.mythicweapons.FalseGod.QUEST_VESSEL -> Component.translatable("item.mythicweapons.blood_ring.order.vessel",
                        tag.getInt(com.mythicweapons.FalseGod.KEY_VESSEL), com.mythicweapons.FalseGod.VESSEL_DEATHS);
                default -> tag.getBoolean(com.mythicweapons.FalseGod.KEY_CALLED)
                        ? Component.translatable("item.mythicweapons.blood_ring.order.called") : null;
            };
            if (order != null) tooltip.add(order.copy().withStyle(s -> s.withColor(0xD04040)));
        }
    }
}