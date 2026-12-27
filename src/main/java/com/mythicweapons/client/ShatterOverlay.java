package com.mythicweapons.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The Blood Ring goes on and the screen breaks like glass: cracks run out from the middle, then the picture falls apart
 * in shards, leaving black; the server moves the player home meanwhile, and the world fades back in.
 */
public final class ShatterOverlay {
    private static final int CRACK_MS = 1500, FALL_MS = 1500, BLACK_MS = 1000, FADE_MS = 1000;
    private static final int RAYS = 11;
    private static final float[] RADII = {0, 22, 55, 105, 180, 290, 2000};

    private static long start;      // 0 = not running
    private static float[][][] pts; // [ray][ring] -> {x, y}, in screen fractions scaled at render
    private static float[][] shard; // per shard: vx, vy, spin, delay
    private static ResourceLocation tex;
    private static DynamicTexture dyn;
    private static boolean shattered;

    private ShatterOverlay() {}

    public static void start() {
        release();
        Random rnd = new Random();
        start = System.currentTimeMillis();
        shattered = false;
        pts = new float[RAYS][RADII.length][];
        double base = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < RAYS; i++) {
            for (int k = 0; k < RADII.length; k++) {
                double a = base + Math.PI * 2 * i / RAYS + (k == 0 ? 0 : (rnd.nextDouble() - 0.5) * 0.35);
                float r = RADII[k] * (k == 0 ? 0 : 0.85f + rnd.nextFloat() * 0.3f);
                pts[i][k] = new float[]{(float) Math.cos(a) * r, (float) Math.sin(a) * r};
            }
        }
        shard = new float[RAYS * (RADII.length - 1)][];
        for (int i = 0; i < RAYS; i++) {
            for (int k = 0; k < RADII.length - 1; k++) {
                double a = base + Math.PI * 2 * (i + 0.5) / RAYS;
                float speed = 30 + rnd.nextFloat() * 90;
                shard[i * (RADII.length - 1) + k] = new float[]{(float) Math.cos(a) * speed, (float) Math.sin(a) * speed - 40,
                        (rnd.nextFloat() - 0.5f) * 5f, (RADII.length - 2 - k) * 70 + rnd.nextInt(120)};
            }
        }
        play(0.8f);
    }

    public static boolean active() {
        return start != 0;
    }

    public static void render(GuiGraphics g, int width, int height) {
        if (start == 0) return;
        long t = System.currentTimeMillis() - start;
        if (t > CRACK_MS + FALL_MS + BLACK_MS + FADE_MS) { release(); start = 0; return; }
        float cx = width / 2f, cy = height / 2f;
        if (t < CRACK_MS) {
            float grow = 1 - (float) Math.pow(1 - t / (float) CRACK_MS, 3);
            cracks(g, cx, cy, grow * (Math.max(width, height) * 0.8f), 0, 0);
            return;
        }
        if (t > CRACK_MS + FALL_MS + BLACK_MS) {
            // back home: the black fades out over the world
            int a = fadeAlpha(t);
            if (a > 0) g.fill(0, 0, width, height, a << 24);
            return;
        }
        g.flush();
        if (!shattered) {
            shattered = true;
            capture(); // the picture as it is now, to break into pieces
            play(0.6f);
        }
        long ft = t - CRACK_MS;
        g.fill(0, 0, width, height, 0xFF000000);
        g.flush();
        if (ft < FALL_MS + 400 && tex != null) shards(g, width, height, cx, cy, ft / 1000f);
    }
    private static void cracks(GuiGraphics g, float cx, float cy, float reach, float ox, float oy) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int pass = 0; pass < 2; pass++) {
            float w = pass == 0 ? 2.2f : 0.9f;
            int color = pass == 0 ? 0x70000000 : 0xE8F4F4F4;
            for (int i = 0; i < RAYS; i++) {
                for (int k = 0; k < RADII.length - 1; k++) {
                    float r0 = RADII[k], r1 = RADII[k + 1];
                    if (reach <= r0) continue;
                    float f = Mth.clamp((reach - r0) / (r1 - r0), 0, 1);
                    float[] a = pts[i][k], c = pts[i][k + 1];
                    line(b, m, cx + a[0], cy + a[1], cx + Mth.lerp(f, a[0], c[0]), cy + Mth.lerp(f, a[1], c[1]), w, color);
                    // the ring cracks between rays, once the crack front is past them
                    if (k >= 1 && k < RADII.length - 1 && reach > r0 * 1.25f) {
                        float[] n = pts[(i + 1) % RAYS][k];
                        line(b, m, cx + a[0], cy + a[1], cx + n[0], cy + n[1], w, color);
                    }
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void line(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float w, int color) {
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        int a = color >>> 24, r = color >> 16 & 255, gr = color >> 8 & 255, bl = color & 255;
        b.vertex(m, x0 + nx, y0 + ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x1 + nx, y1 + ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x1 - nx, y1 - ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x0 - nx, y0 - ny, 0).color(r, gr, bl, a).endVertex();
    }

    /** The captured picture cut along the cracks, each piece falling and turning on its own. */
    private static void shards(GuiGraphics g, int width, int height, float cx, float cy, float secs) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);
        int rings = RADII.length - 1;
        for (int i = 0; i < RAYS; i++) {
            for (int k = 0; k < rings; k++) {
                float[] s = shard[i * rings + k];
                float st = Math.max(0, secs - s[3] / 1000f);
                float[][] q = {pts[i][k], pts[(i + 1) % RAYS][k], pts[(i + 1) % RAYS][k + 1], pts[i][k + 1]};
                float mx = 0, my = 0;
                for (float[] p : q) { mx += p[0] / 4; my += p[1] / 4; }
                float ox = s[0] * st, oy = s[1] * st + 700 * st * st, ang = s[2] * st;
                float cos = Mth.cos(ang), sin = Mth.sin(ang);
                float[][] v = new float[4][];
                for (int n = 0; n < 4; n++) {
                    float px = q[n][0] - mx, py = q[n][1] - my;
                    v[n] = new float[]{cx + mx + ox + px * cos - py * sin, cy + my + oy + px * sin + py * cos,
                            (cx + q[n][0]) / width, (cy + q[n][1]) / height};
                }
                int[] tri = {0, 1, 2, 0, 2, 3};
                for (int n : tri) b.vertex(m, v[n][0], v[n][1], 0).uv(v[n][2], v[n][3]).endVertex();
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void capture() {
        Minecraft mc = Minecraft.getInstance();
        try {
            NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            dyn = new DynamicTexture(img);
            tex = mc.getTextureManager().register("mythicweapons_shatter", dyn);
        } catch (RuntimeException e) {
            tex = null;
        }
    }

    private static void play(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, pitch, 1f));
    }

    private static void release() {
        if (tex != null) Minecraft.getInstance().getTextureManager().release(tex);
        tex = null;
        dyn = null;
    }

    public static void clear() {
        release();
        start = 0;
    }

    /** Milliseconds since the start, or -1. */
    public static long elapsed() {
        return start == 0 ? -1 : System.currentTimeMillis() - start;
    }

    public static int fadeAlpha(long t) {
        long f = t - CRACK_MS - FALL_MS - BLACK_MS;
        if (f < 0) return 255;
        return Mth.clamp((int) (255 * (1 - f / (float) FADE_MS)), 0, 255);
    }
}