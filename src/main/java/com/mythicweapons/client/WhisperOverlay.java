package com.mythicweapons.client;

import com.mojang.math.Axis;
import com.mythicweapons.item.BloodRingItem;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Blood Ring whispers scattered over the screen: tilted, trembling blood-red lines that fade in and out,
 * all around the edges (the middle with the crosshair stays clear).
 */
public final class WhisperOverlay {
    /** x, y: centre as a fraction of the screen; boxW, boxH: the tilted text's bounding box, also as fractions. */
    private record Line(Component text, float x, float y, float angle, float scale, long born, int lifeMs, int shakeSeed,
                        float boxW, float boxH) {}

    private static final List<Line> LINES = new ArrayList<>();
    private static final Random RND = new Random();
    private static final int FADE_IN = 600, FADE_OUT = 1200, TRIES = 60;
    /** The red pulse lasts this long after the latest whisper (whispers come every 4-8 s, so it runs through the event). */
    private static final int PULSE_AFTER = 9000, PULSE_FADE = 2500;
    private static long pulseUntil;
    /** Chat stays hidden until then (the event's whole length; 0 = shown). */
    private static long chatHiddenUntil;
    /** The question in the middle of the screen ("Do you crave revenge?"), shown until then; 0 = none. */
    private static long questionShown, questionUntil;
    /** What the middle text says: the question, or "Wrong choice" after "no". */
    private static String questionKey = "event.mythicweapons.blood_ring.question";
    private static boolean questionHint;
    /** Heartstop beat: phase in the current beat (0..1) and the last frame's time. */
    private static double hsPhase;
    private static long hsLast;
    /** Heart monitor: the last 3 s of Heartstop are a flat line; columns per second; samples (newest at monitorHead - 1). */
    private static final int FLATLINE_TICKS = 3 * 20;
    private static final double MONITOR_SPEED = 110;
    private static final float[] MONITOR = new float[2048];
    private static int monitorHead, monitorFilled;
    private static double hsColumns;
    /** Flat line beeps: ""p  p  p  p pppppppp"": a few slowing gaps, then so fast it is one tone. Times in ms from the flat start. */
    private static final int[] FLAT_BEEPS = {0, 420, 780, 1080, 1320, 1500};
    private static final int FLAT_TONE_GAP = 55;
    private static long flatStart;
    private static int flatBeep;
    /** Heartbeat shape points (t, height), like a hospital monitor: small P bump, Q dip, tall sharp R, S dip below, round T bump. */
    private static final double[][] ECG = {
            {0, 0}, {0.07, 0.12}, {0.14, 0},                                    // P
            {0.26, 0}, {0.29, -0.12}, {0.335, 1}, {0.385, -0.38}, {0.42, 0},     // Q R S
            {0.55, 0}, {0.65, 0.2}, {0.76, 0},                                  // T
            {1, 0}};
    private WhisperOverlay() {}

    /** One whisper: the main line a bit bigger, plus several other lines around the edges of the screen, never overlapping. */
    public static void whisper(int main, int count) {
        pulseUntil = System.currentTimeMillis() + PULSE_AFTER;
        spawn("event.mythicweapons.blood_ring.whisper.", main, count, false);
    }

    /** Blood Sea: the ring itself speaking (event.mythicweapons.blood_ring.sea.N), close around it in the middle of the screen, no pulse. */
    public static void whisperAroundRing(int main, int count) {
        spawn("event.mythicweapons.blood_ring.sea.", main, count, true);
    }

