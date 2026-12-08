package com.mythicweapons.item;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;

/** Crimson Cleaver: wide burning slash; passive life steal on hit (see ModEvents). */
public class CrimsonCleaverItem extends MythicWeaponItem {
    public CrimsonCleaverItem() {
        super("crimson_cleaver", new float[] {9, 11, 13}, new float[] {0.8f, 0.8f, 0.9f}, List.of(
                new Ability("crimson_slash", "rmb", 2),
                new Ability("blood_hunger", "passive", 0)));
    }

    /** Share of dealt damage healed back on hit. */
    public static float lifeSteal(int tier) {
        return pick(tier, 0.1f, 0.2f, 0.3f);
    }

    @Override
    protected boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier) {
        if (!key.equals("crimson_slash")) return false;
        double radius = pick(tier, 3, 4, 5);
        double minDot = pick(tier, 0.5f, 0f, -1.01f); // 120°, 180° or a full circle
        float damage = pick(tier, 9f, 11f, 13f);
        int hits = 0;
        Vec3 look = flat(player.getLookAngle());

        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius), e -> e != player && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : targets) {
            Vec3 to = e.position().subtract(player.position());
            if (to.horizontalDistance() > radius) continue;
            if (flat(to).dot(look) < minDot) continue;
            e.hurt(player.damageSources().playerAttack(player), damage);
            e.setSecondsOnFire(4);
            if (tier >= 2) igniteGround(level, e.blockPosition());
            hits++;
        }

        if (tier >= 3 && hits > 0) player.heal(2f * hits); // 1 heart per enemy hit
        int rays = tier >= 3 ? 12 : 4;
        for (int i = -rays; i <= rays; i++) {
            double angle = Math.atan2(look.z, look.x) + i * (tier == 2 ? Math.PI / 8 : Math.PI / 12); // tier III: 25 rays = full circle
            double r = radius * 0.7;
            double x = player.getX() + Math.cos(angle) * r;
            double z = player.getZ() + Math.sin(angle) * r;
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, x, player.getY() + 1, z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.FLAME, x, player.getY() + 1, z, 3, 0.2, 0.2, 0.2, 0.01);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.6f, 1f);
        return true;
    }

    private static void igniteGround(ServerLevel level, BlockPos pos) {
        if (level.isEmptyBlock(pos) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
            level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
        }
    }
}
