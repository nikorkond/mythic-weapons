package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** How a raised cross (item/CrossItem) is held: seen by others, the arm straight out; by yourself, it swings up before you and trembles a little. */
public final class CrossPose implements IClientItemExtensions {
    private static final float RAISE_TICKS = 6;
    private static final HumanoidModel.ArmPose RAISED = HumanoidModel.ArmPose.create("MYTHICWEAPONS_CROSS", false, (model, entity, arm) -> {
        var part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.xRot = Mth.clamp(model.head.xRot, -1.2f, 1.2f) - Mth.HALF_PI - 0.1f;
        part.yRot = model.head.yRot;
        part.zRot = 0;
    });

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return entity.isUsingItem() && entity.getUsedItemHand() == hand ? RAISED : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack, float partialTick, float equip, float swing) {
        if (!player.isUsingItem() || (player.getUsedItemHand() == InteractionHand.MAIN_HAND) != (arm == player.getMainArm())) return false;
        float ticks = player.getTicksUsingItem() + partialTick, t = Mth.clamp(ticks / RAISE_TICKS, 0, 1);
        t = 1 - (1 - t) * (1 - t) * (1 - t);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float shake = t * 0.006f;
        pose.translate(side * Mth.lerp(t, 0.56f, 0.4f) + Mth.sin(ticks * 1.7f) * shake, Mth.lerp(t, -0.52f, -0.36f) + Mth.sin(ticks * 2.3f) * shake + Mth.sin(ticks * 0.12f) * 0.01f * t, Mth.lerp(t, -0.72f, -0.75f));
        pose.mulPose(Axis.ZP.rotationDegrees(side * -25 * t)); // undoes the slant of the item model: upright, its face to the enemy
        pose.mulPose(Axis.YP.rotationDegrees(side * 90 * t));
        return true;
    }
}
