package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Where the False God's vessel wakes up after dying (Vessel): the edge of the world. The Blood Sea is finite, like the
 * End: WORLD_RADIUS from 0 0 it ends (EdgeFlatSource generates nothing past it) and all the blood pours over that edge,
 * a wall of falling blood down into the dark (the dimension goes down to y -64, so the falls are long). The falls
 * settle by themselves: blood spreads one block only (ModFluids). Due east, right on the edge, the False God sits on
 * the blood, legs over the drop, looking at the moon. Talk to him (right click): back to the spawn point, or stay and
 * look ({@code /falsegod home|stay}, from the clickable chat).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class GodFalls {
    /** The Blood Sea ends this far from 0 0 (blocks): a column is there while x² + z² < WORLD_RADIUS². */
    public static final int WORLD_RADIUS = 4000;
    private static final int SEA = 3;
    /** x of the last column before the edge, due east. */
    private static final int EDGE = WORLD_RADIUS - 1;
    /** On the blood, on the very edge, legs over it. */
    static final Vec3 SEAT = new Vec3(EDGE + 0.85, BloodRingEvent.SURFACE, 0.5);
    /** A few steps from him, beside, looking out over the edge. */
    private static final Vec3 ARRIVAL = new Vec3(EDGE - 3.5, BloodRingEvent.SURFACE + 0.05, 3.5);
    private static final int TALK_COOLDOWN = 15 * 20;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final Map<UUID, Long> TALKED = new HashMap<>();

    private GodFalls() {}

    /** The vessel died: wakes up here (after the respawn screen), in darkness first. */
    public static void sendThere(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel sea = server.getLevel(BloodRingEvent.BLOOD_SEA);
        if (sea == null) return;
        UUID id = p.getUUID();
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false, false));
        BloodRingEvent.sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.4f, Vec3.ZERO);
        Fx.later(30, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            BlockPos below = BlockPos.containing(ARRIVAL).below();
            sea.getChunkAt(below); // generated now, before arriving
            if (sea.getBlockState(below).isAir()) {
                // a chunk from before the edge of the world: something to stand on
                LOGGER.warn("Edge of the world: no blood under {} ({}), putting it there", below, sea.getChunkSource().getGenerator().getClass().getSimpleName());
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    for (int y = 0; y < 3; y++) sea.setBlockAndUpdate(new BlockPos(below.getX() + dx, y, below.getZ() + dz), net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState());
                    sea.setBlockAndUpdate(new BlockPos(below.getX() + dx, SEA, below.getZ() + dz), ModFluids.BLOOD_BLOCK.get().defaultBlockState());
                }
            }
            pl.teleportTo(sea, ARRIVAL.x, ARRIVAL.y, ARRIVAL.z, -70f, 10f); // towards him and over the edge
            pl.fallDistance = 0;
            LOGGER.info("Edge of the world: {} arrived at {} in {}", pl.getGameProfile().getName(), pl.position(), pl.level().dimension().location());
            god(sea);
            BloodRingEvent.sound(pl, SoundEvents.SOUL_ESCAPE, 1f, 0.3f, Vec3.ZERO);
        }));
    }

    /** Fallen off the edge in creative (the void does not take them): back on the blood beside him. */
    @SubscribeEvent
    public static void onPlayerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        if (p.level().dimension() != BloodRingEvent.BLOOD_SEA || p.getY() > -200 || !p.isCreative()) return;
        p.teleportTo(p.serverLevel(), ARRIVAL.x, ARRIVAL.y, ARRIVAL.z, -70f, 10f);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    // ---- talking ------------------------------------------------------------------------------------------------------

    /** Right click on him: three lines, then the choice in chat. */
    public static void talk(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        Long last = TALKED.get(p.getUUID());
        if (last != null && now - last < TALK_COOLDOWN) return;
        TALKED.put(p.getUUID(), now);
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        int[] lines = {57, 58, 59};
        for (int i = 0; i < lines.length; i++) {
            int line = lines[i];
            Fx.later(i * 70, () -> BloodRingEvent.withPlayer(server, id, pl -> {
                ModNetwork.sendWhisper(pl, -7, line);
                BloodRingEvent.sound(pl, SoundEvents.WARDEN_ROAR, 0.2f, 0.5f, Vec3.ZERO);
            }));
        }
        Fx.later(lines.length * 70, () -> BloodRingEvent.withPlayer(server, id, GodFalls::offer));
    }

    private static void offer(ServerPlayer p) {
        Component home = Component.translatable("falls.mythicweapons.home").withStyle(s -> s.withColor(0xE04040).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/falsegod home"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("falls.mythicweapons.home.hover"))));
        Component stay = Component.translatable("falls.mythicweapons.stay").withStyle(s -> s.withColor(0xB0A0A0).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/falsegod stay"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("falls.mythicweapons.stay.hover"))));
        p.sendSystemMessage(Component.literal("   ").append(home).append(Component.literal("     ")).append(stay));
    }

    private static boolean here(ServerPlayer p) {
        return p.level().dimension() == BloodRingEvent.BLOOD_SEA && p.position().distanceToSqr(SEAT) < 64 * 64;
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("falsegod")
                .then(Commands.literal("home").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!here(p)) return 0;
                    ModNetwork.sendWhisper(p, -7, 60);
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false, false));
                    BloodRingEvent.sound(p, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.4f, Vec3.ZERO);
                    UUID id = p.getUUID();
                    MinecraftServer server = p.getServer();
                    Fx.later(40, () -> BloodRingEvent.withPlayer(server, id, pl -> {
                        if (here(pl)) BloodRingEvent.sendHome(pl);
                    }));
                    return 1;
                }))
                .then(Commands.literal("stay").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!here(p)) return 0;
                    ModNetwork.sendWhisper(p, -7, 61);
                    return 1;
                })));
    }

    // ---- the god on the edge ------------------------------------------------------------------------------------------

    private static void god(ServerLevel sea) {
        var found = sea.getEntitiesOfClass(FalseGodEntity.class, new AABB(SEAT, SEAT).inflate(6));
        if (!found.isEmpty()) return;
        FalseGodEntity god = ModEntities.FALSE_GOD.get().create(sea);
        if (god == null) return;
        god.setSitting(true);
        god.moveTo(SEAT.x, SEAT.y, SEAT.z, -90f, 0f); // facing east: the falls, the void and the moon
        sea.addFreshEntity(god);
    }

    /**
     * A Blood Sea chunk on the edge of the world (EdgeFlatSource cut it): the blood at the edge is woken so it pours
     * over. Cheap: a few scheduled ticks; once poured, nothing more happens.
     */
    @SubscribeEvent
    public static void onChunkLoad(net.minecraftforge.event.level.ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel sea) || sea.dimension() != BloodRingEvent.BLOOD_SEA) return;
        net.minecraft.world.level.ChunkPos cp = event.getChunk().getPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        long fx = Math.max(Math.abs((long) x0), Math.abs((long) x0 + 15)), fz = Math.max(Math.abs((long) z0), Math.abs((long) z0 + 15));
        if (EdgeFlatSource.inside(fx + 1, fz + 1)) return; // far inside
        java.util.List<BlockPos> shore = new java.util.ArrayList<>();
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                if (!EdgeFlatSource.inside(x, z)) continue;
                if (!EdgeFlatSource.inside(x + 1, z) || !EdgeFlatSource.inside(x - 1, z)
                        || !EdgeFlatSource.inside(x, z + 1) || !EdgeFlatSource.inside(x, z - 1)) {
                    shore.add(new BlockPos(x, SEA, z));
                    // and the blood already over the edge (stuck there before 1.4.9, when running blood stopped itself)
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (!EdgeFlatSource.inside(x + d[0], z + d[1])) shore.add(new BlockPos(x + d[0], SEA, z + d[1]));
                    }
                }
            }
        }
        if (shore.isEmpty()) return;
        // Not now: this runs inside chunk loading, and reading the world here waits for that very chunk (froze the game).
        synchronized (PENDING_SHORE) { PENDING_SHORE.addAll(shore); }
    }

    private static final java.util.List<BlockPos> PENDING_SHORE = new java.util.ArrayList<>();
    /** When a queued shore block was first found in a chunk not yet fully loaded (server thread only). */
    private static final Map<BlockPos, Long> SHORE_SINCE = new HashMap<>();

    /** After the tick, when the chunks are done: wake the queued shore blood (only in chunks already fully loaded). */
    @SubscribeEvent
    public static void onLevelTick(net.minecraftforge.event.TickEvent.LevelTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || !(event.level instanceof ServerLevel sea)
                || sea.dimension() != BloodRingEvent.BLOOD_SEA) return;
        java.util.List<BlockPos> todo;
        synchronized (PENDING_SHORE) {
            if (PENDING_SHORE.isEmpty()) return;
            todo = new java.util.ArrayList<>(PENDING_SHORE);
            PENDING_SHORE.clear();
        }
        long now = sea.getGameTime();
        java.util.List<BlockPos> later = new java.util.ArrayList<>();
        for (BlockPos at : todo) {
            var chunk = sea.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            if (chunk == null) {
                // not fully loaded yet: try again on a later tick, for up to 10 s
                long since = SHORE_SINCE.computeIfAbsent(at, k -> now);
                if (now - since < 200) later.add(at); else SHORE_SINCE.remove(at);
                continue;
            }
            SHORE_SINCE.remove(at);
            var fluid = chunk.getFluidState(at).getType();
            if (fluid.isSame(ModFluids.BLOOD.get())) sea.scheduleTick(at, fluid, 1 + (at.getZ() & 7));
        }
        if (!later.isEmpty()) synchronized (PENDING_SHORE) { PENDING_SHORE.addAll(later); }
    }

    /** For the client checks: far from the ring's place (0, 0), so not its rules (camera, whispers). */
    public static boolean nearRing(double x, double z) {
        return x * x + z * z < 400 * 400;
    }
}
