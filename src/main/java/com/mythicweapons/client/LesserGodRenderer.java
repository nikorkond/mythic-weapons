package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mythicweapons.LesserGod;
import com.mythicweapons.LesserGodEntity;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A lesser god: the figure of his statue, but alive, in colour, twice a player. By his structure he has his back to you
 * and looks up at it; before you he faces you and holds something out, softly swaying (small golden scales, a lantern).
 * Textures and the things held: tools/gen-statues.mjs.
 */
public class LesserGodRenderer extends EntityRenderer<LesserGodEntity> {
    /** What hangs from the hand of each god (assets/.../statues). */
    private static final Map<LesserGod, String> HELD = Map.of(LesserGod.KAIROS, "kairos_scales", LesserGod.XIUHTECUHTLI, "xiuhtecuhtli_lantern");
    private static final float SCALE = 2f;
    private static final int LIGHT = 0xF000F0;

    private final PlayerModel<LivingEntity> model;
    private final Map<LesserGod, StatueRenderer.Mesh> held = new EnumMap<>(LesserGod.class);

    public LesserGodRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
    }

    @Override
    public ResourceLocation getTextureLocation(LesserGodEntity entity) {
        return HolyRenderer.tex(entity.god().id);
    }

    static Vec3 head(LesserGodEntity god, float partialTicks) {
        return god.getPosition(partialTicks).add(0, 28 / 16f * SCALE, 0);
    }

    @Override
    public void render(LesserGodEntity god, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = god.tickCount + partialTicks, breath = Mth.sin(t * 0.05f);
        boolean watching = god.watching();
        Vec3 look = entityRenderDispatcher.camera.getPosition().subtract(god.getPosition(partialTicks));
        pose.pushPose();
        // -Z towards his structure, or towards the camera
        pose.mulPose(Axis.YP.rotationDegrees(270f - (watching ? god.getYRot() + 90 : (float) Math.toDegrees(Mth.atan2(look.z, look.x)))));

        pose.pushPose();
        pose.scale(-SCALE, -SCALE, SCALE);
        pose.translate(0, -1.501, 0);
        HolyRenderer.stand(model);
        model.head.xRot = watching ? -0.35f : 0.1f; // up at it, or down at you
        model.hat.copyFrom(model.head);
        model.leftArm.zRot = -0.05f - (breath + 1) * 0.02f;
        if (watching) model.rightArm.zRot = -model.leftArm.zRot;
        else model.rightArm.xRot = -Mth.HALF_PI; // it hangs from this hand
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.renderToBuffer(pose, new HolyRenderer.Bright(buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(god)))), LIGHT, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        pose.popPose();

        if (!watching) {
            pose.scale(SCALE / 16f, SCALE / 16f, SCALE / 16f);
            pose.translate(6, 19.8, -8);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.045f) * 3.5f));
            pose.translate(-6, -19.8, 8);
            StatueRenderer.draw(held.computeIfAbsent(god.god(), g -> StatueRenderer.load(HELD.get(g))), pose, buffers, LIGHT);
        }
        pose.popPose();
        super.render(god, yaw, partialTicks, pose, buffers, light);
    }
}
