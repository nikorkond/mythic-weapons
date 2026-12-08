package com.mythicweapons.item;

import java.util.Comparator;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Storm Hammer: ground slam with knockback; lightning on the target in view. */
public class StormHammerItem extends MythicWeaponItem {
    private static final double THUNDER_RANGE = 32;

    public StormHammerItem() {
        super("storm_hammer", new float[] {10, 12, 14}, new float[] {0.7f, 0.7f, 0.8f}, List.of(
                new Ability("tremor", "rmb", 1),
                new Ability("thunder", "shift_rmb", 3)));
    }

    @Override
    protected boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier) {
        return switch (key) {
            case "tremor" -> tremor(level, player, tier);
            case "thunder" -> thunder(level, player, tier);
            default -> false;
        };
    }

    private boolean tremor(ServerLevel level, ServerPlayer player, int tier) {
        double radius = pick(tier, 4, 5, 6);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius), e -> e != player && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : targets) {
            if (e.distanceTo(player) > radius) continue;
            e.hurt(player.damageSources().playerAttack(player), tier >= 3 ? 6f : 4f);
            e.knockback(1.5, player.getX() - e.getX(), player.getZ() - e.getZ());
            e.setDeltaMovement(e.getDeltaMovement().add(0, 0.4, 0));
            e.hurtMarked = true;
            if (tier >= 2) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, tier >= 3 ? 40 : 20, 9));
        }
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            level.sendParticles(ParticleTypes.CLOUD, player.getX() + Math.cos(a) * radius * 0.6, player.getY() + 0.1,
                    player.getZ() + Math.sin(a) * radius * 0.6, 2, 0.1, 0.05, 0.1, 0.02);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), 2, 0.5, 0, 0.5, 0);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.7f, 1.2f);
        return true;
    }

    private boolean thunder(ServerLevel level, ServerPlayer player, int tier) {
        LivingEntity target = rayTarget(player, THUNDER_RANGE);
        Vec3 point;
        if (target != null) {
            point = target.position();
        } else {
            BlockHitResult block = rayBlock(player, THUNDER_RANGE);
            if (block.getType() == HitResult.Type.MISS) {
                player.displayClientMessage(Component.translatable("message.mythicweapons.no_target")
                        .withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            point = block.getLocation();
        }
        strike(level, player, point);
        if (tier >= 2) {
            level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(8),
                            e -> e != player && e != target && e.isAlive() && !e.isSpectator())
                    .stream()
                    .sorted(Comparator.comparingDouble(e -> e.position().distanceToSqr(point)))
                    .limit(tier >= 3 ? 4 : 2)
                    .forEach(e -> strike(level, player, e.position()));
        }
        return true;
    }

    private static void strike(ServerLevel level, ServerPlayer player, Vec3 at) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at.x, at.y, at.z);
        bolt.setCause(player);
        level.addFreshEntity(bolt);
    }
}
