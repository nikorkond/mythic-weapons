package com.mythicweapons;

import com.mythicweapons.network.CrossScenePacket;
import com.mythicweapons.network.ModNetwork;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Golden Cross's judgement: whoever hits a vessel (the player with the heart) with it starts a scene. The inquisitor
 * takes them by the collar, strikes, knocks them off the ground, lands on them and beats their face with the cross; then
 * lifts it high in the dark and brings it down in a great cross of light: it breaks. Altogether it takes half of the vessel's full health, whatever armor they wear;
 * only the last blow can kill. Until it is over both are held in place and nothing else can hurt them.
 * What it looks like: client/CrossSceneRig (movements), CrossSceneRenderer (bodies), CrossSceneFx (light, broken ground) and
 * CrossSceneView (camera, screen); the times here are for both sides.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class CrossScene {
    /** Turned off for now: a hit with the Golden Cross is an ordinary hit, the scene starts only with /mythicweapons run event:cross. */
    public static final boolean BY_HIT = false;

    /** Ticks: the back hits the ground, the inquisitor lands on them, thrown down again by the collar, the cross goes up, the last blow, the end. */
    public static final int FALLEN = 38, LANDS = 44, SLAM = 122, RAISE = 128, FINAL = 156, END = 210;
    /** Standing: across the face, under the jaw; then on the ground, faster and faster. */
    public static final int[] STANDING = {17, 26}, BLOWS = {57, 67, 75, 80, 85, 89, 93, 97};
    /** Every blow but the last one. */
    public static final int[] HITS = {17, 26, 57, 67, 75, 80, 85, 89, 93, 97, SLAM};
    /** Blocks from where the vessel stands: the inquisitor behind, the vessel's face in front once they lie. */
    public static final double STANDS = 1.1, FACE = 1.27;
    /** Parts of the full health: each of the 11 blows, the last one: half in all. */
    private static final float BLOW = 0.02f, LAST = 0.5f - 11 * BLOW;

    private static final class Scene {
        final ServerPlayer attacker;
        @Nullable final ServerPlayer victim; // null: only a look at it (the command)
        final ServerLevel level;
        final Vec3 at, dir, stands;
        final float yaw;
        int t;

        Scene(ServerPlayer attacker, @Nullable ServerPlayer victim, Vec3 at, Vec3 dir, Vec3 stands) {
            this.attacker = attacker;
            this.victim = victim;
            this.level = attacker.serverLevel();
            this.at = at;
            this.dir = dir;
            this.stands = stands;
            this.yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        }
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    /** The scene's own damage passes; any other does not. */
    private static boolean striking;

    private CrossScene() {}

    // ---- the start --------------------------------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (of(p) != null) {
            event.setCanceled(true);
            return;
        }
        if (!BY_HIT || !(event.getTarget() instanceof ServerPlayer victim) || !p.getMainHandItem().is(ModItems.goldenCross())) return;
        if (!Vessel.is(victim) || !Rank.of(p).atLeast(Rank.INQUISITOR) || victim.isCreative() || victim.isSpectator() || !victim.isAlive() || !p.canHarmPlayer(victim)) return;
        if (start(p, victim)) event.setCanceled(true);
    }

    /** victim null: nobody is hurt, the inquisitor's own client shows a dummy (/mythicweapons run event:cross). */
    public static boolean start(ServerPlayer p, @Nullable ServerPlayer victim) {
        if (of(p) != null || victim != null && of(victim) != null) return false;
        Vec3 dir = victim == null ? p.getLookAngle() : victim.position().subtract(p.position());
        dir = dir.multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = Vec3.directionFromRotation(0, p.getYRot());
        dir = dir.normalize();
        Vec3 at = victim == null ? p.position().add(dir.scale(STANDS)) : victim.position();
        ServerLevel level = p.serverLevel();
        HitResult floor = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (floor.getType() == HitResult.Type.MISS) return false; // nothing to lie on: an ordinary hit
        at = floor.getLocation();
        // a wall behind them: the body needs almost 2 blocks, everything moves back
        Vec3 chest = at.add(0, 0.4, 0);
        HitResult wall = level.clip(new ClipContext(chest, chest.add(dir.scale(1.9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) {
            Vec3 moved = at.subtract(dir.scale(1.9 - wall.getLocation().distanceTo(chest)));
            if (free(level, p, moved)) at = moved;
        }
        Vec3 stands = at.subtract(dir.scale(STANDS));
        if (!free(level, p, stands)) stands = p.position();
        Scene s = new Scene(p, victim, at, dir, stands);
        SCENES.add(s);
        for (ServerPlayer one : both(s)) {
            one.stopRiding();
            one.stopUsingItem();
            one.closeContainer();
            one.setDeltaMovement(Vec3.ZERO);
        }
        hold(s, true);
        send(s, false);
        return true;
    }

    private static boolean free(ServerLevel level, ServerPlayer p, Vec3 at) {
        return level.noCollision(p, new AABB(at.x - 0.3, at.y + 0.01, at.z - 0.3, at.x + 0.3, at.y + 1.8, at.z + 0.3));
    }

    // ---- the scene --------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SCENES.isEmpty()) return;
        for (Scene s : new ArrayList<>(SCENES)) {
            if (!SCENES.contains(s)) continue;
            s.t++;
            boolean over = s.t >= END, broken = !there(s, s.attacker) || s.victim != null && !there(s, s.victim) && s.t < FINAL;
            if (!over && !broken && s.t < FINAL && s.victim != null && !s.attacker.getMainHandItem().is(ModItems.goldenCross())) broken = true;
            if (over || broken) {
                end(s);
                continue;
            }
            hold(s, false);
            act(s);
        }
    }

    private static boolean there(Scene s, ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.level() == s.level;
    }

    private static List<ServerPlayer> both(Scene s) {
        return s.victim == null ? List.of(s.attacker) : List.of(s.attacker, s.victim);
    }

    private static void hold(Scene s, boolean turn) {
        hold(s, s.attacker, s.stands, s.yaw, turn);
        if (s.victim != null) hold(s, s.victim, s.at, s.yaw + 180, turn);
    }

    private static void hold(Scene s, ServerPlayer p, Vec3 at, float yaw, boolean turn) {
        if (!there(s, p)) return;
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        if (turn || p.position().distanceToSqr(at) > 0.0025) p.connection.teleport(at.x, at.y, at.z, yaw, 0);
    }

    /** Sounds and damage; what is seen is up to the clients. */
    private static void act(Scene s) {
        for (int hit : HITS) {
            if (s.t == hit - 2 && hit != SLAM) sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.65f + s.level.random.nextFloat() * 0.2f);
            if (s.t != hit) continue;
            boolean heavy = hit <= BLOWS[1] || hit == BLOWS[BLOWS.length - 1];
            if (hit != SLAM) {
                sound(s, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.6f + s.level.random.nextFloat() * 0.15f);
                sound(s, SoundEvents.PLAYER_ATTACK_STRONG, 1f, 0.6f);
                sound(s, SoundEvents.ANVIL_LAND, heavy ? 0.35f : 0.18f, 1.3f + s.level.random.nextFloat() * 0.3f);
                if (heavy) sound(s, SoundEvents.BELL_BLOCK, 0.7f, 0.6f);
            }
            if (s.victim != null) hurt(s, BLOW, false);
        }
        switch (s.t) {
            case 5 -> sound(s, SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 0.7f); // the collar
            case 35 -> sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.5f);
            case FALLEN -> thud(s, 0.9f);
            case LANDS -> thud(s, 0.7f);
            case 111 -> sound(s, SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 0.6f);
            case SLAM -> {
                thud(s, 1.2f);
                sound(s, SoundEvents.GENERIC_EXPLODE, 0.4f, 1.3f);
            }
            case RAISE + 4 -> {
                sound(s, SoundEvents.BEACON_ACTIVATE, 1.2f, 0.6f);
                sound(s, SoundEvents.BELL_RESONATE, 1.5f, 0.7f);
            }
            case RAISE, RAISE + 14 -> sound(s, SoundEvents.WARDEN_HEARTBEAT, 2f, 0.6f);
            case FINAL - 2 -> sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 0.5f);
            case FINAL -> last(s);
            case FINAL + 3 -> { // after a held breath: the light
                sound(s, SoundEvents.TRIDENT_THUNDER, 2f, 0.9f);
                sound(s, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.5f, 0.7f);
                sound(s, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.6f);
                sound(s, SoundEvents.BELL_BLOCK, 2f, 0.5f);
            }
            default -> { }
        }
    }

    private static void thud(Scene s, float volume) {
        sound(s, SoundEvents.PLAYER_BIG_FALL, volume, 0.6f);
        sound(s, SoundEvents.ROOTED_DIRT_BREAK, volume, 0.6f);
    }

    /** The cross strikes and breaks. */
    private static void last(Scene s) {
        sound(s, SoundEvents.PLAYER_ATTACK_CRIT, 1.2f, 0.5f);
        sound(s, SoundEvents.ANVIL_LAND, 0.5f, 0.8f);
        sound(s, SoundEvents.ITEM_BREAK, 1f, 0.7f);
        if (s.victim == null) return;
        if (!s.attacker.getAbilities().instabuild) s.attacker.getMainHandItem().shrink(1);
        hurt(s, LAST, true);
    }

    private static void sound(Scene s, SoundEvent sound, float volume, float pitch) {
        s.level.playSound(null, s.at.x, s.at.y + 0.5, s.at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** That part of their full health, past armor and potions; golden hearts go first. Only the last blow may kill. */
    private static void hurt(Scene s, float part, boolean last) {
        ServerPlayer v = s.victim;
        float amount = v.getMaxHealth() * part, soaked = Math.min(v.getAbsorptionAmount(), amount);
        v.setAbsorptionAmount(v.getAbsorptionAmount() - soaked);
        float left = v.getHealth() - (amount - soaked);
        if (left > 0.01f) v.setHealth(left);
        else if (!last) v.setHealth(Math.min(v.getHealth(), 1));
        else {
            DamageSource source = v.damageSources().indirectMagic(s.attacker, s.attacker);
            v.setHealth(Math.min(v.getHealth(), 1));
            v.invulnerableTime = 0;
            striking = true;
            try {
                v.hurt(source, 1000); // killed by the inquisitor; the heart may still save them (Vessel.onDeath)
            } finally {
                striking = false;
            }
            return;
        }
        flinch(s);
    }

    /** Red, as after any hit. */
    private static void flinch(Scene s) {
        s.level.broadcastDamageEvent(s.victim, s.victim.damageSources().indirectMagic(s.attacker, s.attacker));
    }

    private static void end(Scene s) {
        SCENES.remove(s);
        send(s, true);
        if (s.victim != null && there(s, s.victim) && s.t >= FINAL) s.victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false, true));
    }

    private static void send(Scene s, boolean stop) {
        ModNetwork.sendCrossScene(s.attacker, s.victim, new CrossScenePacket(s.attacker.getId(), s.victim == null ? 0 : s.victim.getId(), stop, s.at, s.yaw));
    }

    // ---- nothing else happens to them -------------------------------------------------------------------------------

    @Nullable
    private static Scene of(LivingEntity e) {
        for (Scene s : SCENES) if (e == s.attacker || e == s.victim) return s;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingAttackEvent event) {
        if (SCENES.isEmpty() || striking || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (of(event.getEntity()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Scene s = of(event.getEntity());
        if (s != null) end(s);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SCENES.clear();
    }
}
