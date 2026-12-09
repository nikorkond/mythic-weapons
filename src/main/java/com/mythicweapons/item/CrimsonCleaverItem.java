package com.mythicweapons.item;

import com.mythicweapons.Fx;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
        slashArc(level, player, look, radius, tier);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.6f, 1f);
        return true;
    }

    /** The slash sweeps across its arc over 4 ticks: blood-red crescents at three distances, sweeps and flames. */
    private void slashArc(ServerLevel level, ServerPlayer player, Vec3 look, double radius, int tier) {
        double half = tier >= 3 ? Math.PI : tier == 2 ? Math.PI / 2 : Math.PI / 3; // 360°, 180°, 120°
        double base = Math.atan2(look.z, look.x);
        Vec3 center = player.position().add(0, 1.0, 0);
        WeaponTheme t = theme();
        int steps = 4, perStep = tier >= 3 ? 12 : 6;
        for (int s = 0; s < steps; s++) {
            final int step = s;
            Fx.later(s, () -> {
                for (int i = 0; i < perStep; i++) {
                    double f = (step * perStep + i) / (double) (steps * perStep - 1);
                    double a = base - half + f * 2 * half;
                    Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
                    double y = Math.sin(f * Math.PI) * 0.35; // the crescent bulges up in the middle
                    Fx.dot(level, Fx.dust(t.accent(), 1.3f), center.add(dir.scale(radius * 0.5)).add(0, y, 0));
                    Fx.dot(level, Fx.dust(t.light(), 1.0f), center.add(dir.scale(radius * 0.75)).add(0, y, 0));
                    Fx.dot(level, Fx.dust(0xFF5C0C17, 1.5f), center.add(dir.scale(radius * 0.95)).add(0, y - 0.1, 0));
                    if (i % 3 == 0) Fx.dot(level, ParticleTypes.SWEEP_ATTACK, center.add(dir.scale(radius * 0.7)));
                    if (i % 2 == 0) Fx.moving(level, ParticleTypes.FLAME, center.add(dir.scale(radius * 0.8)), dir.scale(0.05));
                }
            });
        }
    }

    @Override
    public void heldEffect(ServerLevel level, Player player, int tier) {
        // blood dripping from the blade; embers at tier III
        if (level.random.nextFloat() < 0.35f + tier * 0.15f) {
            Fx.moving(level, Fx.dust(0xFF83121F, 0.7f), jitter(level, handPos(player).add(0, 0.2, 0), 0.15), new Vec3(0, -0.08, 0));
        }
        if (tier >= 3 && level.random.nextFloat() < 0.4f) {
            Fx.moving(level, ParticleTypes.SMALL_FLAME, jitter(level, handPos(player), 0.3), new Vec3(0, 0.02, 0));
        }
    }

    @Override
    public void hitEffect(ServerLevel level, LivingEntity target, int tier) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Fx.burst(level, Fx.dust(0xFF83121F, 1.2f), at, 10 + tier * 4, 0.15);
        Fx.burst(level, Fx.dust(theme().light(), 0.8f), at, 5, 0.1);
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0.1);
    }

    private static void igniteGround(ServerLevel level, BlockPos pos) {
        if (level.isEmptyBlock(pos) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
            level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
        }
    }
}
