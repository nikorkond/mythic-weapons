package com.mythicweapons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mythicweapons.BloodRingEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The Blood Sea's sky: always midnight with a full moon (fixed_time in the dimension type), no clouds, dark-red fog,
 * and it always rains blood: vanilla rain streaks drawn in blood red.
 */
public final class BloodSeaSky extends DimensionSpecialEffects {
    private static final ResourceLocation RAIN = new ResourceLocation("textures/environment/rain.png");
    private static final float R = 0.62f, G = 0.02f, B = 0.05f;
    /** The ring's lines in lang (event.mythicweapons.blood_ring.sea.N), and ticks to the next whisper on the Blood Sea. */
    private static final int WHISPER_LINES = 16;
    private static int whisperIn = 40;
    /** Which way each column's streak faces the camera (as vanilla's rainSizeX/Z). */
    private static final float[] SIZE_X = new float[1024], SIZE_Z = new float[1024];

    static {
        for (int i = 0; i < 32; i++) {
            for (int j = 0; j < 32; j++) {
                float dx = j - 16, dz = i - 16, len = Mth.sqrt(dx * dx + dz * dz);
                SIZE_X[i << 5 | j] = len == 0 ? 0 : -dz / len;
                SIZE_Z[i << 5 | j] = len == 0 ? 0 : dx / len;
            }
        }
    }

    public BloodSeaSky() {
        super(Float.NaN, true, SkyType.NORMAL, false, false);
    }

