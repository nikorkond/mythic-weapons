package com.mythicweapons.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mythicweapons.FalseGodEntity;
import com.mythicweapons.MythicWeapons;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The False God: Nikorkon's player model (the mod author's skin) three times as big, floating with arms spread, a gold
 * crown on his head (Iron's Spells' when there, else a gold crown with a ruby) and wings full of eyes in the colours
 * of his skin behind his back (textures/entity/false_god_wing_*.png: four pairs of layered feathered wings growing out of his
 * back), each wing beating on its own. Always full bright.
 */
public class FalseGodRenderer extends EntityRenderer<FalseGodEntity> {
    private static ResourceLocation tex(String name) { return new ResourceLocation(MythicWeapons.MOD_ID, "textures/entity/" + name + ".png"); }
    private static final ResourceLocation W1 = tex("false_god_wing_w1"), W2 = tex("false_god_wing_w2"),
            W3 = tex("false_god_wing_w3"), W4 = tex("false_god_wing_w4");
    private static final ResourceLocation CROWN = new ResourceLocation(MythicWeapons.MOD_ID, "textures/entity/false_god_crown.png");
    private static final float SCALE = 3f;
    private static final int LIGHT = 0xF000F0;

    private final PlayerModel<LivingEntity> wide, slim;
    private final HumanoidModel<LivingEntity> armor;

