package com.mythicweapons.item;

import com.mythicweapons.Fx;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Rootspear: throw (hits the first target in view), lunge; passive Speed II while held (see ModEvents). */
public class RootspearItem extends MythicWeaponItem {
    private static final double THROW_RANGE = 24;

    public RootspearItem() {
        super("rootspear", new float[] {6, 8, 10}, new float[] {1.0f, 1.1f, 1.2f}, List.of(
                new Ability("throw", "rmb", 1, 6, 5, 4),
                new Ability("lunge", "shift_rmb", 1, 5, 4, 3),
                Ability.passive("agility")));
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
        WeaponTheme t = theme();
        Fx.helix(level, Fx.dust(t.accent(), 0.8f), Fx.dust(t.light(), 0.6f), from, to, 0.22);
        Fx.line(level, Fx.dust(0xFF7D5129, 1.0f), from, to, 4); // the wooden shaft
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1f, 1f);
        if (target != null) {
            target.hurt(player.damageSources().playerAttack(player), pick(tier, 12f, 15f, 18f));
            if (tier == 2) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            if (tier >= 3) { // roots: the target can't move
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 9));
                level.sendParticles(ParticleTypes.COMPOSTER, target.getX(), target.getY() + 0.1, target.getZ(), 20, 0.5, 0.1, 0.5, 0);
                for (int k = 0; k < 8; k++) { // roots climbing up the target
                    final int h = k;
                    Fx.later(k, () -> Fx.ring(level, Fx.dust(t.dark() | 0xFF000000, 1.2f),
                            target.position().add(0, h * 0.2, 0), 0.6 - h * 0.04, 10));
                }
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1, target.getZ(), 12, 0.4, 0.6, 0.4, 0);
            Fx.ring(level, Fx.dust(t.accent(), 1.0f), target.position().add(0, 0.1, 0), 0.9, 16);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1f, 1f);
        }
        return true;
    }

    @Override
    public void heldEffect(ServerLevel level, Player player, int tier) {
        // falling leaf specks; more with each tier
        for (int i = 0; i < tier; i++) {
            if (level.random.nextFloat() > 0.5f) continue;
            Fx.moving(level, Fx.dust(level.random.nextBoolean() ? theme().accent() : theme().light(), 0.6f),
                    jitter(level, handPos(player), 0.3), new Vec3(0, -0.03, 0));
        }
        if (tier >= 3 && level.random.nextFloat() < 0.3f) Fx.dot(level, ParticleTypes.COMPOSTER, jitter(level, handPos(player), 0.4));
    }

    @Override
    public void hitEffect(ServerLevel level, LivingEntity target, int tier) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Fx.burst(level, Fx.dust(theme().accent(), 1.0f), at, 8 + tier * 3, 0.12);
        Fx.burst(level, ParticleTypes.COMPOSTER, at, 4, 0.1);
    }

    private boolean lunge(ServerLevel level, ServerPlayer player, int tier) {
        Vec3 look = player.getLookAngle();
        double power = pick(tier, 1.6f, 2.2f, 2.6f);
        player.setDeltaMovement(look.x * power, Math.max(look.y * power * 0.6, 0.35), look.z * power);
        player.hurtMarked = true;
        if (tier >= 2) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
        if (tier >= 3) player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0, false, true));
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 10, 0.3, 0.1, 0.3, 0.02);
        Fx.ring(level, Fx.dust(theme().accent(), 1.0f), player.position().add(0, 0.1, 0), 0.8, 14);
        for (int k = 1; k <= 10; k++) { // a trail of leaves behind the leap
            Fx.later(k, () -> {
                if (!player.isAlive()) return;
                Fx.burst(level, Fx.dust(theme().accent(), 0.8f), player.position().add(0, 0.6, 0), 2, 0.02);
                Fx.dot(level, ParticleTypes.COMPOSTER, player.position().add(0, 0.3, 0));
            });
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 1f, 1.2f);
        return true;
    }
}
