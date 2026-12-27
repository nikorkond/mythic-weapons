package com.mythicweapons;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Blood Chains, the Blood Ring's second ability, from tier II (after the Purge): Shift + right click with an empty hand, 5 blood charges. Chains
 * of blood come out of the ground and hold the creature (or player) you look at in place for 5 seconds.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BloodChains {
    public static final int COST = 5;
    private static final int HOLD_TICKS = 5 * 20;
    private static final int VESSEL_COST = 3, VESSEL_HOLD_TICKS = 7 * 20;
    private static final double RANGE = 24;
    private static final DustParticleOptions CHAIN = new DustParticleOptions(new Vector3f(0.45f, 0f, 0.03f), 1.1f);
    private static final DustParticleOptions LINK = new DustParticleOptions(new Vector3f(0.75f, 0.05f, 0.08f), 0.8f);

    private record Hold(ResourceKey<Level> level, Vec3 pos, float yRot, float xRot, long until) {}

    private static final Map<UUID, Hold> HELD = new HashMap<>();

    /** Shift + right click into the air (BloodAbilityPacket): the creature looked at, up to 24 blocks, walls stop the look. */
    public static void useOnLook(ServerPlayer p) {
        if (!unlocked(p)) return;
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getViewVector(1f).scale(RANGE));
        HitResult block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        AABB box = p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, box, BloodChains::canHold);
        if (hit == null) {
            say(p, "message.mythicweapons.blood_ring.no_target");
            return;
        }
        use(p, (LivingEntity) hit.getEntity());
    }

    /** Shift + right click right on a creature close by: that is not "the air", so it comes here. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer p)) return;
        if (!p.isShiftKeyDown() || !p.getMainHandItem().isEmpty() || !BloodRingEvent.hasBlood(p)) return;
        if (!canHold(event.getTarget())) return;
        event.setCanceled(true);
        if (!unlocked(p)) return;
        use(p, (LivingEntity) event.getTarget());
    }

    /** Only a tier II ring (after the Purge) has the chains. */
    private static boolean unlocked(ServerPlayer p) {
        if (Vessel.is(p) || com.mythicweapons.item.BloodRingItem.tier(BloodRingEvent.ringStack(p)) >= 2) return true;
        say(p, "message.mythicweapons.blood_ring.chains_locked");
        return false;
    }

    private static boolean canHold(Entity e) {
        if (!(e instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) return false;
        return !(e instanceof Player pl) || !pl.isCreative();
    }

    private static void use(ServerPlayer p, LivingEntity target) {
        if (!p.isAlive() || p.isSpectator() || !BloodRingEvent.hasBlood(p) || target == p) return;
        if (HELD.containsKey(target.getUUID())) return; // already chained
        // the vessel's chains are cheaper and hold longer
        boolean vessel = Vessel.is(p);
        int cost = vessel ? VESSEL_COST : COST, holdTicks = vessel ? VESSEL_HOLD_TICKS : HOLD_TICKS;
        if (BloodRingPower.charges(p) < cost) {
            say(p, "message.mythicweapons.blood_ring.no_blood");
            return;
        }
        BloodRingPower.setCharges(p, BloodRingPower.charges(p) - cost);
        ServerLevel level = p.serverLevel();
        long until = level.getGameTime() + holdTicks;
        HELD.put(target.getUUID(), new Hold(level.dimension(), target.position(), target.getYRot(), target.getXRot(), until));
        target.setDeltaMovement(Vec3.ZERO);
        if (target instanceof Mob mob) mob.getNavigation().stop();
        // a player's own client keeps walking: slowness takes the will, the server takes them back every tick
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, holdTicks, 9, false, false, true));
        if (target instanceof ServerPlayer held) {
            held.displayClientMessage(Component.translatable("message.mythicweapons.blood_ring.chained")
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.5f, 0.6f);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1f, 0.5f);
        level.sendParticles(CHAIN, target.getX(), target.getY() + 0.1, target.getZ(), 40, 0.6, 0.05, 0.6, 0);
        drawChains(level, target, 0);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || HELD.isEmpty()) return;
        long now = level.getGameTime();
        Iterator<Map.Entry<UUID, Hold>> it = HELD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Hold> e = it.next();
            Hold hold = e.getValue();
            if (hold.level() != level.dimension()) continue;
            Entity entity = level.getEntity(e.getKey());
            if (!(entity instanceof LivingEntity target) || !target.isAlive()) {
                it.remove();
                continue;
            }
            if (now >= hold.until()) {
                it.remove();
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.5f, 0.6f);
                level.sendParticles(LINK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 30, 0.4, 0.6, 0.4, 0);
                continue;
            }
            Vec3 at = hold.pos();
            target.setDeltaMovement(Vec3.ZERO);
            if (target.position().distanceToSqr(at) > 0.0025) {
                if (target instanceof ServerPlayer held) held.connection.teleport(at.x, at.y, at.z, held.getYRot(), held.getXRot());
                else target.teleportTo(at.x, at.y, at.z);
            }
            if (target instanceof Mob mob) mob.getNavigation().stop();
            long left = hold.until() - now;
            if (left % 4 == 0) drawChains(level, target, left);
        }
    }

    /** Four chains from the ground around the target up to its middle, links every quarter block. */
    private static void drawChains(ServerLevel level, LivingEntity target, long phase) {
        double r = Math.max(1.0, target.getBbWidth() + 0.5);
        Vec3 mid = target.position().add(0, target.getBbHeight() * 0.5, 0);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            Vec3 anchor = target.position().add(Math.cos(a) * r, 0.05, Math.sin(a) * r);
            Vec3 d = mid.subtract(anchor);
            int steps = (int) Math.ceil(d.length() / 0.25);
            for (int s = 0; s <= steps; s++) {
                Vec3 q = anchor.add(d.scale(s / (double) steps));
                level.sendParticles((s + phase) % 2 == 0 ? CHAIN : LINK, q.x, q.y, q.z, 1, 0, 0, 0, 0);
            }
        }
    }

    private static void say(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key)
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
    }

    private BloodChains() {}
}