    public FalseGodRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        wide = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        armor = new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        shadowRadius = 0;
    }

    @Override
    public ResourceLocation getTextureLocation(FalseGodEntity entity) {
        return skin(Minecraft.getInstance());
    }

    // ---- his face: Nikorkon's skin, for everyone ----
    private static final UUID FACE = UUID.fromString("2b58e4b6-cc67-45e8-9c5a-aa15ad152d06");
    private static ResourceLocation faceSkin;
    private static boolean faceSlim, faceAsked;

    /** Online: the skin from the player list; otherwise asked from the skin servers once, like a player head does. */
    private static ResourceLocation skin(Minecraft mc) {
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(FACE);
        if (info != null) {
            faceSlim = "slim".equals(info.getModelName());
            return info.getSkinLocation();
        }
        if (faceSkin != null) return faceSkin;
        if (!faceAsked) {
            faceAsked = true;
            SkullBlockEntity.updateGameprofile(new GameProfile(FACE, "Nikorkon"), profile ->
                    mc.getSkinManager().registerSkins(profile, (type, location, texture) -> {
                        if (type != MinecraftProfileTexture.Type.SKIN) return;
                        faceSkin = location;
                        faceSlim = "slim".equals(texture.getMetadata("model"));
                    }, true));
        }
        return DefaultPlayerSkin.getDefaultSkin(FACE);
    }

    @Override
    public void render(FalseGodEntity god, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        float t = god.tickCount + partialTicks;
        float beat = (float) Math.sin(t * 0.06);
        pose.pushPose();
        boolean sits = god.sitting();
        // floats over the blood, high enough for the lowest wings; or sits on the edge (hips on his position, legs 2.25 long)
        pose.translate(0, sits ? -2.15 : 1.2 + Math.sin(t * 0.05) * 0.15, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180f - god.getYRot()));

        // each wing on its own: own hinge, own speed, own phase, left and right apart
        // four pairs, top to bottom; the lower ones behind
        // four pairs growing out of the back, between the shoulder blades and the waist; the lower ones further back
        // sitting: folded further back and barely moving
        float fold = sits ? 2.2f : 1f, calm = sits ? 0.35f : 1f;
        wing(pose, buffers.getBuffer(RenderType.entityTranslucent(W4)), 58, 58, 0.46f, t, 10 * fold, 7 * calm, 0.05f, 0.4f, 2.1f);
        wing(pose, buffers.getBuffer(RenderType.entityTranslucent(W3)), 57, 52, 0.44f, t, 14 * fold, 9 * calm, 0.065f, 1.7f, 0.2f);
        wing(pose, buffers.getBuffer(RenderType.entityTranslucent(W2)), 57, 46, 0.42f, t, 18 * fold, 10 * calm, 0.058f, 3.1f, 4.4f);
        wing(pose, buffers.getBuffer(RenderType.entityTranslucent(W1)), 58, 40, 0.40f, t, 22 * fold, 12 * calm, 0.072f, 5.0f, 1.2f);

        // ---- the body ----
        pose.pushPose();
        pose.scale(-SCALE, -SCALE, SCALE);
        pose.translate(0, -1.501, 0);
        ResourceLocation skin = skin(mc);
        PlayerModel<LivingEntity> model = faceSlim ? slim : wide;
        model.young = false;
        model.crouching = false;
        model.setAllVisible(true);
        float spread = Mth.DEG_TO_RAD * (55 + beat * 4);
        model.head.xRot = 0.15f; // looks down at you
        model.head.yRot = 0;
        model.head.zRot = 0;
        model.hat.copyFrom(model.head);
        model.body.xRot = 0;
        model.rightArm.xRot = 0; model.rightArm.yRot = 0; model.rightArm.zRot = spread;
        model.leftArm.xRot = 0; model.leftArm.yRot = 0; model.leftArm.zRot = -spread;
        model.rightLeg.xRot = 0.1f; model.leftLeg.xRot = -0.05f;
        model.rightLeg.yRot = 0; model.leftLeg.yRot = 0;
        model.rightLeg.zRot = 0.03f; model.leftLeg.zRot = -0.03f;
        if (sits) {
            // legs over the edge, swinging a little; hands resting on the knees; looking out at the falls
            float swing = (float) Math.sin(t * 0.04) * 0.08f;
            model.head.xRot = 0.25f;
            model.hat.copyFrom(model.head);
            model.rightLeg.xRot = -1.15f + swing; model.leftLeg.xRot = -1.15f - swing;
            model.rightLeg.yRot = 0.15f; model.leftLeg.yRot = -0.15f;
            model.rightLeg.zRot = 0; model.leftLeg.zRot = 0;
            model.rightArm.xRot = -0.75f; model.rightArm.zRot = 0.08f;
            model.leftArm.xRot = -0.75f; model.leftArm.zRot = -0.08f;
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        model.jacket.copyFrom(model.body);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), LIGHT, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);

        // ---- the crown: the server's one (Iron's Spells gold crown, as nikorkon-crown wears it), else our own ----
        if (!ironsCrown(mc, model, pose, buffers)) {
            pose.pushPose();
            model.head.translateAndRotate(pose); // model units: 1/16 block, -Y up, -Z forward
            crown(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CROWN)));
            pose.popPose();
        }
        pose.popPose();

        pose.popPose();
        super.render(god, yaw, partialTicks, pose, buffers, light);
    }

    // all wing textures are 128x128 over the same frame; the roots (texture y 40..58) sit on the back, 5.5..3.9 over
    // the god's feet (with the float his torso is 3.45..5.7 up), just behind it (z 0.375 is the back)
    private static final float W = 11f, H = 11f, CY = 4.8f;

    private static float x(float tx) { return (64 - tx) / 128f * W; }
    private static float y(float ty) { return CY + (48 - ty) / 128f * H; }

    /**
     * One wing layer, its two halves apart: hinged at texture point (hx,hy), {@code back} degrees swept back, beating up
     * and down by {@code flap} degrees at {@code speed}, the left and right half each with its own phase.
     */
    private static void wing(PoseStack pose, VertexConsumer vc, float hx, float hy, float z, float t, float back, float flap,
                             float speed, float phaseLeft, float phaseRight) {
        for (int side = -1; side <= 1; side += 2) { // -1: the texture's left half, on the god's left (+X)
            float phase = side < 0 ? phaseLeft : phaseRight;
            float wave = (float) Math.sin(t * speed * (side < 0 ? 1f : 1.13f) + phase);
            pose.pushPose();
            pose.translate(0, 0, z);
            float outward = -side; // +1 for the +X half
            pose.mulPose(Axis.YP.rotationDegrees(-outward * (back + wave * back * 0.3f))); // the tips go back (+Z)
            float px = outward * Math.abs(x(hx)), py = y(hy);
            pose.translate(px, py, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(outward * wave * flap)); // the outer end up and down
            pose.translate(-px, -py, 0);
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            float xOut = outward * W / 2, uOut = side < 0 ? 0 : 1;
            float top = y(0), bottom = y(128);
            vertex(vc, m, n, 0, bottom, 0.5f, 1);
            vertex(vc, m, n, xOut, bottom, uOut, 1);
            vertex(vc, m, n, xOut, top, uOut, 0);
            vertex(vc, m, n, 0, top, 0.5f, 0);
            pose.popPose();
        }
    }
    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float u, float v) {
        vc.vertex(m, x, y, 0).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LIGHT).normal(n, 0, 0, 1).endVertex();
    }

    private static final ResourceLocation IRONS_CROWN = new ResourceLocation("irons_spellbooks", "gold_crown");
    private static final ResourceLocation IRONS_CROWN_TEXTURE = new ResourceLocation("irons_spellbooks", "textures/models/armor/gold_crown.png");
    private ItemStack ironsCrown;

    /** The gold crown of Iron's Spells, drawn the way armour is (as the nikorkon-crown mod does); false without that mod. */
    private boolean ironsCrown(Minecraft mc, PlayerModel<LivingEntity> model, PoseStack pose, MultiBufferSource buffers) {
        if (ironsCrown == null) {
            Item item = ForgeRegistries.ITEMS.getValue(IRONS_CROWN);
            ironsCrown = item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        }
        if (ironsCrown.isEmpty() || mc.player == null) return false;
        model.copyPropertiesTo(armor);
        armor.setAllVisible(false);
        armor.head.visible = true;
        armor.hat.visible = true;
        Model crownModel = ForgeHooksClient.getArmorModel(mc.player, ironsCrown, EquipmentSlot.HEAD, armor);
        if (crownModel == armor) return false;
        crownModel.renderToBuffer(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(IRONS_CROWN_TEXTURE)), LIGHT,
                OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        return true;
    }

    // ---- our own crown: boxes in head space; colours from the 16x16 swatch texture ----
    private static final float[] GOLD = {0.25f, 0.25f}, GOLD_DARK = {0.75f, 0.25f}, RUBY = {0.25f, 0.75f}, SHINE = {0.75f, 0.75f};

    private static void crown(PoseStack pose, VertexConsumer vc) {
        float r = 4.4f, t = 0.6f, y0 = -8.2f, y1 = -10f;
        // the band: four walls round the top of the head
        box(pose, vc, -r, y1, -r, r, y0, -r + t, GOLD);
        box(pose, vc, -r, y1, r - t, r, y0, r, GOLD);
        box(pose, vc, -r, y1, -r, -r + t, y0, r, GOLD);
        box(pose, vc, r - t, y1, -r, r, y0, r, GOLD);
        // a darker rim at the bottom
        box(pose, vc, -r - 0.1f, y0 - 0.5f, -r - 0.1f, r + 0.1f, y0, -r + t, GOLD_DARK);
        box(pose, vc, -r - 0.1f, y0 - 0.5f, r - t, r + 0.1f, y0, r + 0.1f, GOLD_DARK);
        // points: corners and middles, the middle ones taller
        for (float a : new float[] {-r, 0, r - t}) {
            for (float b : new float[] {-r, 0, r - t}) {
                if (a != -r && a != r - t && b != -r && b != r - t) continue; // only on the rim
                boolean middle = a == 0 || b == 0;
                float x = a == 0 ? -t / 2 : a, z = b == 0 ? -t / 2 : b;
                box(pose, vc, x, y1 - (middle ? 2.2f : 1.4f), z, x + t, y1, z + t, middle ? GOLD : GOLD_DARK);
                if (middle) box(pose, vc, x, y1 - 2.6f, z, x + t, y1 - 2.2f, z + t, SHINE);
            }
        }
        // the ruby in front
        box(pose, vc, -0.8f, -9.6f, -r - 0.4f, 0.8f, -8.6f, -r, RUBY);
    }

    private static void box(PoseStack pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float[] uv) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float s = 1 / 16f;
        x0 *= s; y0 *= s; z0 *= s; x1 *= s; y1 *= s; z1 *= s;
        float u = uv[0], v = uv[1];
        quad(vc, m, n, u, v, 0, 0, -1, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        quad(vc, m, n, u, v, 0, 0, 1, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1);
        quad(vc, m, n, u, v, -1, 0, 0, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1);
        quad(vc, m, n, u, v, 1, 0, 0, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        quad(vc, m, n, u, v, 0, -1, 0, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0);
        quad(vc, m, n, u, v, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float u, float v, float nx, float ny, float nz, float... p) {
        for (int i = 0; i < 12; i += 3) {
            vc.vertex(m, p[i], p[i + 1], p[i + 2]).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LIGHT).normal(n, nx, ny, nz).endVertex();
        }
    }
}
