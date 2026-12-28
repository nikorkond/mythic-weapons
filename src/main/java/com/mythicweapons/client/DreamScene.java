package com.mythicweapons.client;

import com.mythicweapons.LesserGod;
import com.mythicweapons.Prophecy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;

/**
 * The prophecy's cutscenes (Prophecy, packet -15). 1 (and 3 + a lesser god, with his own words and light): you lie in bed and cannot sleep: the eyelids fall and open again, you
 * lie on your back, on one side, on the other, a light shines under your eyelids, and they close for good; THE HOLY's
 * white light takes over (HolyLight). 2: you wake up: the eyes open, close, open, and you are on your feet.
 */
public final class DreamScene {
    /** How open the eyes are: {tick, 0 closed .. 1 open}. */
    private static final float[][] SLEEP = {{0, 1}, {30, 0}, {46, 0}, {64, 0.62f}, {100, 0.52f}, {112, 0}, {124, 0}, {138, 0.55f}, {170, 0.45f},
            {180, 0}, {192, 0}, {206, 0.48f}, {222, 0.32f}, {228, 0.06f}, {237, 0.4f}, {250, 0.24f}, {258, 0}, {268, 0.22f}, {282, 0.1f}, {298, 0}};
    private static final float[][] WAKE = {{0, 0}, {14, 0}, {28, 0.3f}, {38, 0}, {50, 0}, {68, 0.55f}, {78, 0.18f}, {100, 1}};
    /** The words under it: {from, to}, lang dream.mythicweapons.N. */
    private static final int[][] WORDS = {{26, 66}, {70, 114}, {134, 182}, {202, 252}, {272, 330}};
    private static final int LEFT = 117, RIGHT = 185, UP = 44; // when the pose changes, always behind closed eyes

    /** The light under the eyelids: THE HOLY's, and each lesser god's (0 = Alyg brings none). */
    private static final int LIGHT = 0xFFE9B0;
    private static final int[] GODS_LIGHT = {0xFFCF4A, 0xFF6A1A, 0xB46BE8, 0};

    private static int mode, t;
    /** Whose dream it is, null = THE HOLY's. */
    private static LesserGod god;
    private static float yaw;

    public static void start(int scene) {
        Minecraft mc = Minecraft.getInstance();
        clear();
        mode = scene > 2 ? 1 : scene;
        god = scene > 2 ? LesserGod.values()[scene - 3] : null;
        if (mc.player == null) return;
        yaw = mc.player.getYRot();
        if (mode == 1) {
            mc.player.setForcedPose(Pose.SLEEPING);
            if (mc.screen != null && !mc.screen.isPauseScreen()) mc.setScreen(null); // the bed's screen
        }
    }

    public static void clear() {
        if (mode != 0 && Minecraft.getInstance().player != null) Minecraft.getInstance().player.setForcedPose(null);
        mode = t = 0;
    }

    static boolean active() {
        return mode != 0;
    }

    public static void tick(Minecraft mc) {
        if (mode == 0 || mc.player == null || mc.isPaused()) return;
        if (mode == 2 && HolyLight.covers()) return; // still in the light
        t++;
        mc.player.setForcedPose(lying() ? Pose.SLEEPING : null);
        // asleep: black until the light is all white; awake: over
        if (mode == 1 && (t > 40 && HolyLight.covers() || t > Prophecy.SLEEP_TICKS + 200) || mode == 2 && t > WAKE[WAKE.length - 1][0]) clear();
    }

    private static boolean lying() {
        return mode == 1 || mode == 2 && t < UP;
    }

    private static float open(float time) {
        float[][] keys = mode == 1 ? SLEEP : WAKE;
        for (int i = 1; i < keys.length; i++) {
            if (time >= keys[i][0]) continue;
            float k = (time - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0]);
            return Mth.lerp(k * k * (3 - 2 * k), keys[i - 1][1], keys[i][1]);
        }
        return keys[keys.length - 1][1];
    }

    /** The head on the pillow: on the back looking up, then on one side, then on the other. */
    public static void camera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (mode == 0 || !lying()) return;
        float time = t + (float) event.getPartialTick(), sway = Mth.sin(time * 0.05f), sway2 = Mth.sin(time * 0.031f + 1);
        boolean back = mode == 2 || t < LEFT;
        float side = back ? 0 : t < RIGHT ? -1 : 1;
        event.setYaw(yaw + side * 50 + sway * 2.5f);
        event.setPitch((back ? -68 : -14) + sway2 * 3);
        event.setRoll(side * 74 + sway2 * 3);
    }

    public static void still(net.minecraft.client.player.Input in) {
        if (mode != 0) stop(in);
    }

    static void stop(net.minecraft.client.player.Input in) {
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    public static void render(GuiGraphics g, float partialTick, int width, int height) {
        if (mode == 0) return;
        Minecraft mc = Minecraft.getInstance();
        float time = mc.isPaused() ? t : t + partialTick;
        // a dark room, whatever the time of day
        float night = mode == 1 ? Mth.clamp(time / 34f, 0, 1) : 1 - Mth.clamp((time - 50) / 45f, 0, 1);
        g.fill(0, 0, width, height, (int) (night * 150) << 24 | 0x060A1C);
        // the light that comes at the end
        float glow = mode == 1 ? Mth.clamp((time - 190) / 80f, 0, 1) * (0.75f + 0.25f * Mth.sin(time * 0.2f)) : 0;
        int light = god == null ? LIGHT : GODS_LIGHT[god.ordinal()];
        if (glow > 0.01f && light != 0) { // strongest in the middle of the eye
            int a = (int) (glow * 235) << 24 | light, none = (int) (glow * 60) << 24 | light;
            g.fillGradient(0, height / 6, width, height / 2, none, a);
            g.fillGradient(0, height / 2, width, height * 5 / 6, a, none);
        }

        float open = open(time);
        if (open < 0.999f) {
            int step = 4; // the lids are pixels too
            for (int x = 0; x < width; x += step) {
                float u = (x + step / 2f) / width * 2 - 1;
                int gap = open <= 0.001f ? 0 : Math.round(height * open * (1.02f - 0.47f * u * u) / step) * step;
                int top = height / 2 - gap, bottom = height / 2 + gap, x1 = Math.min(width, x + step);
                if (top > 0) g.fill(x, 0, x1, top, 0xFF000000);
                if (bottom < height) g.fill(x, bottom, x1, height, 0xFF000000);
                for (int i = 0; i < 4 && gap > i * step; i++) { // lashes: a soft edge
                    int a = (int) ((0.7f - i * 0.17f) * 255) << 24;
                    g.fill(x, top + i * step, x1, top + (i + 1) * step, a);
                    g.fill(x, bottom - (i + 1) * step, x1, bottom - i * step, a);
                }
            }
        }
        if (mode != 1) return;
        Font font = mc.font;
        for (int i = 0; i < WORDS.length; i++) {
            if (time < WORDS[i][0] || time > WORDS[i][1]) continue;
            float alpha = Math.min(1, Math.min((time - WORDS[i][0]) / 10f, (WORDS[i][1] - time) / 10f));
            int a = (int) (alpha * 255);
            if (a < 5) continue;
            Component text = Component.translatable("dream.mythicweapons." + (i + 1) + (i == 3 && god != null ? "." + god.id : "")).withStyle(s -> s.withItalic(true));
            g.pose().pushPose();
            g.pose().translate(width / 2f, height * 0.8f, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.drawString(font, text, -font.width(text) / 2, 0, a << 24 | 0xE9E4D6, true);
            g.pose().popPose();
        }
    }

    private DreamScene() {}
}
