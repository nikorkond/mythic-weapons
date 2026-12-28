package com.mythicweapons;

import com.mythicweapons.item.BloodRingItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * The Blood Ring event: for 35 seconds one player hears whispers around them and reads whispered lines
 * about murder, betrayal and sin in chat. Only that player hears and sees any of it.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BloodRingEvent {
    /** How long the player has to answer the question, in ticks. */
    private static final int ANSWER_TIME = 60 * 20;
    /** Players asked "Do you crave revenge?": game time by which they must answer. */
    private static final java.util.Map<UUID, Long> ASKED = new java.util.concurrent.ConcurrentHashMap<>();

    /** How long the whispers go on, in ticks; 3 s more for the last sound, so phase one takes 35 s. */
    private static final int DURATION = 32 * 20;
    /** Whispered lines in lang: event.mythicweapons.blood_ring.whisper.1 .. LINES. */
    private static final int LINES = 16;

    private BloodRingEvent() {}

    public static void start(ServerPlayer target) {
        MinecraftServer server = target.getServer();
        UUID id = target.getUUID();
        RandomSource rnd = target.getRandom();

        List<Integer> lines = new ArrayList<>();
        for (int i = 1; i <= LINES; i++) lines.add(i);
        Collections.shuffle(lines, new java.util.Random(rnd.nextLong()));

        // a storm only this player sees and hears
        storm(target, true);

        // blind for the whole event (no particles, no icon flicker)
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, DURATION + 10 * 20, 0, false, false, true));

        // a heartbeat first, then whispers every 2.5-4.5 s
        Fx.later(0, () -> withPlayer(server, id, p -> sound(p, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.7f, Vec3.ZERO)));
        int t = 40, n = 0;
        while (t < DURATION && n < lines.size()) {
            int line = lines.get(n++);
            Fx.later(t, () -> withPlayer(server, id, p -> whisper(p, line)));
            t += 50 + rnd.nextInt(41);
        }
        t = DURATION;
        Fx.later(t, () -> withPlayer(server, id, p -> sound(p, SoundEvents.SOUL_ESCAPE, 1f, 0.5f, Vec3.ZERO)));
        int end = t + 60;
        // no chat for the whole event: only the whispers on screen
        com.mythicweapons.network.ModNetwork.sendWhisper(target, 0, end);
        Fx.later(end, () -> withPlayer(server, id, p -> {
            storm(p, false);
            com.mythicweapons.network.ModNetwork.sendWhisper(p, 0, 0);
            ask(p);
        }));
    }

    /** End of the first phase: the question in the middle of the screen; "yes" in chat starts phase two. */
    private static void ask(ServerPlayer p) {
        ASKED.put(p.getUUID(), p.serverLevel().getGameTime() + ANSWER_TIME);
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -1, ANSWER_TIME);
        sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.5f, Vec3.ZERO);
    }

    /** The answer is read from chat and not shown to anyone else. Other messages go through as usual. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onChat(net.minecraftforge.event.ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        Long until = ASKED.get(p.getUUID());
        if (until == null) return;
        if (p.serverLevel().getGameTime() > until) { ASKED.remove(p.getUUID()); return; }
        String answer = event.getRawText().trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}]", "");
        boolean yes = answer.equals("tak") || answer.equals("yes");
        boolean no = answer.equals("nie") || answer.equals("no");
        if (!yes && !no) return;
        event.setCanceled(true);
        ASKED.remove(p.getUUID());
        p.getServer().execute(() -> {
            if (yes) { com.mythicweapons.network.ModNetwork.sendWhisper(p, -1, 0); phaseTwo(p); }
            else heartstop(p);
        });
    }

    /** Heartstop effect length, in ticks: 25 s to drink milk. */
    private static final int HEARTSTOP_TIME = 25 * 20;

    /** The answer "no": the heart starts to stop. The screen beats faster every second (client/WhisperOverlay). */
    private static void heartstop(ServerPlayer p) {
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -2, 4 * 20);
        p.addEffect(new MobEffectInstance(ModEffects.HEARTSTOP.get(), HEARTSTOP_TIME, 0, false, false, true));
        sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.5f, Vec3.ZERO);
    }

    /** Heartstop ran out (milk removes it without this): the player dies. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onExpired(net.minecraftforge.event.entity.living.MobEffectEvent.Expired event) {
        if (event.getEffectInstance() == null || event.getEffectInstance().getEffect() != ModEffects.HEARTSTOP.get()) return;
        net.minecraft.world.entity.LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        // after the effect is gone from the list, not in the middle of ticking effects
        e.getServer().execute(() -> { if (e.isAlive()) e.hurt(ModEffects.heartstop(e), Float.MAX_VALUE); });
    }

    /** The Blood Sea dimension (data/mythicweapons/dimension/blood_sea.json): an endless flat sea of blood under red fog. */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> BLOOD_SEA = net.minecraft.resources.ResourceKey.create(
            net.minecraft.core.registries.Registries.DIMENSION, new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood_sea"));
    /** Top of the walkable blood surface (bedrock 0-2, blood at 3, standing height 15/16): the ring floats over it. */
    static final double SURFACE = 3 + 15 / 16.0;
    /** Facing east (yaw -90): the full moon hangs low in the east, right above the ring. */
    static final Vec3 ARRIVAL = new Vec3(-4.5, SURFACE + 0.05, 0.5);
    /** Where the ring floats; on the Blood Sea the camera always looks at it (client/BloodSeaSky.lookAtRing). */
    public static final Vec3 RING_AT = new Vec3(5.5, SURFACE + 1.45, 0.5);
    static final float ARRIVAL_YAW = -90f;

    /** Phase two ("yes"): a heartbeat, the screen goes dark, and the player wakes up on the Blood Sea facing the floating ring. */
    private static void phaseTwo(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        net.minecraft.server.level.ServerLevel sea = server.getLevel(BLOOD_SEA);
        if (sea == null) return;
        UUID id = p.getUUID();
        sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.5f, Vec3.ZERO);
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
        Fx.later(40, () -> withPlayer(server, id, pl -> {
            pl.removeEffect(MobEffects.BLINDNESS);
            pl.teleportTo(sea, ARRIVAL.x, ARRIVAL.y, ARRIVAL.z, ARRIVAL_YAW, -8f); // looking at the ring and the moon
            pl.fallDistance = 0;
            sound(pl, SoundEvents.SOUL_ESCAPE, 1f, 0.4f, Vec3.ZERO);
        }));
    }

    /** While anyone is on the Blood Sea the ring is kept there (put back if missing) and red dust circles it. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onLevelTick(net.minecraftforge.event.TickEvent.LevelTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || event.level.dimension() != BLOOD_SEA) return;
        if (!(event.level instanceof net.minecraft.server.level.ServerLevel sea) || sea.players().isEmpty()) return;
        long time = sea.getGameTime();
        if (!sea.isLoaded(net.minecraft.core.BlockPos.containing(RING_AT))) return;
        net.minecraft.world.entity.item.ItemEntity ring = findRing(sea);
        if (ring != null) {
            // close enough: the ring takes you (and goes onto your finger)
            for (ServerPlayer p : sea.players()) {
                if (p.isSpectator() || !p.isAlive() || wearsRing(p)) continue;
                Vec3 at = p.position();
                double dx = at.x - ring.getX(), dz = at.z - ring.getZ(), dy = ring.getY() - at.y;
                if (dx * dx + dz * dz < RING_REACH * RING_REACH && dy > -1 && dy < 2.5) {
                    takeRing(p, ring);
                    return;
                }
            }
        }
        if (time % 4 != 0) return;
        if (ring == null) {
            // put back only for someone who does not have it yet
            if (time % 20 == 0 && sea.players().stream().anyMatch(p -> !wearsRing(p))) spawnRing(sea);
            return;
        }
        if (!ring.hasGlowingTag()) outline(sea, ring); // rings from before the outline
        if (ring.position().distanceToSqr(RING_AT) > 0.01) ring.setPos(RING_AT); // rings from before it was raised
        glow(sea, ring);
    }

    /** How close (blocks, flat) you must walk to the ring for it to take you. */
    private static final double RING_REACH = 1.3;

    /** The Blood Ring being worn (in its Curios slot), or empty. */
    public static net.minecraft.world.item.ItemStack ringStack(net.minecraft.world.entity.LivingEntity p) {
        return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).resolve()
                .flatMap(inv -> inv.findFirstCurio(ModItems.BLOOD_RING.get()))
                .map(top.theillusivec4.curios.api.SlotResult::stack).orElse(net.minecraft.world.item.ItemStack.EMPTY);
    }

    /** The ring's blood powers: wearing the ring, or the False God's vessel (Vessel) without it. */
    public static boolean hasBlood(net.minecraft.world.entity.LivingEntity p) {
        return wearsRing(p) || p instanceof net.minecraft.world.entity.player.Player pl && Vessel.is(pl);
    }

    /** Wearing the Blood Ring in a Curios slot. */
    public static boolean wearsRing(net.minecraft.world.entity.LivingEntity p) {
        return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).resolve()
                .flatMap(inv -> inv.findFirstCurio(ModItems.BLOOD_RING.get())).isPresent();
    }

    /**
     * The ring is taken: it goes straight onto the finger (Curios ring slot; whatever was there goes back to the inventory),
     * half the player's health is gone and, while it is worn, max health is 10 (BloodRingItem).
     */
    private static void takeRing(ServerPlayer p, net.minecraft.world.entity.item.ItemEntity ring) {
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(ModItems.BLOOD_RING.get());
        float half = p.getHealth() / 2f;
        boolean worn = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).resolve().flatMap(inv -> inv.getStacksHandler("ring").map(h -> {
            var stacks = h.getStacks();
            if (stacks.getSlots() == 0) return false;
            int slot = 0;
            for (int i = 0; i < stacks.getSlots(); i++) {
                if (stacks.getStackInSlot(i).isEmpty()) { slot = i; break; }
            }
            net.minecraft.world.item.ItemStack old = stacks.getStackInSlot(slot);
            if (!old.isEmpty()) p.getInventory().placeItemBackInInventory(old.copy());
            inv.setEquippedCurio("ring", slot, stack);
            return true;
        })).orElse(false);
        if (!worn) p.getInventory().placeItemBackInInventory(stack); // no ring slot at all
        ring.discard();
        net.minecraft.server.level.ServerLevel level = p.serverLevel();
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.7f, 0f, 0.05f), 1.6f),
                p.getX(), p.getY() + 1, p.getZ(), 60, 0.5, 0.8, 0.5, 0);
        sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.5f, Vec3.ZERO);
        sound(p, SoundEvents.SOUL_ESCAPE, 1f, 0.4f, Vec3.ZERO);
        // after Curios has applied the -10 max health
        UUID id = p.getUUID();
        MinecraftServer server = p.getServer();
        Fx.later(2, () -> withPlayer(server, id, pl -> pl.setHealth(Math.min(half, pl.getMaxHealth()))));
        // the screen breaks like glass (client/ShatterOverlay); while it is black, the player goes home
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -3, 0);
        Fx.later(SHATTER_HOME_TICKS, () -> withPlayer(server, id, BloodRingEvent::sendHome));
        RingHints.ringTaken(p, SHATTER_HOME_TICKS); // the last wearer's diary near home, and the ring tells what it wants
    }

    /** When the shattered screen has gone black (cracks 1.5 s + falling 1.5 s, then a bit). */
    private static final int SHATTER_HOME_TICKS = 64;

    /** To the player's spawn point: their bed or anchor if they have one (without using a charge), else the world spawn. */
    static void sendHome(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        net.minecraft.server.level.ServerLevel level = server.getLevel(p.getRespawnDimension());
        net.minecraft.core.BlockPos bed = p.getRespawnPosition();
        java.util.Optional<Vec3> spot = level != null && bed != null
                ? net.minecraft.world.entity.player.Player.findRespawnPositionAndUseSpawnBlock(level, bed, p.getRespawnAngle(), p.isRespawnForced(), true)
                : java.util.Optional.empty();
        if (spot.isEmpty()) {
            level = server.overworld();
            net.minecraft.core.BlockPos s = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level.getSharedSpawnPos());
            spot = java.util.Optional.of(Vec3.atBottomCenterOf(s));
        }
        Vec3 at = spot.get();
        p.teleportTo(level, at.x, at.y, at.z, p.getRespawnAngle(), 0f);
        p.fallDistance = 0;
    }

    /** The ring glows: a blood-red outline seen through everything (the outline takes its team's colour). */
    private static void outline(net.minecraft.server.level.ServerLevel sea, net.minecraft.world.entity.item.ItemEntity ring) {
        ring.setGlowingTag(true);
        net.minecraft.world.scores.Scoreboard board = sea.getScoreboard();
        net.minecraft.world.scores.PlayerTeam team = board.getPlayerTeam("mythicweapons.blood_ring");
        if (team == null) {
            team = board.addPlayerTeam("mythicweapons.blood_ring");
            team.setColor(net.minecraft.ChatFormatting.DARK_RED);
        }
        board.addPlayerToTeam(ring.getStringUUID(), team);
    }

    /** Nothing can be built or broken on the Blood Sea or THE HOLY's sea (not even in creative), and no buckets. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (onBloodSea(event.getLevel())) event.setCanceled(true);
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (onBloodSea(event.getLevel())) event.setCanceled(true);
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onBucket(net.minecraftforge.event.entity.player.FillBucketEvent event) {
        if (onBloodSea(event.getLevel())) event.setCanceled(true);
    }

    private static boolean onBloodSea(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.Level l && (l.dimension() == BLOOD_SEA || l.dimension() == HolyRealm.HOLY_SEA);
    }

    private static net.minecraft.world.entity.item.ItemEntity findRing(net.minecraft.server.level.ServerLevel sea) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(RING_AT, RING_AT).inflate(3);
        List<net.minecraft.world.entity.item.ItemEntity> found = sea.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box,
                e -> e.getItem().is(ModItems.BLOOD_RING.get()));
        return found.isEmpty() ? null : found.get(0);
    }

    /** The ring hanging in the air in front of the arrival point: never falls, never despawns, cannot be picked up. */
    private static void spawnRing(net.minecraft.server.level.ServerLevel sea) {
        net.minecraft.world.entity.item.ItemEntity ring = new net.minecraft.world.entity.item.ItemEntity(sea, RING_AT.x, RING_AT.y, RING_AT.z,
                new net.minecraft.world.item.ItemStack(ModItems.BLOOD_RING.get()), 0, 0, 0);
        ring.setNoGravity(true);
        ring.setNeverPickUp();
        ring.setUnlimitedLifetime();
        ring.setInvulnerable(true);
        sea.addFreshEntity(ring);
        outline(sea, ring);
    }

    /** Red dust slowly circling the ring. */
    private static void glow(net.minecraft.server.level.ServerLevel sea, net.minecraft.world.entity.item.ItemEntity ring) {
        double t = sea.getGameTime() * 0.15;
        for (int i = 0; i < 3; i++) {
            double a = t + i * Math.PI * 2 / 3;
            sea.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.7f, 0f, 0.05f), 1.2f),
                    ring.getX() + Math.cos(a) * 0.6, ring.getY() + 0.3 + Math.sin(t * 0.7 + i) * 0.2, ring.getZ() + Math.sin(a) * 0.6,
                    1, 0, 0, 0, 0);
        }
    }

    /** Runs only if the player is still online (works across relogging). */
    static void withPlayer(MinecraftServer server, UUID id, java.util.function.Consumer<ServerPlayer> action) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) action.accept(p);
    }

    private static void whisper(ServerPlayer p, int line) {
        RandomSource r = p.getRandom();
        // from one side, close to the ear
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + (r.nextBoolean() ? 90 : -90)).scale(1.5);
        sound(p, SoundEvents.AMBIENT_CAVE.value(), 0.6f, 1.6f + r.nextFloat() * 0.3f, side);
        sound(p, SoundEvents.SOUL_ESCAPE, 0.9f, 0.6f + r.nextFloat() * 0.2f, side);
        if (r.nextInt(3) == 0) sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7f, 0.8f + r.nextFloat() * 0.2f, Vec3.directionFromRotation(0, r.nextFloat() * 360).scale(40));
        Component text = Component.translatable("event.mythicweapons.blood_ring.whisper." + line)
                .withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true));
        // scattered all over the screen (client/WhisperOverlay), and in chat to reread
        com.mythicweapons.network.ModNetwork.sendWhisper(p, line, LINES);
        p.sendSystemMessage(text);
    }

    /** Thunderstorm on this player's client only; off = back to the world's real weather. */
    private static void storm(ServerPlayer p, boolean on) {
        net.minecraft.server.level.ServerLevel level = p.serverLevel();
        if (on) {
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 1));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 1));
            sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1f, 0.7f, Vec3.directionFromRotation(0, p.getYRot() + 180).scale(30));
        } else {
            if (!level.isRaining()) p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.STOP_RAINING, 0));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.getRainLevel(1)));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.getThunderLevel(1)));
        }
    }

    /** A sound only this player hears, at an offset from their head. */
    static void sound(ServerPlayer p, SoundEvent event, float volume, float pitch, Vec3 offset) {
        Vec3 at = p.getEyePosition().add(offset);
        p.connection.send(new ClientboundSoundPacket(Holder.direct(event), SoundSource.AMBIENT,
                at.x, at.y, at.z, volume, pitch, p.getRandom().nextLong()));
    }
}
