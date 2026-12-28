package com.mythicweapons.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.block.StatueBlock;
import com.mythicweapons.block.StatueBlockEntity;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws a whole god's statue from its anchor block: the quads from assets/mythicweapons/statues/&lt;god&gt;.json (made by
 * tools/gen-statues.mjs), too big for an ordinary block model.
 */
public class StatueRenderer implements BlockEntityRenderer<StatueBlockEntity> {
    /** quads: corner xyz, edge u xyz, edge v xyz, texture u0 v0 u1 v1; 1/16 block, texture in 0..1. */
    record Mesh(ResourceLocation texture, float[][] quads, Vector3f[] normals) {}

    /** Loaded once; the game makes a new renderer when resources are reloaded. */
    private final Map<String, Mesh> meshes = new HashMap<>();

    public StatueRenderer(BlockEntityRendererProvider.Context context) {}

    static Mesh load(String god) {
        ResourceLocation texture = new ResourceLocation(MythicWeapons.MOD_ID, "textures/entity/statue/" + god + ".png");
        try (Reader in = Minecraft.getInstance().getResourceManager()
                .openAsReader(new ResourceLocation(MythicWeapons.MOD_ID, "statues/" + god + ".json"))) {
            JsonObject json = GsonHelper.parse(in);
            float size = GsonHelper.getAsFloat(json, "texture_size");
            JsonArray list = GsonHelper.getAsJsonArray(json, "quads");
            float[][] quads = new float[list.size()][13];
            Vector3f[] normals = new Vector3f[quads.length];
            for (int i = 0; i < quads.length; i++) {
                float[] q = quads[i];
                for (int k = 0; k < 13; k++) q[k] = list.get(i).getAsJsonArray().get(k).getAsFloat() / (k < 9 ? 1 : size);
                normals[i] = new Vector3f(q[3], q[4], q[5]).cross(q[6], q[7], q[8]).normalize();
            }
            return new Mesh(texture, quads, normals);
        } catch (Exception e) {
            LogUtils.getLogger().error("No mesh for the statue of {}", god, e);
            return new Mesh(texture, new float[0][], new Vector3f[0]);
        }
    }

    @Override
    public void render(StatueBlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(entity.getBlockState().getBlock() instanceof StatueBlock block) || entity.getLevel() == null) return;
        Mesh mesh = meshes.computeIfAbsent(block.god(), StatueRenderer::load);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - entity.getBlockState().getValue(StatueBlock.FACING).toYRot()));
        if (block.size() == 2) pose.translate(0.5, 0, 0.5); // from the anchor to the middle of the pedestal
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draw(mesh, pose, buffers, LevelRenderer.getLightColor(entity.getLevel(), entity.getBlockPos().above()));
        pose.popPose();
    }

    /** The mesh at the pose, in the mesh's own units. */
    static void draw(Mesh mesh, PoseStack pose, MultiBufferSource buffers, int bright) {
        Matrix4f at = pose.last().pose();
        Matrix3f turn = pose.last().normal();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(mesh.texture()));
        Vector3f n = new Vector3f();
        for (int i = 0; i < mesh.quads().length; i++) {
            float[] q = mesh.quads()[i];
            // shaded by hand, like blocks but softer: the entity light would turn the white stone grey
            turn.transform(mesh.normals()[i], n);
            float shade = n.y > 0.5f ? 1f : n.y < -0.5f ? 0.55f : Math.abs(n.z) > 0.5f ? 0.93f : 0.8f;
            // anticlockwise seen from outside
            for (int c = 0; c < 4; c++) {
                int u = c == 1 || c == 2 ? 1 : 0, v = c >= 2 ? 1 : 0;
                out.vertex(at, q[0] + u * q[3] + v * q[6], q[1] + u * q[4] + v * q[7], q[2] + u * q[5] + v * q[8])
                        .color(shade, shade, shade, 1f).uv(u == 1 ? q[11] : q[9], v == 1 ? q[12] : q[10])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(bright).normal(0, 1, 0).endVertex();
            }
        }
    }

    /** Taller than its own chunk section, so not hidden together with it. */
    @Override
    public boolean shouldRenderOffScreen(StatueBlockEntity entity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
