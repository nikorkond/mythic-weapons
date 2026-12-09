package com.mythicweapons.item;

import com.mythicweapons.Fx;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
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
                new Ability("tremor", "rmb", 1, 8, 7, 6),
                new Ability("thunder", "shift_rmb", 3, 20, 16, 12)));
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
        // shockwave: chunks of the ground under you and a ring of dust run outward; tier III sends a second wave
        BlockState ground = level.getBlockState(player.blockPosition().below());
        Vec3 feet = player.position().add(0, 0.1, 0);
        if (!ground.isAir()) Fx.shockwave(level, new BlockParticleOption(ParticleTypes.BLOCK, ground), feet, radius, 8);
        Fx.shockwave(level, Fx.dust(theme().light(), 1.4f), feet.add(0, 0.2, 0), radius, 8);
        Fx.shockwave(level, ParticleTypes.ELECTRIC_SPARK, feet.add(0, 0.4, 0), radius * 0.8, 6);
        if (tier >= 3) Fx.later(6, () -> Fx.shockwave(level, Fx.dust(theme().accent(), 1.6f), feet.add(0, 0.2, 0), radius, 8));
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

    @Override
    public void heldEffect(ServerLevel level, Player player, int tier) {
        // static crackling around the head; more each tier
        for (int i = 0; i < tier; i++) {
            if (level.random.nextFloat() < 0.5f) Fx.dot(level, ParticleTypes.ELECTRIC_SPARK, jitter(level, handPos(player).add(0, 0.3, 0), 0.3));
        }
        if (tier >= 3 && level.random.nextFloat() < 0.25f) Fx.dot(level, Fx.dust(theme().accent(), 0.8f), jitter(level, handPos(player), 0.35));
    }

    @Override
    public void hitEffect(ServerLevel level, LivingEntity target, int tier) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, at, 10 + tier * 4, 0.3);
        Fx.burst(level, Fx.dust(theme().accent(), 1.0f), at, 5, 0.12);
    }

    private static void strike(ServerLevel level, ServerPlayer player, Vec3 at) {
        // a charged ring marks the spot, sparks fly up
        Fx.ring(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.2, 0), 1.2, 16);
        Fx.ring(level, Fx.dust(0xFFFFF07A, 1.3f), at.add(0, 0.1, 0), 0.8, 12);
        for (int i = 0; i < 6; i++) Fx.moving(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.3, 0),
                new Vec3((level.random.nextDouble() - 0.5) * 0.3, 0.4 + level.random.nextDouble() * 0.3, (level.random.nextDouble() - 0.5) * 0.3));
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at.x, at.y, at.z);
        bolt.setCause(player);
        level.addFreshEntity(bolt);
    }
}
