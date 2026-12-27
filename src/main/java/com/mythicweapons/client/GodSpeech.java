package com.mythicweapons.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * The False God's words (FalseGod, packet -7): one line at a time, large, in the upper middle of the screen, fading in
 * and out; lang falsegod.mythicweapons.line.N.
 */
public final class GodSpeech {
    private static final int FADE_IN = 10, HOLD = 110, FADE_OUT = 15;
    /** Lines from here on are spoken by the heart (Vessel, item/HeartJarItem). */
    private static final int FIRST_HEART_LINE = 41, LAST_HEART_LINE = 56;
    private static int line;
    private static long shownAt;

    public static void say(int n) {
        line = n;
        shownAt = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
    }

    public static void clear() {
        line = 0;
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (line == 0 || mc.level == null) return;
        float age = mc.level.getGameTime() - shownAt + partialTick;
        float alpha = age < FADE_IN ? age / FADE_IN : age < FADE_IN + HOLD ? 1f : 1f - (age - FADE_IN - HOLD) / FADE_OUT;
        if (alpha <= 0.02f) return;
        Font font = mc.font;
        float scale = 2f;
        var lines = font.split(Component.translatable("falsegod.mythicweapons.line." + line), (int) (width * 0.8f / scale));
        int a = Mth.clamp((int) (alpha * 255), 4, 255) << 24;
        g.pose().pushPose();
        g.pose().translate(width / 2f, height * 0.22f, 0);
        g.pose().scale(scale, scale, 1);
        int y = -lines.size() * (font.lineHeight + 2) / 2;
        // from the heart (in the vessel, lines 41+, or in the jar): blood red; on the Blood Sea: pale
        boolean heart = line >= FIRST_HEART_LINE && line <= LAST_HEART_LINE;
        int color = heart ? 0xE01822 : 0xF2D6C8, shadow = heart ? 0x240002 : 0x3A0006;
        for (FormattedCharSequence l : lines) {
            int x = -font.width(l) / 2;
            g.drawString(font, l, x + 1, y + 1, a | shadow, false);
            g.drawString(font, l, x, y, a | color, false);
            y += font.lineHeight + 2;
        }
        g.pose().popPose();
    }

    private GodSpeech() {}
}
