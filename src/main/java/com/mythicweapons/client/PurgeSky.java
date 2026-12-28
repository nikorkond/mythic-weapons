package com.mythicweapons.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The overworld sky, with the Purge''s blood moon on top: while it is on, the fog turns blood red, blood rain falls
 * and the screen has a faint red tint. Otherwise exactly vanilla (it replaces the overworld effects, same behaviour).
 */
public final class PurgeSky extends DimensionSpecialEffects.OverworldEffects {
    private static boolean active;

    public static void setActive(boolean on) {
        active = on;
    }

    private static boolean on(ClientLevel level) {
        return level != null && level.dimension() == Level.OVERWORLD && (active || com.mythicweapons.BloodMoon.up(level));
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
        if (on(Minecraft.getInstance().level)) return new Vec3(0.28, 0.01, 0.02);
        return super.getBrightnessDependentFogColor(fog, brightness);
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture,
                                     double camX, double camY, double camZ) {
        if (!on(level)) return false;
        BloodSeaSky.drawRain(level, ticks, partialTick, lightTexture, camX, camY, camZ);
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        if (!on(level)) return false;
        BloodSeaSky.rainSound(Minecraft.getInstance());
        return true;
    }

    /** A faint red over everything while the blood moon is up. */
    public static void renderTint(GuiGraphics g, int width, int height) {
        if (on(Minecraft.getInstance().level)) g.fill(0, 0, width, height, 0x28700008);
    }

    public static void clear() {
        active = false;
    }
}