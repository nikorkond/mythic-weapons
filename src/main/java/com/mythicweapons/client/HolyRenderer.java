package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mythicweapons.HolyEntity;
import com.mythicweapons.MythicWeapons;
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
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * THE HOLY: the statue's figure, hooded and white, three times a player, floating with three pairs of wings of light
 * and the broken halo. He always faces the one who looks, holding a hand out to them, and the glare of the sun behind
 * him covers his face. Textures: tools/gen-holy.mjs and gen-statues.mjs.
 */
public class HolyRenderer extends EntityRenderer<HolyEntity> {
    static ResourceLocation tex(String name) { return new ResourceLocation(MythicWeapons.MOD_ID, "textures/entity/" + name + ".png"); }
    private static final ResourceLocation SKIN = tex("the_holy"), HALO = tex("holy_halo"), GLARE = tex("holy_glare"), RAYS = tex("holy_rays");
    private static final ResourceLocation[] WINGS = {tex("holy_wing_1"), tex("holy_wing_2"), tex("holy_wing_3")};
    private static final float SCALE = 3f;
    private static final int LIGHT = 0xF000F0;

    private final PlayerModel<LivingEntity> model;

    public HolyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public ResourceLocation getTextureLocation(HolyEntity entity) {
        return SKIN;
    }

    private static float lift(float t) {
        return 1.1f + Mth.sin(t * 0.04f) * 0.15f; // floats over the water
    }

    /** The middle of his head: the sun is always right behind it (HolySky). */
    static Vec3 head(HolyEntity god, float partialTicks) {
        return god.getPosition(partialTicks).add(0, lift(god.tickCount + partialTicks) + 28 / 16f * SCALE, 0);
    }

    @Override
    public void render(HolyEntity god, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = god.tickCount + partialTicks;
        Vec3 look = entityRenderDispatcher.camera.getPosition().subtract(god.getPosition(partialTicks));
        pose.pushPose();
        pose.translate(0, lift(t), 0);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(270f - (float) Math.toDegrees(Mth.atan2(look.z, look.x)))); // -Z towards the camera
        // the lower wings further back
        for (int i = 2; i >= 0; i--) wing(pose, buffers.getBuffer(RenderType.entityTranslucent(WINGS[i])), 0.45f + i * 0.05f, t, 16 - i * 3, 7 - i, 0.045f + i * 0.007f, i * 1.7f);

        pose.pushPose();
        pose.scale(-SCALE, -SCALE, SCALE);
        pose.translate(0, -1.501, 0);
        stand(model);
        model.head.xRot = 0.12f; // looks down at you
        model.hat.copyFrom(model.head);
        float breath = Mth.sin(t * 0.05f);
        model.rightArm.xRot = -1.05f + breath * 0.04f; // held out to you
        model.rightArm.yRot = -0.12f;
        model.leftArm.zRot = -0.62f - breath * 0.04f;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.renderToBuffer(pose, new Bright(buffers.getBuffer(RenderType.entityTranslucent(SKIN))), LIGHT, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        // the halo, behind the head as on the statue (model units: 1/16, -Y up, +Z back)
        float h = 11 / 16f, y0 = -14 / 16f, z = 5.3f / 16f;
        quad(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(HALO)), 1f, -h, y0 + 2 * h, z, h, y0 + 2 * h, z, h, y0, z, -h, y0, z);
        pose.popPose();
        pose.popPose();

        // the light in front of his face, towards the camera
        float up = 28 / 16f * SCALE;
        Vec3 d = look.subtract(0, lift(t) + up, 0);
        double far = d.length();
        d = d.scale(1 / Math.max(far, 0.01));
        pose.translate(0, up, 0);
        billboard(pose, buffers, RAYS, d.scale(-0.9), 6.5f + breath * 0.3f, t * 0.12f, 0.75f);
        billboard(pose, buffers, RAYS, d.scale(-0.9), 4.6f, -t * 0.17f + 40, 0.5f);
        billboard(pose, buffers, GLARE, d.scale(Math.min(1.6, far * 0.5)), 1.9f + breath * 0.06f, 0, 1f);
        pose.popPose();
        super.render(god, yaw, partialTicks, pose, buffers, light);
    }

    /** Standing straight, arms along the body. */
    static void stand(PlayerModel<?> model) {
        model.young = false;
        model.crouching = false;
        model.setAllVisible(true);
        for (var part : new net.minecraft.client.model.geom.ModelPart[] {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) {
            part.xRot = part.yRot = part.zRot = 0;
        }
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /** The figure's own soft, warm shading: the entity light would turn the white stone grey against the sun. */
    record Bright(VertexConsumer out) implements VertexConsumer {
        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            float k = 0.95f + 0.05f * ny - 0.13f * Math.abs(nx);
            out.vertex(x, y, z, k, k * 0.98f, k * 0.93f, a, u, v, overlay, light, 0, 1, 0);
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { out.color(r, g, b, a); return this; }
        @Override public VertexConsumer uv(float u, float v) { out.uv(u, v); return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { out.overlayCoords(u, v); return this; }
        @Override public VertexConsumer uv2(int u, int v) { out.uv2(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { out.normal(x, y, z); return this; }
        @Override public void endVertex() { out.endVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, a); }
        @Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
    }

    /** One pair: the texture is the wing on one side, 11x11 blocks, its root at the texture's (4, 64). */
    private static void wing(PoseStack pose, VertexConsumer out, float z, float t, float back, float flap, float speed, float phase) {
        float k = 11 / 128f, root = 4.2f; // the root: between the shoulder blades
        for (int side = -1; side <= 1; side += 2) {
            float wave = Mth.sin(t * speed + phase + (side > 0 ? 0.35f : 0));
            pose.pushPose();
            pose.translate(side * 0.12f, root, z);
            pose.mulPose(Axis.YP.rotationDegrees(-side * (back + wave * 4))); // the tips go back
            pose.mulPose(Axis.ZP.rotationDegrees(side * wave * flap));
            float x0 = -4 * k * side, x1 = 124 * k * side;
            quad(pose, out, 1f, x0, -64 * k, 0, x1, -64 * k, 0, x1, 64 * k, 0, x0, 64 * k, 0);
            pose.popPose();
        }
    }

    /** A light turned to the camera, drawn by adding, moved by {@code at}, turned by {@code angle} degrees. */
    private void billboard(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, Vec3 at, float half, float angle, float bright) {
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        VertexConsumer out = buffers.getBuffer(RenderType.eyes(texture));
        quad(pose, out, bright, -half, -half, 0, half, -half, 0, half, half, 0, -half, half, 0);
        quad(pose, out, bright, half, -half, 0, -half, -half, 0, -half, half, 0, half, half, 0); // whichever side is drawn
        pose.popPose();
    }

    /** Corners: bottom left, bottom right, top right, top left of the texture. Lit from above whichever way it is turned. */
    private static void quad(PoseStack pose, VertexConsumer out, float bright, float... p) {
        Matrix4f m = pose.last().pose();
        Vector3f n = new Vector3f(0, 1, 0);
        for (int i = 0; i < 4; i++) {
            out.vertex(m, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(bright, bright, bright, 1f).uv(i == 1 || i == 2 ? 1 : 0, i < 2 ? 1 : 0)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LIGHT).normal(n.x, n.y, n.z).endVertex();
        }
    }
}
