package com.mythicweapons.client;

import com.mythicweapons.Power;
import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.WeaponTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Power bar in place of the experience bar while a mythic weapon is in the main hand. Looks like the
 * experience bar: the game's own empty bar, a continuous fill in the weapon's colours that grows as Power
 * charges ((Power + charge of the next point) / MAX), and the current Power where the level number is.
 */
public final class PowerHud {
    @SuppressWarnings("removal")
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    private static final int BAR_W = 182, BAR_H = 5;

    /** True when the Power bar replaces the experience bar. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && !mc.options.hideGui && mc.player.jumpableVehicle() == null
                && !mc.player.isSpectator()
                && mc.player.getMainHandItem().getItem() instanceof MythicWeaponItem;
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        MythicWeaponItem weapon = (MythicWeaponItem) mc.player.getMainHandItem().getItem();
        WeaponTheme theme = WeaponTheme.of(weapon.getWeaponId());
        gui.setupOverlayRenderState(true, false);

        int x = screenWidth / 2 - BAR_W / 2, y = screenHeight - 32 + 3; // same place as the experience bar
        int power = ClientPower.get();
        float flash = ClientPower.gainFlash(partialTick);
        float progress = power >= Power.MAX ? 1f : (power + ClientPower.charge(partialTick)) / Power.MAX;

        // empty bar: the vanilla experience bar background
        g.blit(ICONS, x, y, 0, 64, BAR_W, BAR_H);

        // fill: three rows like the experience bar (light, main, dark), inside the black outline
        int fill = Math.round((BAR_W - 2) * progress);
        if (fill > 0) {
            int light = theme.light(), main = theme.accent(), dark = mix(theme.accent(), 0xFF000000, 0.35f);
            if (flash > 0) {
                light = mix(light, 0xFFFFFFFF, flash);
                main = mix(main, 0xFFFFFFFF, flash);
                dark = mix(dark, 0xFFFFFFFF, flash * 0.7f);
            }
            g.fill(x + 1, y + 1, x + 1 + fill, y + 2, light);
            g.fill(x + 1, y + 2, x + 1 + fill, y + 3, main);
            g.fill(x + 1, y + 3, x + 1 + fill, y + 4, dark);
            // notches between Power points, darker like the experience bar's marks
            for (int i = 1; i < Power.MAX; i++) {
                int nx = x + 1 + Math.round((BAR_W - 2) * i / (float) Power.MAX);
                if (nx < x + 1 + fill) g.fill(nx, y + 1, nx + 1, y + 4, mix(dark, 0xFF000000, 0.4f));
            }
        }

        // current Power where the experience level is, outlined in black like it
        String text = String.valueOf(power);
        Font font = gui.getFont();
        int tx = (screenWidth - font.width(text)) / 2, ty = screenHeight - 31 - 4;
        g.drawString(font, text, tx + 1, ty, 0xFF000000, false);
        g.drawString(font, text, tx - 1, ty, 0xFF000000, false);
        g.drawString(font, text, tx, ty + 1, 0xFF000000, false);
        g.drawString(font, text, tx, ty - 1, 0xFF000000, false);
        g.drawString(font, text, tx, ty, flash > 0 ? mix(theme.title(), 0xFFFFFFFF, flash) : theme.title(), false);
    }

    private static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int gr = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private PowerHud() {}
}
