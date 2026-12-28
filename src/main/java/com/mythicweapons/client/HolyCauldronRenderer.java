package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mythicweapons.block.HolyCauldronBlock;
import com.mythicweapons.block.HolyCauldronBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** What was thrown into the holy cauldron floats on the water; in the rite it rises, turning, into a ray of light from the sky. */
public class HolyCauldronRenderer implements BlockEntityRenderer<HolyCauldronBlockEntity> {
    private static final float[] LIGHT = {1f, 0.95f, 0.8f};

    private final ItemRenderer items;

    public HolyCauldronRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(HolyCauldronBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) return;
        BlockState state = be.getBlockState();
        float now = be.progress(partialTick), glow = be.glow(partialTick), time = be.getLevel().getGameTime() % 24000 + partialTick;
        if (state.getValue(HolyCauldronBlock.READY)) {
            float up = now * now * (3 - 2 * now);
            pose.pushPose();
            pose.translate(0.5, HolyCauldronBlock.height(state) + 0.05 + Mth.sin(time * 0.08f) * 0.02 + up * 0.75, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(time * 1.5f + now * now * 1400));
            pose.mulPose(Axis.XP.rotationDegrees(90 * (1 - Math.min(1, now * 6)))); // lies on the water, stands up in the light
            pose.scale(0.5f, 0.5f, 0.5f);
            items.renderStatic(new ItemStack(state.getValue(HolyCauldronBlock.WATER).needs()), ItemDisplayContext.FIXED, now > 0 ? 0xF000F0 : light, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }
        float ray = now > 0 ? 0.02f + 0.05f * now + 0.008f * Mth.sin(time * 0.6f) : glow > 0 ? 0.3f * glow * glow : 0; // thin while the thing hangs in it, wide at the end
        if (ray > 0.005f) BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1, be.getLevel().getGameTime(), 1, BeaconRenderer.MAX_RENDER_Y, LIGHT, ray, now > 0 ? 0.12f + 0.26f * now : 0.45f * glow);
    }

    @Override
    public boolean shouldRenderOffScreen(HolyCauldronBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
