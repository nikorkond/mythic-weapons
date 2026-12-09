package com.mythicweapons.item;

import com.mythicweapons.Fx;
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
import net.minecraft.world.entity.player.Player;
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
    public void heldEffect(ServerLevel level, Player player, int tier) {
        // void motes drifting into the blade; a cyan spark now and then
        for (int i = 0; i < tier; i++) {
            if (level.random.nextFloat() < 0.6f) Fx.dot(level, ParticleTypes.REVERSE_PORTAL, jitter(level, handPos(player), 0.35));
        }
        if (level.random.nextFloat() < 0.12f * tier) Fx.dot(level, Fx.dust(theme().accent(), 0.6f), jitter(level, handPos(player), 0.25));
    }

    @Override
    public void hitEffect(ServerLevel level, LivingEntity target, int tier) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Fx.burst(level, ParticleTypes.PORTAL, at, 12 + tier * 4, 0.4);
        Fx.burst(level, Fx.dust(theme().title(), 0.9f), at, 6, 0.1);
        Fx.burst(level, Fx.dust(theme().accent(), 0.7f), at, 3, 0.15);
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

        Vec3 start = player.position();
        WeaponTheme t = theme();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 30, 0.3, 0.6, 0.3, 0.05);
        for (int k = 0; k < 6; k++) { // the place you left collapses into a point
            final int i = k;
            Fx.later(k, () -> {
                double r = 1.3 - i * 0.22;
                for (double h = 0.2; h < 2; h += 0.6) Fx.ring(level, Fx.dust(0xFF6A3BD0, 1.0f), start.add(0, h + i * 0.1, 0), r, 10);
            });
        }
        player.teleportTo(level, dest.x, target.getY(), dest.z, target.getYRot(), 0f);
        Vec3 end = player.position();
        Fx.line(level, Fx.dust(t.title(), 0.8f), start.add(0, 1, 0), end.add(0, 1, 0), 3);
        Fx.dot(level, ParticleTypes.FLASH, end.add(0, 1, 0));
        Fx.ring(level, Fx.dust(t.accent(), 1.2f), end.add(0, 0.1, 0), 1.0, 18);
        level.sendParticles(ParticleTypes.PORTAL, dest.x, target.getY() + 1, dest.z, 40, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, dest.x, target.getY(), dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.3f);
        if (tier >= 2) player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, tier >= 3 ? 60 : 40, 0, false, false));
        if (tier >= 3) target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        return true;
    }
}
