package com.mythicweapons.client;

import com.mythicweapons.MythicWeapons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The hearts borrowed from the Blood Ring are drawn as blood hearts over the vanilla gold (absorption) ones, in the
 * same places; other absorption (golden apples) stays gold, before them.
 */
public final class BloodHearts {
    private static final ResourceLocation HEART = new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/blood_heart.png");
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    /** Borrowed health points, from the server (WhisperPacket -4). */
    private static int borrowed;

    private BloodHearts() {}

    public static void set(int amount) {
        borrowed = Math.max(0, amount);
    }

    public static void clear() {
        borrowed = 0;
    }

    /** After the vanilla health bar (it is the first thing on the left, so it starts 39 above the bottom). */
    public static void render(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (borrowed <= 0 || p == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        int absorb = Mth.ceil(p.getAbsorptionAmount());
        int blood = Math.min(borrowed, absorb);
        if (blood <= 0) return;
        int health = Mth.ceil(p.getHealth());
        float maxHealth = Math.max((float) p.getAttributeValue(Attributes.MAX_HEALTH), health);
        int rows = Mth.ceil((maxHealth + absorb) / 2f / 10f);
        int rowHeight = Math.max(10 - (rows - 2), 3);
        int left = width / 2 - 91, top = height - 39;
        int maxHearts = Mth.ceil(maxHealth / 2f);
        int absorbHearts = Mth.ceil(absorb / 2f);
        for (int i = maxHearts; i < maxHearts + absorbHearts; i++) {
            int k = (i - maxHearts) * 2;          // this heart's first absorption point
            if (k + 2 <= absorb - blood) continue; // a gold heart: not ours
            int x = left + (i % 10) * 8, y = top - (i / 10) * rowHeight;
            g.blit(ICONS, x, y, 16, 0, 9, 9);      // the empty container over the gold heart
            boolean half = k + 1 == absorb;
            g.blit(HEART, x, y, half ? 9 : 0, 0, 9, 9, 18, 9);
        }
    }
}