    /**
     * The Blood Ring telling its wearer something (RingHints): that line, big, around the edges of the screen, and a few
     * smaller echoes of it; it stays a little longer than a whisper, to be read.
     */
    public static void hint(String key) {
        pulseUntil = Math.max(pulseUntil, System.currentTimeMillis() + 3000);
        Component text = Component.translatable(key);
        place(i -> text, 3, false, 1.4f, 6500);
        QuietChat.add(text.copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)));
    }

    private static void spawn(String keyPrefix, int main, int count, boolean aroundRing) {
        int extra = aroundRing ? 5 + RND.nextInt(3) : 9 + RND.nextInt(4);
        place(i -> Component.translatable(keyPrefix + (i == 0 ? main : 1 + RND.nextInt(Math.max(1, count)))), extra, aroundRing, 1f, 0);
    }

    /** Line i (0 = the main one, bigger) for i = 0..extra; longer = extra milliseconds on screen. */
    private static void place(java.util.function.IntFunction<Component> lineAt, int extra, boolean aroundRing, float big, int longer) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        long now = System.currentTimeMillis();
        for (int i = 0; i <= extra; i++) {
            Component text = lineAt.apply(i);
            float scale = i == 0 ? 1.5f * big : 0.9f + RND.nextFloat() * 0.5f;
            boolean hint = big > 1f;
            if (hint) scale = Math.min(scale, (i == 0 ? 0.8f : 0.45f) * sw / Math.max(1, font.width(text))); // long lines: fit the screen
            float tilt = hint ? 5 : 14;
            float angle = -tilt + RND.nextFloat() * tilt * 2;
            double rad = Math.toRadians(angle);
            float w = font.width(text) * scale, h = 9 * scale;
            float pad = 6;
            float boxW = (float) (Math.abs(Math.cos(rad)) * w + Math.abs(Math.sin(rad)) * h + pad) / sw;
            float boxH = (float) (Math.abs(Math.sin(rad)) * w + Math.abs(Math.cos(rad)) * h + pad) / sh;
            if (boxW > 0.95f) continue; // wider than the screen: skip
            for (int tries = 0; tries < TRIES; tries++) {
                // a ring along the edges of the screen, or a tighter one around the ring in the middle
                double theta = RND.nextDouble() * Math.PI * 2;
                double r = aroundRing ? 0.22 + RND.nextDouble() * 0.38 : 0.72 + RND.nextDouble() * 0.28;
                float x = (float) (0.5 + Math.cos(theta) * r * 0.5);
                float y = (float) (0.5 + Math.sin(theta) * r * 0.5);
                x = Mth.clamp(x, boxW / 2 + 0.01f, 1 - boxW / 2 - 0.01f);
                y = Mth.clamp(y, boxH / 2 + 0.01f, 1 - boxH / 2 - 0.01f);
                if (Math.abs(x - 0.5f) < 0.3f && y + boxH / 2 > 0.84f) continue; // keep the hotbar clear
                float clearW = aroundRing ? 0.06f : 0.22f, clearH = aroundRing ? 0.07f : 0.2f;
                if (Math.abs(x - 0.5f) < clearW + boxW / 2 && Math.abs(y - 0.5f) < clearH + boxH / 2) continue; // the crosshair / the ring
                if (overlaps(x, y, boxW, boxH, now)) continue;
                LINES.add(new Line(text, x, y, angle, scale, now + i * 120L, 3500 + longer + RND.nextInt(2500), RND.nextInt(), boxW, boxH));
                break;
            }
        }
    }

    /** True if the box hits a line that is still on screen. */
    private static boolean overlaps(float x, float y, float w, float h, long now) {
        for (Line l : LINES) {
            if (now - l.born() > l.lifeMs()) continue;
            if (Math.abs(x - l.x()) * 2 < w + l.boxW() && Math.abs(y - l.y()) * 2 < h + l.boxH()) return true;
        }
        return false;
    }
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        long now = System.currentTimeMillis();
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        net.minecraft.world.effect.MobEffectInstance hs = player == null ? null : player.getEffect(com.mythicweapons.ModEffects.HEARTSTOP.get());
        if (hs != null) heartstop(g, width, height, now, hs.getDuration());
        else { hsLast = 0; hsPhase = 0; monitorFilled = 0; flatStart = 0; if (now < pulseUntil) pulse(g, width, height, now); }
        if (now < questionUntil) question(g, width, height, now);
        if (LINES.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        for (Iterator<Line> it = LINES.iterator(); it.hasNext(); ) {
            Line l = it.next();
            long age = now - l.born();
            if (age < 0) continue;
            if (age > l.lifeMs()) { it.remove(); continue; }
            float alpha = Math.min(1f, age / (float) FADE_IN);
            alpha = Math.min(alpha, (l.lifeMs() - age) / (float) FADE_OUT);
            int a = Mth.clamp((int) (alpha * 230), 0, 230);
            if (a < 8) continue; // the font draws nearly transparent text opaque
            // a slight tremble
            float sx = (float) Math.sin(now * 0.031 + l.shakeSeed()) * 0.7f;
            float sy = (float) Math.cos(now * 0.027 + l.shakeSeed() * 0.5) * 0.7f;
            g.pose().pushPose();
            g.pose().translate(l.x() * width + sx, l.y() * height + sy, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(l.angle()));
            g.pose().scale(l.scale(), l.scale(), 1);
            int w = font.width(l.text());
            Component styled = l.text().copy().withStyle(s -> s.withItalic(true));
            g.drawString(font, styled, -w / 2, -4, (a << 24) | BloodRingItem.BLOOD_RED, false);
            g.pose().popPose();
        }
    }

    /** Red vignette beating like a slow heart (one beat, a pause), plus a faint red tint over the whole screen. */
    private static void pulse(GuiGraphics g, int width, int height, long now) {
        float fade = Math.min(1f, (pulseUntil - now) / (float) PULSE_FADE);
        double phase = (now % 2000) / 2000.0;               // one heartbeat cycle: 2 s (slow)
        float beat = (float) beatAt(phase, 0.0);              // one beat per cycle
        drawPulse(g, width, height, (0.35f + 0.65f * beat) * fade);
    }

    /**
     * Heartstop: the beat gets faster every second (1.6 s at first, under 0.3 s at the end) and stronger, with a heartbeat
     * sound, and a heart monitor line runs across the screen. The last 3 s the heart stops: flat line, no sound.
     */
    private static void heartstop(GuiGraphics g, int width, int height, long now, int ticksLeft) {
        int second = Mth.clamp(25 - (ticksLeft + 19) / 20, 0, 24);
        boolean flat = ticksLeft <= FLATLINE_TICKS;
        double period = 1600 - second * 55;
        long dt = hsLast == 0 ? 0 : Math.min(200, now - hsLast);
        hsLast = now;
        double from = hsPhase, step = dt / period;
        hsPhase += step;
        if (hsPhase >= 1) {
            hsPhase -= Math.floor(hsPhase);
            if (!flat) Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, 1f + second * 0.02f, 1f));
        }
        // the monitor line: new columns come in from the right, one sample each
        hsColumns += dt * MONITOR_SPEED / 1000.0;
        int n = (int) hsColumns;
        hsColumns -= n;
        double window = Math.min(520, period * 0.9) / period;   // the beat's shape takes this part of the cycle
        for (int k = 1; k <= n; k++) {
            double ph = from + step * k / n;
            ph -= Math.floor(ph);
            MONITOR[monitorHead] = flat ? 0f : (float) ecg(ph / window);
            monitorHead = (monitorHead + 1) % MONITOR.length;
            if (monitorFilled < MONITOR.length) monitorFilled++;
        }
        if (flat) flatBeeps(now);
        else flatStart = 0;
        float intensity = 0.55f + 0.45f * second / 24f;
        float beat = flat ? 0f : (float) beatAt(hsPhase, 0.0);
        drawPulse(g, width, height, flat ? 1.3f : Math.min(1.3f, (0.3f + 0.9f * beat) * intensity));
        if (flat) {
            // the heart stopped: the screen floods with red until almost nothing is left
            float k = Mth.clamp(1f - (ticksLeft - 1) / (float) FLATLINE_TICKS, 0f, 1f);
            int a = (int) (Mth.sqrt(k) * 215);
            if (a > 0) g.fill(0, 0, width, height, (a << 24) | 0x6A000E);
        }
        drawMonitor(g, width, height);
    }

    /** The monitor's beep when the heart stops: separate beeps getting closer, then one long tone until death. */
    private static void flatBeeps(long now) {
        if (flatStart == 0) { flatStart = now; flatBeep = 0; }
        long t = now - flatStart;
        int played = 0;
        while (played < 3) {
            int k = flatBeep;
            long at = k < FLAT_BEEPS.length ? FLAT_BEEPS[k] : FLAT_BEEPS[FLAT_BEEPS.length - 1] + (long) (k - FLAT_BEEPS.length + 1) * FLAT_TONE_GAP;
            if (at > t) break;
            flatBeep++;
            if (t - at > 150) continue; // a lag spike: skip instead of a burst
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BIT.value(), 1.78f, 0.6f));
            played++;
        }
    }

    /** One heartbeat as on the icon: small bump up, dip, tall spike, deep dip, small bump, flat (t 0..1; flat outside). */
    private static double ecg(double t) {
        if (t <= 0 || t >= 1) return 0;
        for (int i = 1; i < ECG.length; i++) {
            if (t <= ECG[i][0]) {
                double a = ECG[i - 1][0], b = ECG[i][0];
                return Mth.lerp((t - a) / (b - a), ECG[i - 1][1], ECG[i][1]);
            }
        }
        return 0;
    }

    /** The heart monitor line across the middle of the screen; the newest sample on the right, older ones fade to the left. */
    private static void drawMonitor(GuiGraphics g, int width, int height) {
        int base = height / 2, amp = 34;
        int count = Math.min(monitorFilled, width);
        int prevY = Integer.MIN_VALUE;
        for (int i = 0; i < count; i++) {
            int x = width - 1 - i;
            float v = MONITOR[Math.floorMod(monitorHead - 1 - i, MONITOR.length)];
            int y = base - Math.round(v * amp);
            float age = i / (float) width;
            int a = Mth.clamp((int) (255 * (1f - age * age)), 0, 255);
            if (a < 8) break;
            int y0 = prevY == Integer.MIN_VALUE ? y : Math.min(y, prevY), y1 = prevY == Integer.MIN_VALUE ? y : Math.max(y, prevY);
            // one solid thick line (3 px wide so steep parts are as thick as flat ones)
            g.fill(x - 1, y0 - 2, x + 2, y1 + 2, (a << 24) | 0xC8001C);
            prevY = y;
        }
    }
    private static void drawPulse(GuiGraphics g, int width, int height, float strength) {
        int tint = (int) (strength * 40);
        if (tint > 0) g.fill(0, 0, width, height, (tint << 24) | 0x8A0012);
        int band = (int) (Math.min(width, height) * 0.28f), steps = 28;
        for (int i = 0; i < steps; i++) {
            float k = 1f - i / (float) steps;
            int a = Math.min(255, (int) (strength * 150 * k * k));
            if (a <= 0) continue;
            int color = (a << 24) | BloodRingItem.BLOOD_RED;
            int y0 = band * i / steps, y1 = band * (i + 1) / steps;
            g.fill(0, y0, width, y1, color);                          // top
            g.fill(0, height - y1, width, height - y0, color);        // bottom
            g.fill(y0, 0, y1, height, color);                         // left
            g.fill(width - y1, 0, width - y0, height, color);         // right
        }
    }

    /** A short sharp swell starting at {@code at} in the cycle (0..1). */
    private static double beatAt(double phase, double at) {
        double d = phase - at;
        if (d < 0 || d > 0.3) return 0;
        return Math.sin(d / 0.3 * Math.PI);
    }

    /** The question in big blood-red letters in the middle, slowly fading in, with a small hint under it. */
    private static void question(GuiGraphics g, int width, int height, long now) {
        Font font = Minecraft.getInstance().font;
        float in = Math.min(1f, (now - questionShown) / (questionHint ? 2500f : 400f));
        float out = Math.min(1f, (questionUntil - now) / 1500f);
        int a = Mth.clamp((int) (Math.min(in, out) * 255), 0, 255);
        if (a < 8) return;
        float sx = (float) Math.sin(now * 0.023) * 0.6f, sy = (float) Math.cos(now * 0.019) * 0.6f;
        Component q = Component.translatable(questionKey).withStyle(s -> s.withItalic(true));
        g.pose().pushPose();
        g.pose().translate(width / 2f + sx, height / 2f - 20 + sy, 0);
        g.pose().scale(3f, 3f, 1);
        g.drawString(font, q, -font.width(q) / 2, -4, (a << 24) | BloodRingItem.BLOOD_RED, true);
        g.pose().popPose();
        if (!questionHint) return;
        Component hint = Component.translatable("event.mythicweapons.blood_ring.question.hint");
        int ha = Mth.clamp((int) (a * 0.6f), 0, 255);
        if (ha >= 8) g.drawString(font, hint, (width - font.width(hint)) / 2, height / 2 + 4, (ha << 24) | 0x8A6A6A, false);
    }

    /** Show the question for this many ticks (0 hides it). */
    public static void ask(int ticks) {
        long now = System.currentTimeMillis();
        if (ticks <= 0) { questionUntil = Math.min(questionUntil, now + 1500); return; } // fade out
        show("event.mythicweapons.blood_ring.question", true, ticks);
    }

    /** "Wrong choice" in the middle for this many ticks. */
    public static void wrongChoice(int ticks) {
        show("event.mythicweapons.blood_ring.wrong_choice", false, ticks);
    }

    private static void show(String key, boolean hint, int ticks) {
        long now = System.currentTimeMillis();
        questionKey = key;
        questionHint = hint;
        questionShown = now;
        questionUntil = now + ticks * 50L;
    }

    /** Leaving the world clears whatever is still on screen. */
    public static void clear() {
        LINES.clear();
        pulseUntil = 0;
        chatHiddenUntil = 0;
        questionUntil = 0;
    }

    /** Hide the chat for this many ticks (0 shows it again). */
    public static void hideChat(int ticks) {
        chatHiddenUntil = ticks <= 0 ? 0 : System.currentTimeMillis() + ticks * 50L;
    }

    public static boolean chatHidden() {
        return System.currentTimeMillis() < chatHiddenUntil;
    }
}
