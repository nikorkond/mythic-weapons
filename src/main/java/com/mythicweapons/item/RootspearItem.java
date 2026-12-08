package com.mythicweapons.item;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Rootspear: throw (hits the first target in view), lunge; passive Speed II while held (see ModEvents). */
public class RootspearItem extends MythicWeaponItem {
    private static final double THROW_RANGE = 24;

    public RootspearItem() {
        super("rootspear", new float[] {6, 8, 10}, new float[] {1.0f, 1.1f, 1.2f}, List.of(
                new Ability("throw", "rmb", 1),
                new Ability("lunge", "shift_rmb", 1),
                new Ability("agility", "passive", 0)));
    }

    @Override
    protected boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier) {
        return switch (key) {
            case "throw" -> throwSpear(level, player, tier);
            case "lunge" -> lunge(level, player, tier);
            default -> false;
        };
    }

    private boolean throwSpear(ServerLevel level, ServerPlayer player, int tier) {
        LivingEntity target = rayTarget(player, THROW_RANGE);
        Vec3 from = player.getEyePosition().add(player.getLookAngle().scale(0.8)).subtract(0, 0.2, 0);
        Vec3 to = target != null ? target.getEyePosition().subtract(0, 0.3, 0) : rayBlockEnd(player, THROW_RANGE);
        particleLine(level, from, to, ParticleTypes.COMPOSTER);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1f, 1f);
        if (target != null) {
            target.hurt(player.damageSources().playerAttack(player), pick(tier, 12f, 15f, 18f));
            if (tier == 2) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            if (tier >= 3) { // roots: the target can't move
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 9));
                level.sendParticles(ParticleTypes.COMPOSTER, target.getX(), target.getY() + 0.1, target.getZ(), 20, 0.5, 0.1, 0.5, 0);
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1, target.getZ(), 12, 0.4, 0.6, 0.4, 0);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1f, 1f);
        }
        return true;
    }

    private boolean lunge(ServerLevel level, ServerPlayer player, int tier) {
        Vec3 look = player.getLookAngle();
        double power = pick(tier, 1.6f, 2.2f, 2.6f);
        player.setDeltaMovement(look.x * power, Math.max(look.y * power * 0.6, 0.35), look.z * power);
        player.hurtMarked = true;
        if (tier >= 2) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
        if (tier >= 3) player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0, false, true));
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 10, 0.3, 0.1, 0.3, 0.02);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 1f, 1.2f);
        return true;
    }
}
