package com.mythicweapons.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mythicweapons.GodScene;
import com.mythicweapons.HolyEntity;
import com.mythicweapons.HolyRealm;
import com.mythicweapons.LesserGodEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The sky over THE HOLY's sea: blue above, warm gold at the horizon, and a huge sun that always hangs right behind his
 * head, from wherever you look; its path of glints lies on the water.
 */
public final class HolySky extends DimensionSpecialEffects {
    private static final ResourceLocation SUN = HolyRenderer.tex("holy_sun"), RAYS = HolyRenderer.tex("holy_rays"), PATH = HolyRenderer.tex("holy_path");
    /** Gold over the horizon (also the fog), then pale, then blue. */
    private static final float[] HORIZON = {1f, 0.86f, 0.62f}, MIDDLE = {0.80f, 0.90f, 0.96f}, TOP = {0.33f, 0.66f, 0.96f};

    public HolySky() {
        super(Float.NaN, true, SkyType.NORMAL, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
        return fog;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public float[] getSunriseColor(float time, float partialTicks) {
        return null;
    }

    static boolean here(Minecraft mc) {
        return mc.level != null && mc.level.dimension() == HolyRealm.HOLY_SEA;
    }

    /** Blind (Alyg's dark): no sun, no gold, only the game's own black. */
    private static boolean dark(Minecraft mc) {
        return mc.player != null && mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
    }

    /** The fog is exactly the sky's colour at the horizon, so the sea has no edge. */
    public static void fogColor(net.minecraftforge.client.event.ViewportEvent.ComputeFogColor event) {
        if (!here(Minecraft.getInstance()) || dark(Minecraft.getInstance()) || event.getCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) return;
        event.setRed(HORIZON[0]);
        event.setGreen(HORIZON[1]);
        event.setBlue(HORIZON[2]);
    }

    /** A golden haze far away: the water melts into the sky. */
    public static void fog(net.minecraftforge.client.event.ViewportEvent.RenderFog event) {
        if (!here(Minecraft.getInstance()) || dark(Minecraft.getInstance()) || event.getMode() != net.minecraft.client.renderer.FogRenderer.FogMode.FOG_TERRAIN
                || event.getType() != net.minecraft.world.level.material.FogType.NONE) return;
        event.setNearPlaneDistance(event.getFarPlaneDistance() * 0.3f);
        event.setCanceled(true); // = use these distances
    }

    private static HolyEntity god(ClientLevel level, Vec3 near) {
        var found = level.getEntitiesOfClass(HolyEntity.class, net.minecraft.world.phys.AABB.ofSize(near, 256, 64, 256));
        return found.isEmpty() ? null : found.get(0);
    }

    /** From the camera to the sun: through his head; before he is there, low in the east. */
    private static Vec3 sun(ClientLevel level, Vec3 eye, float partialTick) {
        HolyEntity god = god(level, eye);
        if (god == null) return new Vec3(1, 0.22, 0).normalize();
        Vec3 d = HolyRenderer.head(god, partialTick).subtract(eye);
        return d.lengthSqr() < 0.01 ? new Vec3(1, 0.22, 0).normalize() : d.normalize();
    }

    /** Where to look at the one who speaks: THE HOLY, or a lesser god. */
    private static Vec3 face(ClientLevel level, Vec3 eye, float partialTick) {
        HolyEntity god = god(level, eye);
        if (god != null) return HolyRenderer.head(god, partialTick).add(0, -0.7, 0);
        var lesser = level.getEntitiesOfClass(LesserGodEntity.class, net.minecraft.world.phys.AABB.ofSize(eye, 128, 64, 128));
        return lesser.isEmpty() ? null : LesserGodRenderer.head(lesser.get(0), partialTick).add(0, -0.4, 0);
    }

    /** Meeting a lesser god you stand and watch; only in the dark you walk (to Alyg). */
    public static void still(net.minecraft.client.player.Input in) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && GodScene.near(mc.player) && !dark(mc)) DreamScene.stop(in);
    }

