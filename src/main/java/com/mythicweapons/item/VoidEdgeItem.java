package com.mythicweapons.item;

import com.mythicweapons.Fx;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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

/**
 * Void Edge: teleport behind the target in view; passive backstab bonus (see ModEvents);
 * a backstab marks the target, and Void Step onto your own marked target costs no Power.
 */
public class VoidEdgeItem extends MythicWeaponItem {
    private static final double STEP_RANGE = 12, STEP_RANGE_T3 = 16;
    private static final String MARK_UNTIL = "mythicweapons.voidMarkUntil", MARK_BY = "mythicweapons.voidMarkBy";

    public VoidEdgeItem() {
        super("void_edge", new float[] {7, 9, 11}, new float[] {1.6f, 1.6f, 1.7f}, List.of(
                new Ability("void_step", "rmb", 1, 6, 5, 4),
                Ability.passive("backstab"),
                Ability.passive("void_mark")));
    }

    /** Damage multiplier for hits from behind. */
    public static float backstabMultiplier(int tier) {
        return pick(tier, 1.5f, 1.75f, 2f);
    }

    /** How long a backstab mark lasts, in ticks. */
    public static int markTicks(int tier) {
        return (int) pick(tier, 100, 120, 160);
    }

    /** True when the attacker stands behind the target (looking at its back). */
    public static boolean isBehind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = flat(target.getLookAngle());
        Vec3 toTarget = flat(target.position().subtract(attacker.position()));
        return facing.dot(toTarget) > 0.5;
    }

    // ---- Void Mark ----

    /** Called on a backstab: marks the target for this player and shows a sigil over it while the mark lasts. */
    public static void mark(ServerLevel level, ServerPlayer player, LivingEntity target, int tier) {
        long until = level.getGameTime() + markTicks(tier);
        CompoundTag data = target.getPersistentData();
        boolean fresh = !isMarkedBy(target, player, level);
        data.putLong(MARK_UNTIL, until);
        data.putUUID(MARK_BY, player.getUUID());
        if (fresh) {
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 0.6f);
            sigil(level, target, until);
        }
        // a marked player can't see the sigil over their own head: tell them, and give them a cue
        if (target instanceof ServerPlayer victim) {
            victim.displayClientMessage(Component.translatable("message.mythicweapons.void_marked",
                    player.getDisplayName(), formatSeconds(markTicks(tier)))
                    .withStyle(s -> s.withColor(WeaponTheme.of("void_edge").title())), true);
            if (fresh) victim.playNotifySound(SoundEvents.ENDERMAN_STARE, SoundSource.PLAYERS, 0.5f, 1.6f);
        }
    }

    private static boolean isMarkedBy(LivingEntity target, Player player, ServerLevel level) {
        CompoundTag data = target.getPersistentData();
        return target.isAlive() && data.hasUUID(MARK_BY) && data.getUUID(MARK_BY).equals(player.getUUID())
                && data.getLong(MARK_UNTIL) > level.getGameTime();
    }

    private static void clearMark(LivingEntity target) {
        target.getPersistentData().remove(MARK_UNTIL);
        target.getPersistentData().remove(MARK_BY);
    }

    /** A small violet ring above the target's head, redrawn every 5 ticks until the mark ends. */
    private static void sigil(ServerLevel level, LivingEntity target, long until) {
        WeaponTheme t = WeaponTheme.of("void_edge");
        Fx.later(0, new Runnable() {
            int spin;

            @Override
            public void run() {
                CompoundTag data = target.getPersistentData();
                if (!target.isAlive() || data.getLong(MARK_UNTIL) != until || level.getGameTime() > until) return;
                Vec3 top = target.position().add(0, target.getBbHeight() + 0.5, 0);
                Fx.ring(level, Fx.dust(t.title(), 0.8f), top, 0.45, 8);
                double a = spin++ * 0.7;
                Fx.dot(level, Fx.dust(t.accent(), 0.9f), top.add(Math.cos(a) * 0.45, 0, Math.sin(a) * 0.45));
                if (level.random.nextFloat() < 0.5f) Fx.dot(level, ParticleTypes.REVERSE_PORTAL, top);
                Fx.later(5, this);
            }
        });
    }

    /** How far away a marked target can be for Void Step to find it without looking at it. */
    public static double markRange(int tier) {
        return pick(tier, 24, 24, 32);
    }

    /**
     * Who Void Step goes to: the one you look at if it is your marked target; otherwise your nearest
     * marked target in range, even out of sight; otherwise whoever you look at.
     */
    @Nullable
    private static LivingEntity stepTarget(ServerLevel level, ServerPlayer player, int tier) {
        LivingEntity looked = rayTarget(player, tier >= 3 ? STEP_RANGE_T3 : STEP_RANGE);
        if (looked != null && isMarkedBy(looked, player, level)) return looked;
        double r = markRange(tier);
        LivingEntity best = null;
        double bestDist = r * r;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                e -> e != player && isMarkedBy(e, player, level))) {
            double d = e.distanceToSqr(player);
            if (d <= bestDist) { bestDist = d; best = e; }
        }
        return best != null ? best : looked;
    }

    @Override
    protected int powerCost(Ability ability, ServerPlayer player, int tier) {
        if (ability.key().equals("void_step")) {
            ServerLevel level = (ServerLevel) player.level();
            LivingEntity target = stepTarget(level, player, tier);
            if (target != null && isMarkedBy(target, player, level)) return 0;
        }
        return ability.cost();
    }

    // ---- effects ----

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

    // ---- Void Step ----

    /** A free spot behind the target (or beside it), so the player never lands inside a wall. */
    @Nullable
    private static Vec3 landingSpot(ServerLevel level, ServerPlayer player, LivingEntity target, Vec3 facing) {
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        Vec3[] dirs = {facing.scale(-1), side, side.scale(-1), facing};
        for (Vec3 dir : dirs) {
            for (double dist : new double[] {1.5, 1.0}) {
                for (double up : new double[] {0, 1}) {
                    Vec3 p = target.position().add(dir.scale(dist)).add(0, up, 0);
                    if (level.noCollision(player, player.getBoundingBox().move(p.subtract(player.position())))) return p;
                }
            }
        }
        return null;
    }

    @Override
    protected boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier) {
        if (!key.equals("void_step")) return false;
        LivingEntity target = stepTarget(level, player, tier);
        if (target == null) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.no_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        Vec3 facing = flat(target.getLookAngle());
        if (facing == Vec3.ZERO) facing = flat(target.position().subtract(player.position()));
        Vec3 dest = landingSpot(level, player, target, facing);
        if (dest == null) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.no_room")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        boolean marked = isMarkedBy(target, player, level);
        if (marked) clearMark(target); // the mark is spent on the free step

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
        // face the target from wherever we land
        Vec3 look = target.position().subtract(dest);
        float yaw = (float) (Math.toDegrees(Math.atan2(-look.x, look.z)));
        player.teleportTo(level, dest.x, dest.y, dest.z, yaw, 0f);
        Vec3 end = player.position();
        Fx.line(level, Fx.dust(t.title(), 0.8f), start.add(0, 1, 0), end.add(0, 1, 0), 3);
        Fx.dot(level, ParticleTypes.FLASH, end.add(0, 1, 0));
        Fx.ring(level, Fx.dust(t.accent(), 1.2f), end.add(0, 0.1, 0), 1.0, 18);
        level.sendParticles(ParticleTypes.PORTAL, dest.x, dest.y + 1, dest.z, 40, 0.3, 0.6, 0.3, 0.3);
        level.playSound(null, dest.x, dest.y, dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, marked ? 0.8f : 1.3f);
        if (marked) Fx.burst(level, Fx.dust(t.accent(), 1.2f), target.position().add(0, target.getBbHeight() + 0.5, 0), 14, 0.3);
        if (tier >= 2) player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, tier >= 3 ? 60 : 40, 0, false, false));
        if (tier >= 3) target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        return true;
    }
}
