package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mythicweapons.CrossScene;
import com.mythicweapons.ModItems;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws the two players of the Golden Cross's scene: their own skins and armor, cut at the elbows, knees and waist so that
 * they can bend, on the bones of CrossSceneRig.
 */
public final class CrossSceneRenderer extends PlayerRenderer {
    private static CrossSceneRenderer wide, slim;
    private static boolean drawing;
    private static Field shadow;
    private static PlayerRenderer shadeless;

    private CrossSceneRig rig;
    private boolean inquisitor, noHead, noCross;

    /** With the game's own player renderers (EntityRenderersEvent.AddLayers). */
    static void create(EntityRendererProvider.Context context) {
        wide = new CrossSceneRenderer(context, false);
        slim = new CrossSceneRenderer(context, true);
    }

    private CrossSceneRenderer(EntityRendererProvider.Context context, boolean slim) {
        super(context, slim);
        model = new Skin(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        layers.clear();
        addLayer(new HumanoidArmorLayer<>(this, new Armor(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR), 0.5f), new Armor(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR), 1), context.getModelManager()));
        addLayer(new Cross());
    }

    /** Draws a player of a scene instead of the game. */
    static void onRender(RenderPlayerEvent.Pre event) {
        if (drawing || wide == null || !(event.getEntity() instanceof AbstractClientPlayer p)) return;
        CrossSceneView.Scene s = CrossSceneView.of(p);
        if (s == null || s.t > CrossScene.END) {
            if (shadeless == event.getRenderer()) shade(event.getRenderer(), 0.5f);
            return;
        }
        event.setCanceled(true);
        shade(event.getRenderer(), 0); // it would lie where the player is held; CrossSceneFx draws one
        CrossSceneRenderer r = p.getModelName().equals("slim") ? slim : wide;
        float partial = event.getPartialTick(), time = CrossSceneView.time(s, partial);
        r.inquisitor = p.getId() == s.attacker;
        r.rig = s.rigs(time)[r.inquisitor ? 0 : 1];
        r.noHead = !r.inquisitor && CrossSceneView.throughTheirEyes(s, time);
        r.noCross = !r.inquisitor || time > CrossScene.FINAL + 3;
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        // the scene has its own places, wherever the entity is by now
        Vec3 off = s.at.subtract(p.getPosition(partial));
        stack.translate(off.x, off.y + (p.isCrouching() ? 0.125 : 0), off.z);
        stack.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
        // seen at night too, and lit by the cross
        int light = LightTexture.pack(Math.max(LightTexture.block(event.getPackedLight()), CrossSceneView.light(time)), LightTexture.sky(event.getPackedLight()));
        drawing = true;
        try {
            r.render(p, p.getYRot(), partial, stack, event.getMultiBufferSource(), light);
        } finally {
            drawing = false;
            stack.popPose();
        }
    }

    private static void shade(PlayerRenderer renderer, float radius) {
        try {
            if (shadow == null) shadow = ObfuscationReflectionHelper.findField(EntityRenderer.class, "f_114477_");
            shadow.setFloat(renderer, radius);
            shadeless = radius == 0 ? renderer : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // only a shadow in the wrong place
        }
    }

    @Override
    protected boolean shouldShowName(AbstractClientPlayer p) {
        return false;
    }

    /** Takes back what the game does next (flip, 0.9375, down to the feet): the bones are already in blocks. */
    @Override
    protected void setupRotations(AbstractClientPlayer p, PoseStack stack, float age, float yaw, float partial) {
        stack.scale(-1, -1, 1);
    }

    @Override
    protected void scale(AbstractClientPlayer p, PoseStack stack, float partial) {
        stack.translate(0, 1.501f, 0);
    }

    // ---- bodies cut at the joints -----------------------------------------------------------------------------------

    /** Where a player's skin has them (Body), and its second layer. */
    private static final int[] SKIN_UV = {0, 0, 16, 16, 40, 16, 32, 48, 0, 16, 16, 48}, OVER_UV = {32, 0, 16, 32, 40, 32, 48, 48, 0, 32, 0, 48};

    /** One texture's worth of body: a part for each bone, its joint at 0. */
    private static final class Body {
        private static final Set<Direction> ALL = EnumSet.allOf(Direction.class), END = EnumSet.of(Direction.UP), TOP = EnumSet.complementOf(EnumSet.of(Direction.UP)), SIDES = EnumSet.complementOf(EnumSet.of(Direction.UP, Direction.DOWN));
        final ModelPart[] parts = new ModelPart[CrossSceneRig.BONES];
        private final float grow, height;

        /** arm: 3 or 4 wide; the texture places: head, body, right arm, left arm, right leg, left leg (u, v); mirror: the left ones are mirrored right ones. */
        Body(float grow, float headGrow, int height, int arm, boolean mirror, int... uv) {
            this.grow = grow;
            this.height = height;
            parts[CrossSceneRig.HEAD] = new ModelPart(List.of(cube(uv[0], uv[1], -4, -8, -4, 8, 8, 8, headGrow, false, ALL)), Map.of());
            parts[CrossSceneRig.CHEST] = part(uv[2], uv[3], -4, 0, 8, 0, 8, false, false);
            parts[CrossSceneRig.PELVIS] = part(uv[2], uv[3], -4, -6, 8, 6, 6, true, false);
            parts[CrossSceneRig.WAIST] = joint(uv[2], uv[3], -4, 8, 5, false);
            limb(CrossSceneRig.ARM_R, uv[4], uv[5], arm == 3 ? -2 : -3, -2, arm, 4, false);
            limb(CrossSceneRig.ARM_L, uv[6], uv[7], -1, -2, arm, 4, mirror);
            limb(CrossSceneRig.LEG_R, uv[8], uv[9], -2, 0, 4, 6, false);
            limb(CrossSceneRig.LEG_L, uv[10], uv[11], -2, 0, 4, 6, mirror);
        }

        /** Two halves, each a pixel past the joint. */
        private void limb(int bone, int u, int v, float x, float top, int width, float joint, boolean mirror) {
            parts[bone] = part(u, v, x, top, width, 0, 7, false, mirror);
            parts[bone + 1] = part(u, v, x, -1, width, 5, 7, true, mirror);
            parts[CrossSceneRig.ELBOW_R + (bone - CrossSceneRig.ARM_R) / 2] = joint(u, v, x, width, 4, mirror);
        }

        /** What shows on the outside of a bent joint; armor (32 high) is hollow. */
        private ModelPart joint(int u, int v, float x, int width, int row, boolean mirror) {
            return new ModelPart(List.of(cube(u, v + row, x, -2, -2, width, 4, 4, grow - 0.15f, mirror, height == 32 ? SIDES : ALL)), Map.of());
        }

        /** A slice of a 12 high box, from its row down; end: with the box's own bottom. Nothing where it was cut. */
        private ModelPart part(int u, int v, float x, float y, int width, int row, int high, boolean end, boolean mirror) {
            List<ModelPart.Cube> cubes = new ArrayList<>();
            cubes.add(cube(u, v + row, x, y, -2, width, high, 4, grow, mirror, end ? SIDES : TOP));
            if (end) cubes.add(cube(u, v, x, y, -2, width, high, 4, grow, mirror, END));
            return new ModelPart(cubes, Map.of());
        }

        private ModelPart.Cube cube(int u, int v, float x, float y, float z, float w, float h, float d, float grow, boolean mirror, Set<Direction> sides) {
            return new ModelPart.Cube(u, v, x, y, z, w, h, d, grow, grow, grow, mirror, 64, height, sides);
        }

        void draw(CrossSceneRig rig, PoseStack stack, VertexConsumer out, int light, int overlay, float r, float g, float b, float a, int... bones) {
            for (int bone : bones) {
                stack.pushPose();
                on(stack, rig.bones[bone]);
                parts[bone].render(stack, out, light, overlay, r, g, b, a);
                stack.popPose();
            }
        }
    }

    private static Body skin, skinOver;

    /** A wide-armed skin on these bones, in blocks of a player's size (the lesser gods: LesserGodRenderer). */
    static void drawSkin(CrossSceneRig rig, PoseStack stack, VertexConsumer out, int light) {
        if (skin == null) {
            skin = new Body(0, 0, 64, 4, false, SKIN_UV);
            skinOver = new Body(0.25f, 0.5f, 64, 4, false, OVER_UV);
        }
        for (int bone = 0; bone < CrossSceneRig.BONES; bone++) {
            skin.draw(rig, stack, out, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1, bone);
            skinOver.draw(rig, stack, out, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1, bone);
        }
    }

    /** The bone's place; the normals turn with it, unscaled. */
    private static void on(PoseStack stack, Matrix4f bone) {
        stack.mulPoseMatrix(bone);
        Matrix3f turn = new Matrix3f(bone);
        turn.scale(1 / turn.getColumn(0, new org.joml.Vector3f()).length());
        stack.last().normal().mul(turn);
    }

    private final class Skin extends PlayerModel<AbstractClientPlayer> {
        private final Body body, over;

        Skin(ModelPart root, boolean slim) {
            super(root, slim);
            int arm = slim ? 3 : 4;
            body = new Body(0, 0, 64, arm, false, SKIN_UV);
            over = new Body(0.25f, 0.5f, 64, arm, false, OVER_UV);
        }

        @Override
        public void renderToBuffer(PoseStack stack, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            if (!noHead) body.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.HEAD);
            for (int bone = CrossSceneRig.CHEST; bone < CrossSceneRig.BONES; bone++) body.draw(rig, stack, out, light, overlay, r, g, b, a, bone);
            // the second layer, as the player set it
            if (hat.visible && !noHead) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.HEAD);
            if (jacket.visible) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.CHEST, CrossSceneRig.PELVIS, CrossSceneRig.WAIST);
            if (rightSleeve.visible) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.ARM_R, CrossSceneRig.FORE_R, CrossSceneRig.ELBOW_R);
            if (leftSleeve.visible) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.ARM_L, CrossSceneRig.FORE_L, CrossSceneRig.ELBOW_L);
            if (rightPants.visible) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.LEG_R, CrossSceneRig.SHIN_R, CrossSceneRig.KNEE_R);
            if (leftPants.visible) over.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.LEG_L, CrossSceneRig.SHIN_L, CrossSceneRig.KNEE_L);
        }
    }

    private final class Armor extends HumanoidModel<AbstractClientPlayer> {
        private final Body armor;

        Armor(ModelPart root, float grow) {
            super(root);
            armor = new Body(grow, grow, 32, 4, true, 0, 0, 16, 16, 40, 16, 40, 16, 0, 16, 0, 16);
        }

        @Override
        public void renderToBuffer(PoseStack stack, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            if (head.visible && !noHead) armor.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.HEAD);
            if (body.visible) armor.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.CHEST, CrossSceneRig.PELVIS, CrossSceneRig.WAIST);
            if (rightArm.visible) armor.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.ARM_R, CrossSceneRig.FORE_R, CrossSceneRig.ELBOW_R, CrossSceneRig.ARM_L, CrossSceneRig.FORE_L, CrossSceneRig.ELBOW_L);
            if (rightLeg.visible) armor.draw(rig, stack, out, light, overlay, r, g, b, a, CrossSceneRig.LEG_R, CrossSceneRig.SHIN_R, CrossSceneRig.KNEE_R, CrossSceneRig.LEG_L, CrossSceneRig.SHIN_L, CrossSceneRig.KNEE_L);
        }
    }

    /** The golden cross, held by its foot. */
    private final class Cross extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final ItemStack stack = new ItemStack(ModItems.goldenCross());

        Cross() {
            super(CrossSceneRenderer.this);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float a, float b, float partial, float c, float d, float e) {
            if (noCross) return;
            pose.pushPose();
            on(pose, rig.cross);
            pose.scale(0.72f, 0.72f, 0.72f);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, p.level(), 0);
            pose.popPose();
        }
    }
}
