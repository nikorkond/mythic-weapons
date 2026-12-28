package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mythicweapons.LesserGod;
import com.mythicweapons.LesserGodEntity;
import com.mythicweapons.ModItems;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * A lesser god: the figure of his statue, but alive, in colour, twice a player. By his structure he has his back to you;
 * before you he faces you. Each has his own poses and his own greeting (GodPoses), on the jointed bones of the cross
 * scene, and holds something: small golden scales, a lantern, an empty bowl in both hands, the cloth Alyg gives you.
 * Textures and the things held: tools/gen-statues.mjs.
 */
public class LesserGodRenderer extends EntityRenderer<LesserGodEntity> {
    /** What hangs from the hand of each god (assets/.../statues). */
    private static final Map<LesserGod, String> HELD = Map.of(LesserGod.KAIROS, "kairos_scales", LesserGod.XIUHTECUHTLI, "xiuhtecuhtli_lantern",
            LesserGod.NESTIS, "nestis_bowl");
    private static final float SCALE = 2f;
    private static final int LIGHT = 0xF000F0;

    private final Map<LesserGod, StatueRenderer.Mesh> held = new EnumMap<>(LesserGod.class);

    public LesserGodRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(LesserGodEntity entity) {
        return HolyRenderer.tex(entity.god().id);
    }

    /** One of a player's blocks (CrossSceneRig is a little smaller than a block). */
    private static final float K = SCALE / 0.9375f;

    static Vec3 head(LesserGodEntity god, float partialTicks) {
        return god.getPosition(partialTicks).add(0, GodPoses.of(god, partialTicks).headAt.y * K, 0);
    }

    @Override
    public void render(LesserGodEntity god, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = god.tickCount + partialTicks;
        boolean watching = god.watching() && god.god() != LesserGod.ALYG;
        CrossSceneRig rig = GodPoses.of(god, partialTicks);
        Vec3 look = entityRenderDispatcher.camera.getPosition().subtract(god.getPosition(partialTicks));
        pose.pushPose();
        // -Z towards his structure, or towards the camera
        pose.mulPose(Axis.YP.rotationDegrees(270f - (watching ? god.getYRot() + 90 : (float) Math.toDegrees(Mth.atan2(look.z, look.x)))));
        pose.scale(K, K, K);
        CrossSceneRenderer.drawSkin(rig, pose, new HolyRenderer.Bright(buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(god)))), LIGHT);

        if (!watching) {
            // what he holds, in 1/16 of a player's block; it always hangs straight down
            if (god.god() == LesserGod.NESTIS) { // between both hands
                pose.translate((rig.grip.x + rig.gripL.x) / 2, (rig.grip.y + rig.gripL.y) / 2, (rig.grip.z + rig.gripL.z) / 2);
                pose.scale(CrossSceneRig.PX, CrossSceneRig.PX, CrossSceneRig.PX);
                pose.translate(0, -17.2, 11);
            } else {
                pose.translate(rig.grip.x, rig.grip.y, rig.grip.z);
                pose.scale(CrossSceneRig.PX, CrossSceneRig.PX, CrossSceneRig.PX);
                pose.translate(0, -1.8, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.045f) * 3.5f));
                if (god.god() == LesserGod.ALYG) pose.translate(0, -3.3, -1.5);
                else pose.translate(-6, -19.8, 8);
            }
            if (god.god() == LesserGod.ALYG) {
                pose.scale(9, 9, 9);
                Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(ModItems.BLINDFOLD.get()), ItemDisplayContext.FIXED, LIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, god.level(), 0);
            } else StatueRenderer.draw(held.computeIfAbsent(god.god(), g -> StatueRenderer.load(HELD.get(g))), pose, buffers, LIGHT);
        }
        pose.popPose();
        super.render(god, yaw, partialTicks, pose, buffers, light);
    }
}
