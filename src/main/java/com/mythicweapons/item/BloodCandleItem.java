package com.mythicweapons.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Blood Candle: right click on a working tier I blood altar (BloodAltar.upgrade) and its blood moon rises,
 * BloodAltar.UPGRADE_KILLS mobs to kill before dawn, then the altar is tier II. Crafted: Blood of Prey in the middle,
 * Blood Hearts at the sides, Sacrificial Bones at the corners. The candle is used up either way.
 */
public class BloodCandleItem extends Item {
    public BloodCandleItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.blood_candle.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.mythicweapons.blood_candle.use", com.mythicweapons.BloodAltar.UPGRADE_KILLS).withStyle(ChatFormatting.GRAY));
    }
}
