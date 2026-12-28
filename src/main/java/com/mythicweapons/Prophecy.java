package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The prophecy, /mythicweapons run event:prophecy x y z [player]: nothing happens until that player next goes to bed.
 * Then they cannot fall asleep, toss and turn, their eyes close at last (client/DreamScene) and they stand in THE HOLY's world (HolyRealm). He tells them about the
 * Pantheon; they wake up where they were and see its coordinates for 20 seconds (client/PantheonHud), nowhere else.
 * Player NBT mythicweapons.prophecy (X, Y, Z, Waiting = for the bed, Awake = the coordinates are showing) is kept until
 * those seconds are over: leaving the game in the middle does not lose it, it waits for the next sleep again.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class Prophecy {
    /** The scene's length until the eyes close for good, as in client/DreamScene.SLEEP. */
    public static final int SLEEP_TICKS = 320;
    /** How long the coordinates stay. */
    public static final int SHOWN_TICKS = 20 * 20;
    private static final String KEY = "mythicweapons.prophecy";
    /** His words: {line, ticks}, lang holy.mythicweapons.line.N. */
    static final int[][] SPEECH = {{13, 85}, {14, 90}, {15, 95}, {16, 75}, {17, 115}, {18, 65}};

    /** Who is in the falling-asleep scene, and which one (leaving the game ends it). */
    private static final Map<UUID, Integer> SLEEPING = new HashMap<>();
    private static int scenes;

    /** It waits for their next sleep (new coordinates replace the old ones); false if they are dreaming right now. */
    public static boolean start(ServerPlayer p, BlockPos pantheon) {
        if (dreaming(p) || p.level().dimension() == HolyRealm.HOLY_SEA) return false;
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", pantheon.getX());
        tag.putInt("Y", pantheon.getY());
        tag.putInt("Z", pantheon.getZ());
        tag.putBoolean("Waiting", true);
        p.getPersistentData().put(KEY, tag);
        return true;
    }

    /** In bed (so it is night and no monsters are near) with a prophecy waiting: it begins. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || !p.isSleeping()) return;
        if (p.getPersistentData().getCompound(KEY).getBoolean("Waiting") && !HolyRealm.busy(p)) fallAsleep(p);
    }

    /** In the prophecy, not awake yet. */
    static boolean dreaming(Player p) {
        CompoundTag all = p.getPersistentData();
        return all.contains(KEY) && !all.getCompound(KEY).getBoolean("Awake") && !all.getCompound(KEY).getBoolean("Waiting");
    }

    private static void fallAsleep(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        int scene = ++scenes;
        SLEEPING.put(id, scene);
        p.getPersistentData().getCompound(KEY).remove("Waiting");
        // out of the game's own sleep (it would skip the night under the scene), but still lying on the bed
        BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
        BlockState state = p.level().getBlockState(bed);
        p.stopSleepInBed(true, true);
        p.setForcedPose(Pose.SLEEPING);
        if (state.getBlock() instanceof BedBlock) {
            p.connection.teleport(bed.getX() + 0.5, bed.getY() + 0.5625, bed.getZ() + 0.5, state.getValue(BedBlock.FACING).getOpposite().toYRot(), 0);
        }
        ModNetwork.sendWhisper(p, -15, 1);
        ModNetwork.sendWhisper(p, 0, SLEEP_TICKS + 40); // no chat
        // the heart, faster and faster; at the end something else
        for (int t : new int[] {40, 85, 125, 160, 190, 215, 236, 254, 270, 284}) sound(server, id, scene, t, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.7f);
        for (int t : new int[] {116, 184}) sound(server, id, scene, t, SoundEvents.WOOL_STEP, 1f, 0.6f); // turning over
        sound(server, id, scene, 204, SoundEvents.BELL_RESONATE, 0.5f, 0.8f);
        sound(server, id, scene, 290, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.5f);
        Fx.later(SLEEP_TICKS, () -> sleeper(server, id, scene, pl -> {
            SLEEPING.remove(id);
            HolyRealm.enter(pl);
        }));
    }

    private static void sound(MinecraftServer server, UUID id, int scene, int at, SoundEvent sound, float volume, float pitch) {
        Fx.later(at, () -> sleeper(server, id, scene, pl -> BloodRingEvent.sound(pl, sound, volume, pitch, Vec3.ZERO)));
    }

    private static void sleeper(MinecraftServer server, UUID id, int scene, Consumer<ServerPlayer> action) {
        if (Integer.valueOf(scene).equals(SLEEPING.get(id))) BloodRingEvent.withPlayer(server, id, action);
    }

    /** Back from THE HOLY: they open their eyes, and then the coordinates show. */
    static void wake(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        p.getPersistentData().getCompound(KEY).putBoolean("Awake", true);
        morning(p.serverLevel());
        p.setForcedPose(Pose.SLEEPING);
        ModNetwork.sendWhisper(p, -15, 2);
        ModNetwork.sendWhisper(p, 0, 0);
        show(p);
        Fx.later(100, () -> BloodRingEvent.withPlayer(server, id, pl -> pl.setForcedPose(null)));
    }

    /** They have slept: if nobody else is in that world, the night is over, as after any sleep. */
    private static void morning(ServerLevel level) {
        if (level.isDay() || !level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                || level.players().stream().filter(o -> !o.isSpectator()).count() > 1) return;
        long time = level.getDayTime();
        level.setDayTime(time + 24000 - time % 24000);
    }

    /** The coordinates; the client waits with them until the eyes are open. */
    private static void show(ServerPlayer p) {
        CompoundTag tag = p.getPersistentData().getCompound(KEY);
        ModNetwork.sendPantheon(p, new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z")), SHOWN_TICKS);
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        Fx.later(SHOWN_TICKS + 160, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            if (pl.getPersistentData().getCompound(KEY).getBoolean("Awake")) pl.getPersistentData().remove(KEY);
        }));
    }

    /** Left the game (or died) in the middle: it waits for the next sleep again, or the coordinates show again. */
    private static void resume(ServerPlayer p) {
        if (p.level().dimension() == HolyRealm.HOLY_SEA) return; // there: he speaks when they come close
        if (dreaming(p)) p.getPersistentData().getCompound(KEY).putBoolean("Waiting", true);
        if (!p.getPersistentData().getCompound(KEY).getBoolean("Awake")) return;
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        Fx.later(40, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            if (pl.getPersistentData().contains(KEY)) show(pl);
        }));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) resume(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !event.isEndConquered()) resume(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SLEEPING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (event.isWasDeath()) SLEEPING.remove(event.getEntity().getUUID());
        if (old.contains(KEY)) event.getEntity().getPersistentData().put(KEY, old.getCompound(KEY).copy());
    }

    /** Nothing can hurt the one who dreams: they cannot move or see. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && dreaming(p) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    private Prophecy() {}
}
