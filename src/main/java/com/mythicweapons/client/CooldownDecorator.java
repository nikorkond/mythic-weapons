package com.mythicweapons.client;

import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.WeaponTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.IItemDecorator;

/**
 * Cooldowns on the weapon's slot (hotbar and inventories): the right-click ability as a vanilla-like
 * white sweep, the sneak ability as a thin bar in the weapon's colour along the top of the slot.
 */
public final class CooldownDecorator implements IItemDecorator {
    public static final CooldownDecorator INSTANCE = new CooldownDecorator();

    @Override
    public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        if (!(stack.getItem() instanceof MythicWeaponItem weapon)) return false;
        float partial = Minecraft.getInstance().getFrameTime();
        for (MythicWeaponItem.Ability a : weapon.getAbilities()) {
            float f = ClientCooldowns.fraction(a.key(), partial);
            if (f <= 0) continue;
            if (a.type().equals("rmb")) {
                g.fill(RenderType.guiOverlay(), x, y + Mth.floor(16 * (1 - f)), x + 16, y + 16, 0x7FFFFFFF);
            } else if (a.type().equals("shift_rmb")) {
                int w = Math.max(1, Math.round(13 * f));
                g.fill(RenderType.guiOverlay(), x + 2, y, x + 15, y + 2, 0xFF000000);
                g.fill(RenderType.guiOverlay(), x + 2, y, x + 2 + w, y + 1,
                        WeaponTheme.of(weapon.getWeaponId()).accent() | 0xFF000000);
            }
        }
        return false;
    }

    private CooldownDecorator() {}
}
