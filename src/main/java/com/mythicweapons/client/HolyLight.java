package com.mythicweapons.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.util.Mth;

/** The white light that takes you to THE HOLY's sea and back (packet -12): grows, stays while the world loads, fades. */
public final class HolyLight {
    private static final int HOLD_MS = 900, FADE_MS = 2600, LONGEST_MS = 30000;
    private static long start, fadeFrom; // 0 = not running / not fading yet
    private static int grow;
    private static boolean moved;

    /** All white after this many ticks; 0: the server has moved you, it may fade (loading that world can take long). */
    public static void start(int ticks) {
        moved = ticks == 0;
        if (moved) return;
        start = Util.getMillis();
        fadeFrom = 0;
        grow = Math.max(1, ticks * 50);
    }

    public static void clear() {
        start = 0;
    }

    /** All white now (nothing under it can be seen). */
    static boolean covers() {
        return start != 0 && fadeFrom == 0 && Util.getMillis() - start >= grow;
    }

    public static void render(GuiGraphics g, int width, int height) {
        if (start == 0) return;
        long now = Util.getMillis();
        if (fadeFrom == 0 && now - start > grow + HOLD_MS && (moved || now - start > LONGEST_MS) && !(Minecraft.getInstance().screen instanceof ReceivingLevelScreen)) fadeFrom = now;
        float k = fadeFrom == 0 ? Mth.clamp((now - start) / (float) grow, 0, 1) : 1 - (now - fadeFrom) / (float) FADE_MS;
        if (k <= 0) {
            start = fadeFrom == 0 ? start : 0;
            return;
        }
        k = k * k * (3 - 2 * k);
        g.fill(0, 0, width, height, (int) (k * 255) << 24 | 0xFFFBEE);
    }

    private HolyLight() {}
}
