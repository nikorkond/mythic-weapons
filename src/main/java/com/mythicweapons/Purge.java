package com.mythicweapons;

import com.mythicweapons.item.BloodRingItem;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Purge, the Blood Ring's upgrade (I -> II). The wearer, with all 10 blood charges, kills a player with bare hands:
 * a blood moon rises at once (night of a full moon, red fog and blood rain for everyone in the overworld, no sleeping)
 * and the wearer is marked (glows) and gets the victim's head. Before dawn they must build the altar of bodies and
 * blood (8 Sacrificial Bones around a Blood Heart) and set the victim's head on it, with 10 blood again:
 * the ring goes up to tier II and the moon sets. Dawn first, or logging out: the blood is lost. Killed meanwhile: the
 * killer gets a Blood Vial with all the wearer's blood.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class Purge {
    /** The Purge in progress (one at a time), or null. Not kept over a server restart. */
    private static UUID wearer, victim;
    private static String victimName = "";
    /**
     * Not a Purge but the blood moon that wakes a rebuilt altar (startTrial): its heart, and the mobs killed so far.
     * The same blood moon, the same rules (dawn, fleeing, being killed), only the task differs.
     */
    private static BlockPos trialAltar;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> trialDim;
    private static int trialKills, trialGoal = 20;
    /** The trial is the Blood Candle's (BloodAltar.upgrade): it raises a working altar to tier II. */
    private static boolean trialUpgrade;
    public static final int TRIAL_KILLS = 20;

    private Purge() {}

    public static boolean active() {
        return wearer != null;
    }

    /** The blood moon is a trial (waking an altar), not a Purge. */
    public static boolean isTrial() {
        return trialAltar != null;
    }

    public static boolean isWearer(Player p) {
        return wearer != null && wearer.equals(p.getUUID());
    }

    // ---- start -------------------------------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH) // before the kill adds a charge: the 10 must be there already
    public static void onPlayerKilled(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer dead) || !(event.getSource().getEntity() instanceof ServerPlayer killer)) return;
        if (killer == dead) return;
        if (active()) {
            if (isWearer(dead)) wearerDied(dead, killer);
            return;
        }
        if (event.getSource().getDirectEntity() != killer || !killer.getMainHandItem().isEmpty()) return; // bare hands only
        if (!BloodRingEvent.wearsRing(killer) || BloodRingItem.tier(BloodRingEvent.ringStack(killer)) >= 2) return;
        if (BloodRingPower.charges(killer) < BloodRingPower.MAX_CHARGES) return;
        start(killer, dead);
    }

    /** /mythicweapons run event:purge: needs the ring worn (tier I) and no Purge on; tops the blood up to 10. */
    public static boolean startByCommand(ServerPlayer w, ServerPlayer dead) {
        if (active() || !BloodRingEvent.wearsRing(w) || BloodRingItem.tier(BloodRingEvent.ringStack(w)) >= 2) return false;
        BloodRingPower.setCharges(w, BloodRingPower.MAX_CHARGES);
        start(w, dead);
        return true;
    }

    private static void start(ServerPlayer w, ServerPlayer dead) {
        MinecraftServer server = w.getServer();
        wearer = w.getUUID();
        victim = dead.getUUID();
        victimName = dead.getGameProfile().getName();
        // night of a full moon (the next day that is a multiple of 8), right at dusk
        ServerLevel overworld = server.overworld();
        long day = overworld.getDayTime() / 24000L;
        long fullMoonDay = (day + 7) / 8 * 8;
        overworld.setDayTime(fullMoonDay * 24000L + 13000L);
        // the victim's head, for the altar
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.getOrCreateTag().put("SkullOwner", NbtUtils.writeGameProfile(new CompoundTag(), dead.getGameProfile()));
        if (!w.getInventory().add(head)) w.drop(head, false);
        w.setGlowingTag(true);
        broadcastState(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            title(p, Component.translatable("purge.mythicweapons.start.title"),
                    Component.translatable("purge.mythicweapons.start.subtitle", w.getDisplayName()));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.7f, 0.6f);
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1f, 0.6f);
        }
        w.sendSystemMessage(Component.translatable("purge.mythicweapons.task", victimName).withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)));
    }

    // ---- during ------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !active() || !(event.level instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        long time = level.getDayTime() % 24000L;
        if (time >= 23000L || time < 12500L) { fail(level.getServer(), "purge.mythicweapons.dawn"); return; }
        ServerPlayer w = level.getServer().getPlayerList().getPlayer(wearer);
        if (w != null && !w.hasGlowingTag()) w.setGlowingTag(true);
        if (isTrial() && level.getGameTime() % 20 == 0) {
            ServerLevel there = level.getServer().getLevel(trialDim);
            if (there == null || (there.isLoaded(trialAltar) && !BloodAltar.whole(there, trialAltar))) fail(level.getServer(), "purge.mythicweapons.trial_broken");
        }
    }

    /** No sleeping through the blood moon. */
    @SubscribeEvent
    public static void onSleepCheck(SleepingTimeCheckEvent event) {
        if (active() || BloodMoon.up(event.getEntity().level().getServer() != null ? event.getEntity().level().getServer().overworld() : event.getEntity().level())) event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent event) {
        if (active()) event.setResult(Player.BedSleepingProblem.NOT_POSSIBLE_NOW);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (active() && isWearer(event.getEntity()) && event.getEntity() instanceof ServerPlayer w) {
            BloodRingPower.setCharges(w, 0);
            fail(w.getServer(), "purge.mythicweapons.fled");
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) com.mythicweapons.network.ModNetwork.sendWhisper(p, -6, active() ? 1 : 0);
    }

    // ---- the altar ---------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!event.getPlacedBlock().is(Blocks.PLAYER_HEAD) || !(event.getEntity() instanceof ServerPlayer w) || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos headPos = event.getPos();
        if (!active()) {
            // a rebuilt altar, a head set on it by someone past the Purge: its blood moon
            BlockPos core = headPos.below();
            if (altarAt(level, core) && BloodAltar.working(level, core) == null && pastThePurge(w)) startTrial(w, level, core);
            return;
        }
        if (!isWearer(w) || isTrial()) return;
        if (!(level.getBlockEntity(headPos) instanceof SkullBlockEntity skull) || skull.getOwnerProfile() == null
                || !victim.equals(skull.getOwnerProfile().getId())) return;
        BlockPos core = headPos.below();
        if (!altarAt(level, core)) {
            w.displayClientMessage(Component.translatable("purge.mythicweapons.altar_wrong").withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return;
        }
        if (BloodRingPower.charges(w) < BloodRingPower.MAX_CHARGES) {
            w.displayClientMessage(Component.translatable("purge.mythicweapons.altar_blood").withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return;
        }
        ritual(w, level, headPos);
    }

    /** 3x3: a Blood Heart in the middle, 8 Sacrificial Bones around it (both only drop from mobs). */
    private static boolean altarAt(ServerLevel level, BlockPos core) {
        if (!level.getBlockState(core).is(RitualBlocks.BLOOD_HEART.get())) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !level.getBlockState(core.offset(dx, 0, dz)).is(RitualBlocks.SACRIFICIAL_BONE.get())) return false;
            }
        }
        return true;
    }

    private static void ritual(ServerPlayer w, ServerLevel level, BlockPos headPos) {
        MinecraftServer server = w.getServer();
        // the altar stays, the head on it, and from now on it brews blood potions (BloodAltar)
        BloodAltar.wake(level, headPos.below());
        BloodRingPower.setCharges(w, 0);
        ItemStack ring = BloodRingEvent.ringStack(w);
        if (!ring.isEmpty()) BloodRingItem.setTier(ring, 2);
        RingHints.tierTwo(w);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(headPos.getX() + 0.5, headPos.getY(), headPos.getZ() + 0.5);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.7f, 0f, 0.05f), 2f),
                headPos.getX() + 0.5, headPos.getY() + 1, headPos.getZ() + 0.5, 150, 0.6, 2.5, 0.6, 0);
        level.playSound(null, headPos, SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1f, 0.5f);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            title(p, Component.translatable("purge.mythicweapons.done.title"),
                    Component.translatable("purge.mythicweapons.done.subtitle", w.getDisplayName()));
        }
        end(server);
        // the moon sets: morning
        ServerLevel overworld = server.overworld();
        overworld.setDayTime((overworld.getDayTime() / 24000L + 1) * 24000L);
    }

    // ---- the trial: waking a rebuilt altar ---------------------------------------------------------------------

    /** Ring tier II or more, or the vessel: they have been through the Purge. */
    private static boolean pastThePurge(ServerPlayer p) {
        return Vessel.is(p) || (BloodRingEvent.wearsRing(p) && BloodRingItem.tier(BloodRingEvent.ringStack(p)) >= 2);
    }

    /** The Blood Candle on a working altar: a blood moon, BloodAltar.UPGRADE_KILLS mobs, then the altar is tier II. */
    public static void startUpgrade(ServerPlayer w, ServerLevel level, BlockPos core) {
        startTrial(w, level, core, BloodAltar.UPGRADE_KILLS, true);
    }

    private static void startTrial(ServerPlayer w, ServerLevel level, BlockPos core) {
        startTrial(w, level, core, TRIAL_KILLS, false);
    }

    /** The altar is whole again and has a head on it: a blood moon, and goal mobs to kill before dawn. */
    private static void startTrial(ServerPlayer w, ServerLevel level, BlockPos core, int goal, boolean upgrade) {
        MinecraftServer server = w.getServer();
        wearer = w.getUUID();
        victim = null;
        trialAltar = core.immutable();
        trialDim = level.dimension();
        trialKills = 0;
        trialGoal = goal;
        trialUpgrade = upgrade;
        String sub = upgrade ? "purge.mythicweapons.upgrade.subtitle" : "purge.mythicweapons.trial.subtitle";
        ServerLevel overworld = server.overworld();
        long day = overworld.getDayTime() / 24000L;
        overworld.setDayTime(((day + 7) / 8 * 8) * 24000L + 13000L);
        w.setGlowingTag(true);
        broadcastState(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            title(p, Component.translatable("purge.mythicweapons.trial.title"),
                    Component.translatable(sub, w.getDisplayName()));
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1f, 0.6f);
        }
        w.sendSystemMessage(Component.translatable(upgrade ? "purge.mythicweapons.upgrade.task" : "purge.mythicweapons.trial.task", goal).withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)));
    }

    @SubscribeEvent
    public static void onTrialKill(LivingDeathEvent event) {
        if (!isTrial() || event.getEntity() instanceof Player || !(event.getSource().getEntity() instanceof ServerPlayer w) || !isWearer(w)) return;
        trialKills++;
        w.displayClientMessage(Component.translatable("purge.mythicweapons.trial.count", trialKills, trialGoal)
                .withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED)), true);
        if (trialKills < trialGoal) return;
        ServerLevel level = w.getServer().overworld();
        BlockPos core = trialAltar;
        ServerLevel at = w.getServer().getLevel(trialDim);
        if (at == null || !BloodAltar.whole(at, core)) { fail(w.getServer(), "purge.mythicweapons.trial_broken"); return; }
        boolean upgrade = trialUpgrade;
        if (upgrade) BloodAltar.raise(at, core);
        else BloodAltar.wake(at, core);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(at);
        if (bolt != null) {
            bolt.moveTo(core.getX() + 0.5, core.getY() + 1, core.getZ() + 0.5);
            bolt.setVisualOnly(true);
            at.addFreshEntity(bolt);
        }
        at.playSound(null, core, SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1f, 0.6f);
        for (ServerPlayer p : w.getServer().getPlayerList().getPlayers()) {
            title(p, Component.translatable(upgrade ? "purge.mythicweapons.upgrade_done.title" : "purge.mythicweapons.trial_done.title"),
                    Component.translatable(upgrade ? "purge.mythicweapons.upgrade_done.subtitle" : "purge.mythicweapons.trial_done.subtitle", w.getDisplayName()));
        }
        end(w.getServer());
        level.setDayTime((level.getDayTime() / 24000L + 1) * 24000L);
    }

    // ---- the end -----------------------------------------------------------------------------------------------

    private static void wearerDied(ServerPlayer w, ServerPlayer killer) {
        if (isTrial()) {
            // the trial: they drop a vial with one sip of their blood
            w.spawnAtLocation(com.mythicweapons.item.BloodVialItem.filled(1));
            fail(w.getServer(), "purge.mythicweapons.trial_slain");
            return;
        }
        ItemStack vial = com.mythicweapons.item.BloodVialItem.filled();
        if (!killer.getInventory().add(vial)) killer.drop(vial, false);
        BloodRingPower.setCharges(w, 0);
        MinecraftServer server = w.getServer();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            title(p, Component.translatable("purge.mythicweapons.slain.title"),
                    Component.translatable("purge.mythicweapons.slain.subtitle", w.getDisplayName(), killer.getDisplayName()));
        }
        end(server);
    }

    private static void fail(MinecraftServer server, String key) {
        ServerPlayer w = server.getPlayerList().getPlayer(wearer);
        if (w != null) BloodRingPower.setCharges(w, 0);
        Component who = w != null ? w.getDisplayName() : Component.literal("?");
        server.getPlayerList().broadcastSystemMessage(Component.translatable(key, who).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), false);
        end(server);
    }

    private static void end(MinecraftServer server) {
        ServerPlayer w = server.getPlayerList().getPlayer(wearer);
        if (w != null) w.setGlowingTag(false);
        wearer = null;
        victim = null;
        trialAltar = null;
        trialKills = 0;
        trialUpgrade = false;
        broadcastState(server);
    }

    private static void broadcastState(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) com.mythicweapons.network.ModNetwork.sendWhisper(p, -6, active() ? 1 : 0);
    }

    private static void title(ServerPlayer p, Component title, Component subtitle) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 80, 30));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle.copy().withStyle(ChatFormatting.RED)));
        p.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withBold(true))));
    }
}
