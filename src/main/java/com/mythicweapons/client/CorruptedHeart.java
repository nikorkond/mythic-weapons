package com.mythicweapons.client;

import com.mythicweapons.MythicWeapons;
import com.mythicweapons.Vessel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * The False God's vessel on the client (Vessel): his heart, first on the left, drawn over the vanilla one (shaking and
 * bobbing with it); it beats while he is ready to save them and goes black while he is hungry. Also the red of the
 * blood frenzy and the moments he takes the eyes.
 */
public final class CorruptedHeart {
    private static final ResourceLocation HEART = new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/corrupted_heart.png");
    private static final RandomSource RANDOM = RandomSource.create();
    private static int flags;
    private static long frenzyUntil, lookUntil;
    private static int lookAt = -1;

    private CorruptedHeart() {}

    /** WhisperPacket -8: 1 = a vessel, 2 = ready to save, 4 = hungry. */
    public static void set(int f) {
        flags = f;
        Vessel.clientMarked = (f & 1) != 0;
    }

    /** -9: the blood frenzy, for this many ticks. */
    public static void frenzy(int ticks) {
        frenzyUntil = now() + ticks;
    }

    /** -10: he turns the eyes to this entity for a moment. */
    public static void look(int entityId) {
        lookAt = entityId;
        lookUntil = now() + Vessel.TAKEOVER_LOOK;
    }

    public static void clear() {
        set(0);
        frenzyUntil = lookUntil = 0;
        lookAt = -1;
    }

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** After the vanilla health bar, where its first heart is (same shake as vanilla: Gui.renderPlayerHealth/renderHearts). */
    public static void render(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if ((flags & 1) == 0 || p == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        int health = Mth.ceil(p.getHealth());
        if (health <= 0) return;
        int absorb = Mth.ceil(p.getAbsorptionAmount());
        float maxHealth = Math.max((float) p.getAttributeValue(Attributes.MAX_HEALTH), health);
        int hearts = Mth.ceil(maxHealth / 2f) + Mth.ceil(absorb / 2f);
        int ticks = mc.gui.getGuiTicks();
        int x = width / 2 - 91, y = height - 39;
        // vanilla draws the hearts from the last to the first, one random shake each when low
        if (health + absorb <= 4) {
            RANDOM.setSeed(ticks * 312871L);
            for (int i = hearts - 1; i > 0; i--) RANDOM.nextInt(2);
            y += RANDOM.nextInt(2);
        }
        if (p.hasEffect(MobEffects.REGENERATION) && ticks % Mth.ceil(maxHealth + 5f) == 0) y -= 2;
        boolean hungry = (flags & 4) != 0;
        if (hungry) g.setColor(0.25f, 0.12f, 0.14f, 1f);
        int w = health == 1 ? 5 : 9;
        // ready to save: a slow double beat, a pixel bigger
        int beat = ticks % 30;
        if ((flags & 2) != 0 && (beat < 3 || (beat >= 6 && beat < 9))) {
            g.pose().pushPose();
            g.pose().translate(x + 4.5f, y + 4.5f, 0);
            g.pose().scale(11f / 9f, 11f / 9f, 1f);
            g.blit(HEART, -5, -5, 0, 0, w, 9, 9, 9);
            g.pose().popPose();
        } else g.blit(HEART, x, y, 0, 0, w, 9, 9, 9);
        g.setColor(1f, 1f, 1f, 1f);
    }

    /** Over everything: the frenzy's red edges, and darker edges while he holds the eyes. */
    public static void renderScreen(GuiGraphics g, int width, int height) {
        long left = frenzyUntil - now();
        boolean looking = lookUntil > now();
        if (left <= 0 && !looking) return;
        float a = looking ? 0.45f : Math.min(1f, left / 20f) * (0.35f + 0.1f * Mth.sin(now() * 0.8f));
        int edge = ((int) (a * 255) << 24) | (looking ? 0x200000 : 0x8A0010);
        int band = Math.max(8, height / 6);
        g.fillGradient(0, 0, width, band, edge, edge & 0x00FFFFFF);
        g.fillGradient(0, height - band, width, height, edge & 0x00FFFFFF, edge);
        for (int i = 0; i < band; i++) {
            int c = (((int) (a * 255 * (1f - i / (float) band))) << 24) | (edge & 0x00FFFFFF);
            g.fill(i, 0, i + 1, height, c);
            g.fill(width - i - 1, 0, width - i, height, c);
        }
    }

    /** Every frame while he holds the eyes: the camera turns hard towards the prey. */
    public static void steer(Minecraft mc, float partialTick) {
        if (lookUntil <= now() || mc.player == null || mc.level == null) return;
        Entity prey = mc.level.getEntity(lookAt);
        if (prey == null || !prey.isAlive()) { lookUntil = 0; return; }
        Vec3 eye = mc.player.getEyePosition(partialTick);
        Vec3 d = prey.getPosition(partialTick).add(0, prey.getBbHeight() * 0.8, 0).subtract(eye);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        float ny = mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()) * 0.25f;
        float np = mc.player.getXRot() + (pitch - mc.player.getXRot()) * 0.25f;
        mc.player.setYRot(ny);
        mc.player.setXRot(np);
        mc.player.yRotO = ny;
        mc.player.xRotO = np;
        mc.player.setYHeadRot(ny);
    }
}
