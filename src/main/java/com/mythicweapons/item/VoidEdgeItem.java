package com.mythicweapons.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Void Edge: teleport behind the target in view; passive backstab bonus (see ModEvents). */
public class VoidEdgeItem extends MythicWeaponItem {
    private static final double STEP_RANGE = 12, STEP_RANGE_T3 = 16;

    public VoidEdgeItem() {
        super("void_edge", new float[] {7, 9, 11}, new float[] {1.6f, 1.6f, 1.7f}, List.of(
                new Ability("void_step", "rmb", 1),
                new Ability("backstab", "passive", 0)));
    }

    /** Damage multiplier for hits from behind. */
    public static float backstabMultiplier(int tier) {
        return pick(tier, 1.5f, 1.75f, 2f);
    }

    /** True when the attacker stands behind the target (looking at its back). */
    public static boolean isBehind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = flat(target.getLookAngle());
        Vec3 toTarget = flat(target.position().subtract(attacker.position()));
        return facing.dot(toTarget) > 0.5;
    }

    @Override
    protected boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier) {
        if (!key.equals("void_step")) return false;
        LivingEntity target = rayTarget(player, tier >= 3 ? STEP_RANGE_T3 : STEP_RANGE);
        if (target == null) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.no_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        Vec3 facing = flat(target.getLookAngle());
        if (facing == Vec3.ZERO) facing = flat(target.position().subtract(player.position()));
        Vec3 dest = target.position().subtract(facing.scale(1.5));

        level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 30, 0.3, 0.6, 0.3, 0.05);
        player.teleportTo(level, dest.x, target.getY(), dest.z, target.getYRot(), 0f);
        level.sendParticles(ParticleTypes.PORTAL, dest.x, target.getY() + 1, dest.z, 40, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, dest.x, target.getY(), dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.3f);
        if (tier >= 2) player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, tier >= 3 ? 60 : 40, 0, false, false));
        if (tier >= 3) target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        return true;
    }
}
