package com.mythicweapons.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The numbers left under the eyelids after the prophecy: the Pantheon's coordinates, with a line that runs out with them. */
public final class PantheonHud {
    private static final int FADE_IN = 15, FADE_OUT = 30;
    private static BlockPos at;
    private static int t, ticks;

    public static void show(BlockPos pos, int time) {
        at = pos;
        ticks = time;
        t = 0;
    }

    public static void clear() {
        at = null;
    }

    public static void tick(Minecraft mc) {
        if (at == null || mc.isPaused() || DreamScene.active() || HolyLight.covers()) return; // first open your eyes
        if (++t > ticks) at = null;
    }

    public static void render(GuiGraphics g, float partialTick, int width, int height) {
        if (at == null || t == 0 || DreamScene.active()) return;
        Minecraft mc = Minecraft.getInstance();
        float time = mc.isPaused() ? t : t + partialTick, alpha = Mth.clamp(Math.min(time / FADE_IN, (ticks - time) / FADE_OUT), 0, 1);
        if (alpha < 0.03f) return;
        int a = (int) (alpha * 255) << 24;
        Font font = mc.font;
        g.pose().pushPose();
        g.pose().translate(width / 2f, height * 0.6f, 0);
        line(g, font, Component.translatable("prophecy.mythicweapons.pantheon"), 0, 1.4f, a);
        line(g, font, Component.literal("X " + at.getX() + "   Y " + at.getY() + "   Z " + at.getZ()), 16, 2f, a);
        int half = (int) (70 * Mth.clamp(1 - time / ticks, 0, 1));
        g.fill(-half - 1, 37, half + 1, 40, a | 0xFFF8E4);
        g.fill(-half, 38, half, 39, a | 0xD08A1E);
        g.pose().popPose();
    }

    private static void line(GuiGraphics g, Font font, Component text, int y, float scale, int a) {
        g.pose().pushPose();
        g.pose().translate(0, y, 0);
        g.pose().scale(scale, scale, 1);
        font.drawInBatch8xOutline(text.getVisualOrderText(), -font.width(text) / 2f, 0, a | 0x7A4A0C, a | 0xFFF8E4, g.pose().last().pose(), g.bufferSource(), 0xF000F0);
        g.pose().popPose();
        g.flush();
    }

    private PantheonHud() {}
}
