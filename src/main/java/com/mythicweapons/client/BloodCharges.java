package com.mythicweapons.client;

import com.mythicweapons.BloodRingEvent;
import com.mythicweapons.MythicWeapons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Blood charges of the Blood Ring: a row of drops right above the hunger bar, full ones from the right, like food. */
public final class BloodCharges {
    private static final ResourceLocation DROP = new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/blood_drop.png");
    public static final int MAX = 10;
    /** From the server (WhisperPacket -5). */
    private static int charges;

    private BloodCharges() {}

    public static void set(int n) {
        charges = Math.max(0, Math.min(MAX, n));
    }

    public static int get() {
        return charges;
    }

    public static void clear() {
        charges = 0;
    }

    /** Drawn after the food bar, on the next row up (and the air bubbles move above it). Only while the ring is worn. */
    public static void render(ForgeGui gui, GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !gui.shouldDrawSurvivalElements() || !BloodRingEvent.hasBlood(mc.player)) return;
        int right = width / 2 + 91, top = height - gui.rightHeight;
        gui.rightHeight += 10;
        for (int i = 0; i < MAX; i++) {
            int x = right - i * 8 - 9;
            g.blit(DROP, x, top, i < charges ? 0 : 9, 0, 9, 9, 18, 9);
        }
    }
}