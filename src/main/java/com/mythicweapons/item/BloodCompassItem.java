package com.mythicweapons.item;

import com.mythicweapons.BloodMoon;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Compass of the Blood Moon: a compass (points to the spawn, client/ClientEvents gives it the vanilla needle),
 * shining, red name, and how many nights until the next blood moon (BloodMoon) in its tooltip and, held, above the
 * hotbar. Crafted: a compass with 4 Blood of Prey around it.
 */
public class BloodCompassItem extends Item {
    public BloodCompassItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer p) || level.getGameTime() % 20 != 0) return;
        if (!selected && p.getOffhandItem() != stack) return;
        p.displayClientMessage(BloodMoon.describe(p.getServer().overworld().getDayTime()).copy()
                .withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED)), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (level != null) tooltip.add(BloodMoon.describe(level.getDayTime()).copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED)));
    }
}