    /** While he speaks, the listener's eyes turn to him, softly. */
    public static void look(Minecraft mc, float partialTick) {
        if (!here(mc) || mc.player == null || mc.isPaused() || dark(mc) || !GodSpeech.holySpeaks()) return;
        Vec3 eye = mc.player.getEyePosition(partialTick);
        Vec3 face = face(mc.level, eye, partialTick);
        if (face == null) return;
        Vec3 d = face.subtract(eye);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        float k = 1 - (float) Math.pow(0.02, Math.min(0.1f, mc.getDeltaFrameTime() / 20f)); // the same speed at any frame rate
        mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()) * k);
        mc.player.setXRot(mc.player.getXRot() + (pitch - mc.player.getXRot()) * k);
        mc.player.yRotO = mc.player.getYRot();
        mc.player.xRotO = mc.player.getXRot();
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack pose, Camera camera, Matrix4f projection,
                             boolean isFoggy, Runnable setupFog) {
        if (dark(Minecraft.getInstance())) return true;
        Matrix4f m = pose.last().pose();
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        // rings of the dome, from straight down to straight up
        float[] angles = {-90, -2, 1, 5, 10, 17, 26, 38, 55, 72, 90};
        for (int i = 0; i + 1 < angles.length; i++) {
            buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int s = 0; s <= 24; s++) {
                float a = s * Mth.TWO_PI / 24;
                dome(buf, m, a, angles[i]);
                dome(buf, m, a, angles[i + 1]);
            }
            BufferUploader.drawWithShader(buf.end());
        }
        Vec3 d = sun(level, camera.getPosition(), partialTick);
        float t = ticks + partialTick;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        disc(buf, m, d, SUN, 95, 0, 0.8f);
        disc(buf, m, d, RAYS, 85, t * 0.03f, 0.35f);
        disc(buf, m, d, SUN, 62, 0, 1f);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true;
    }

    private static void dome(BufferBuilder buf, Matrix4f m, float around, float degrees) {
        float e = degrees * Mth.DEG_TO_RAD, flat = Mth.cos(e) * 100;
        float k = Mth.clamp((degrees - 1) / 25f, 0, 1), l = Mth.clamp((degrees - 26) / 50f, 0, 1);
        buf.vertex(m, Mth.cos(around) * flat, Mth.sin(e) * 100, Mth.sin(around) * flat)
                .color(Mth.lerp(l, Mth.lerp(k, HORIZON[0], MIDDLE[0]), TOP[0]), Mth.lerp(l, Mth.lerp(k, HORIZON[1], MIDDLE[1]), TOP[1]),
                        Mth.lerp(l, Mth.lerp(k, HORIZON[2], MIDDLE[2]), TOP[2]), 1f).endVertex();
    }

    /** A square light in the sky, 100 away in direction d, turned by {@code angle} (radians). */
    private static void disc(BufferBuilder buf, Matrix4f m, Vec3 d, ResourceLocation texture, float half, float angle, float bright) {
        Vec3 right = d.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(d);
        Vec3 r = right.scale(Math.cos(angle) * half).add(up.scale(Math.sin(angle) * half));
        Vec3 u = up.scale(Math.cos(angle) * half).subtract(right.scale(Math.sin(angle) * half));
        Vec3 c = d.scale(100);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(bright, bright, bright, 1);
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < 4; i++) {
            int a = i == 1 || i == 2 ? 1 : -1, b = i >= 2 ? 1 : -1;
            Vec3 p = c.add(r.scale(a)).add(u.scale(b));
            buf.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv((a + 1) / 2f, (1 - b) / 2f).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
    }

    /** The sun's path: glints lying on the water from you to him and on to the horizon; after the water is drawn. */
    public static void renderPath(net.minecraftforge.client.event.RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !here(mc) || dark(mc)) return;
        Vec3 eye = event.getCamera().getPosition(), sun = sun(mc.level, eye, event.getPartialTick());
        double y = -1 + 0.9 - eye.y; // just over the drawn water
        if (y > -0.1) return;
        Vec3 f = new Vec3(sun.x, 0, sun.z);
        if (f.lengthSqr() < 1e-3) return;
        f = f.normalize();
        Vec3 side = new Vec3(-f.z, 0, f.x);
        float scroll = (event.getRenderTick() + event.getPartialTick()) * 0.004f;
        Matrix4f m = event.getPoseStack().last().pose();
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, PATH);
        buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_TEX_COLOR);
        // the picture stays on the water while you walk
        double walked = eye.x * f.x + eye.z * f.z;
        for (int i = 0; i <= 24; i++) {
            double far = 1.5 + i * i * 0.16, wide = 1.6 + far * 0.09;
            float v = (float) ((far + walked) / 8) + scroll, k = Mth.clamp(i / 5f, 0, 1) * (1 - Mth.clamp((i - 18) / 6f, 0, 1));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 p = f.scale(far).add(side.scale(s * wide));
                buf.vertex(m, (float) p.x, (float) y, (float) p.z).uv((s + 1) / 2f, -v).color(k, k, k, 1f).endVertex();
            }
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }
}