    /**
     * Visiting the False God you can only walk straight on, towards him (the camera already faces him): no backing
     * off, no sidestepping, no jumping, no sneaking.
     */
    public static void onlyForward(net.minecraft.client.player.Input in) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level.dimension() != BloodRingEvent.BLOOD_SEA) return;
        if (!com.mythicweapons.GodFalls.nearRing(mc.player.getX(), mc.player.getZ())) return; // at the falls: free
        if (mc.level.getEntitiesOfClass(com.mythicweapons.FalseGodEntity.class, mc.player.getBoundingBox().inflate(48)).isEmpty()) return;
        in.forwardImpulse = Math.max(0, in.forwardImpulse);
        in.down = false;
        in.leftImpulse = 0;
        in.left = false;
        in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /**
     * On the Blood Sea you cannot look away from the ring, or from the False God when he is there (his face): every
     * frame the camera turns back.
     */
    public static void lookAtRing(Minecraft mc, float partialTick) {
        if (mc.level == null || mc.player == null || mc.level.dimension() != BloodRingEvent.BLOOD_SEA) return;
        if (!com.mythicweapons.GodFalls.nearRing(mc.player.getX(), mc.player.getZ())) return; // at the falls: look where you like
        Vec3 eye = mc.player.getEyePosition(partialTick);
        Vec3 target = BloodRingEvent.RING_AT.add(0, -0.2, 0); // a bit below the ring
        var gods = mc.level.getEntitiesOfClass(com.mythicweapons.FalseGodEntity.class, mc.player.getBoundingBox().inflate(48));
        if (!gods.isEmpty()) target = gods.get(0).position().add(0, 6.3, 0); // his face (floats 1.2, head at ~5.1 of 5.4)
        Vec3 d = target.subtract(eye);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        if (flat < 0.5) return; // standing right under it: no spinning
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, flat) * Mth.RAD_TO_DEG);
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        mc.player.setYHeadRot(yaw);
        mc.player.yHeadRotO = yaw;
    }

    /** No vanilla rain ticking (splashes, sounds): see tick. */
    @Override
    public boolean tickRain(ClientLevel level, int ticks, net.minecraft.client.Camera camera) {
        return true;
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
        return fog; // stays dark red at midnight instead of going black
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    /**
     * The Blood Sea's rain is drawn always, without the vanilla rain level (which would hide the moon and darken the sky),
     * so its sound is played here: rain around the player every few ticks, as vanilla does.
     */
    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.level.dimension() != BloodRingEvent.BLOOD_SEA || mc.isPaused()) return;
        mc.level.setRainLevel(0f);
        if (com.mythicweapons.GodFalls.nearRing(mc.player.getX(), mc.player.getZ()) && --whisperIn <= 0) {
            whisperIn = 80 + mc.level.random.nextInt(81); // every 4-8 s, as in the event
            WhisperOverlay.whisperAroundRing(1 + mc.level.random.nextInt(WHISPER_LINES), WHISPER_LINES);
            Vec3 side = Vec3.directionFromRotation(0, mc.player.getYRot() + (mc.level.random.nextBoolean() ? 90 : -90)).scale(1.5).add(mc.player.getEyePosition());
            mc.level.playLocalSound(side.x, side.y, side.z, net.minecraft.sounds.SoundEvents.SOUL_ESCAPE,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.9f, 0.6f + mc.level.random.nextFloat() * 0.2f, false);
            mc.level.playLocalSound(side.x, side.y, side.z, net.minecraft.sounds.SoundEvents.AMBIENT_CAVE.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.6f, 1.6f + mc.level.random.nextFloat() * 0.3f, false);
        }
        rainSound(mc);
    }

    /** Rain sound around the player, as vanilla plays it (one call per tick). */
    public static void rainSound(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        RandomSource rnd = mc.level.random;
        if (rnd.nextInt(3) == 0) {
            Vec3 at = mc.player.position().add(rnd.nextGaussian() * 4, -0.5, rnd.nextGaussian() * 4);
            mc.level.playLocalSound(at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.WEATHER_RAIN,
                    net.minecraft.sounds.SoundSource.WEATHER, 0.2f, 1f, false);
        }
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture,
                                     double camX, double camY, double camZ) {
        drawRain(level, ticks, partialTick, lightTexture, camX, camY, camZ);
        return true;
    }

    /** Vanilla rain streaks drawn in blood red, at full strength (also used by the Purge's overworld sky). */
    public static void drawRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture,
                                double camX, double camY, double camZ) {
        float rain = 1f; // always
        lightTexture.turnOnLightLayer();
        int cx = Mth.floor(camX), cy = Mth.floor(camY), cz = Mth.floor(camZ);
        int r = Minecraft.useFancyGraphics() ? 10 : 5;
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.setShader(GameRenderer::getParticleShader);
        RenderSystem.setShaderTexture(0, RAIN);
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = cz - r; z <= cz + r; z++) {
            for (int x = cx - r; x <= cx + r; x++) {
                int idx = (z - cz + 16) * 32 + x - cx + 16;
                double sx = SIZE_X[idx] * 0.5, sz = SIZE_Z[idx] * 0.5;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int y0 = Math.max(cy - r, top), y1 = Math.max(cy + r, top);
                if (y0 == y1) continue;
                long seed = (long) x * x * 3121 + x * 45238971L ^ (long) z * z * 418711 + z * 13761L;
                RandomSource rnd = RandomSource.create(seed);
                int t = (int) (ticks + seed & 31);
                float v = -((float) t + partialTick) / 32f * (3f + rnd.nextFloat());
                double dx = x + 0.5 - camX, dz = z + 0.5 - camZ;
                float dist = (float) Math.sqrt(dx * dx + dz * dz) / r;
                float alpha = ((1f - dist * dist) * 0.5f + 0.5f) * rain;
                pos.set(x, Math.max(top, cy), z);
                int light = LevelRenderer.getLightColor(level, pos);
                double x0 = x - camX + 0.5, z0 = z - camZ + 0.5;
                buf.vertex(x0 - sx, y1 - camY, z0 - sz).uv(0f, y0 * 0.25f + v).color(R, G, B, alpha).uv2(light).endVertex();
                buf.vertex(x0 + sx, y1 - camY, z0 + sz).uv(1f, y0 * 0.25f + v).color(R, G, B, alpha).uv2(light).endVertex();
                buf.vertex(x0 + sx, y0 - camY, z0 + sz).uv(1f, y1 * 0.25f + v).color(R, G, B, alpha).uv2(light).endVertex();
                buf.vertex(x0 - sx, y0 - camY, z0 - sz).uv(0f, y1 * 0.25f + v).color(R, G, B, alpha).uv2(light).endVertex();
            }
        }
        tess.end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        lightTexture.turnOffLightLayer();
        
    }
}