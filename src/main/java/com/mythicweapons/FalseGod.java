package com.mythicweapons;

import com.mythicweapons.item.BloodRingItem;
import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The way to tier III, part two: after the tenth different death (BloodRingPower.onWearerDeath sets NBT GodCalled on
 * the ring) the wearer wakes up on the Blood Sea in front of the False God. "Come to me" until they walk up to him;
 * then they cannot move or look away while he laughs at them, boasts and tells the story of the ring.
 * Each visit ends with an order (ring NBT GodQuest), and when it is done they die and he calls them again:
 * 1. revenge: kill the player who last killed you (NBT Nemesis/NemesisName; none yet: the next one who does);
 * 2. offerings: kill 50 different kinds of creature (NBT Offerings);
 * 3. vessel: die 50 times (NBT VesselDeaths). Then he calls them one last time (visit 4): after it the ring breaks,
 *    "Something got out." when they are back home, and the first heart on the left is his for good (player NBT
 *    mythicweapons.escaped; client/CorruptedHeart).
 * NBT GodVisits counts the finished visits, so the next visit is speech GodVisits + 1.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class FalseGod {
    public static final String KEY_CALLED = "GodCalled", KEY_VISITS = "GodVisits", KEY_QUEST = "GodQuest",
            KEY_NEMESIS = "Nemesis", KEY_NEMESIS_NAME = "NemesisName", KEY_TARGET = "RevengeOn", KEY_TARGET_NAME = "RevengeOnName",
            KEY_OFFERINGS = "Offerings", KEY_VESSEL = "VesselDeaths";
    public static final int QUEST_REVENGE = 1, QUEST_OFFERINGS = 2, QUEST_VESSEL = 3, QUEST_DONE = 4;
    public static final int OFFERINGS = 50, VESSEL_DEATHS = 50;
    /** Where he floats: ahead of the arrival point, facing it (west). */
    static final Vec3 GOD_AT = new Vec3(8.5, BloodRingEvent.SURFACE, 0.5);
    private static final double REACH = 5.5;
    private static final int COME_EVERY = 120;

    /**
     * His lines, lang falsegod.mythicweapons.line.N (1 = "Come to me"), each with how long it stays (ticks) and whether
     * he laughs with it.
     */
    private static final int[][][] SPEECHES = {
            // {line, ticks, laugh}; visit 1: mockery, boasting, the ring, revenge
            {{2, 70, 0}, {3, 80, 0}, {4, 70, 1}, {5, 70, 0}, {6, 80, 0}, {7, 90, 0}, {8, 60, 1},
                    {9, 80, 0}, {10, 90, 0}, {11, 80, 0},
                    {12, 90, 0}, {13, 90, 0}, {14, 80, 0}, {15, 100, 0}, {16, 90, 0},
                    {17, 80, 0}, {18, 80, 0}, {19, 100, 0}, {20, 100, 1}},
            // visit 2: offerings
            {{21, 90, 1}, {22, 80, 0}, {23, 70, 0}, {24, 100, 0}, {25, 80, 0}, {26, 100, 0}},
            // visit 3: the vessel
            {{27, 90, 0}, {28, 70, 1}, {29, 90, 0}, {30, 70, 0}, {31, 90, 0}, {32, 110, 0}, {33, 80, 1}},
            // visit 4: the vessel is ready, he gets out
            {{34, 90, 0}, {35, 90, 0}, {36, 90, 0}, {37, 70, 0}, {38, 80, 0}, {39, 90, 1}, {40, 100, 0}}};

    private enum Stage { COMING, LISTENING }

    private static final Map<UUID, Stage> VISITORS = new HashMap<>();

    /** After the tenth death: on respawn, a heartbeat, darkness and the Blood Sea. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        // the vessel goes to the edge of the world instead (Vessel, GodFalls)
        if (event.getEntity() instanceof ServerPlayer p && called(p) && !escaped(p)) summon(p, 40);
    }

    /** Left in the middle of it (logged out on the Blood Sea): it starts again. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && called(p) && p.level().dimension() == BloodRingEvent.BLOOD_SEA) summon(p, 20);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VISITORS.remove(event.getEntity().getUUID());
    }

    private static boolean called(ServerPlayer p) {
        ItemStack ring = BloodRingEvent.ringStack(p);
        return !ring.isEmpty() && BloodRingItem.tier(ring) == 2 && ring.hasTag() && ring.getTag().getBoolean(KEY_CALLED)
                && ring.getTag().getInt(KEY_VISITS) < SPEECHES.length;
    }

    private static void summon(ServerPlayer p, int delay) {
        MinecraftServer server = p.getServer();
        ServerLevel sea = server.getLevel(BloodRingEvent.BLOOD_SEA);
        if (sea == null || VISITORS.containsKey(p.getUUID())) return;
        UUID id = p.getUUID();
        VISITORS.put(id, Stage.COMING);
        Fx.later(delay, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            BloodRingEvent.sound(pl, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.4f, Vec3.ZERO);
            pl.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
        }));
        Fx.later(delay + 40, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            Vec3 at = BloodRingEvent.ARRIVAL;
            pl.teleportTo(sea, at.x, at.y, at.z, BloodRingEvent.ARRIVAL_YAW, -15f);
            pl.fallDistance = 0;
            god(sea);
            BloodRingEvent.sound(pl, SoundEvents.SOUL_ESCAPE, 1f, 0.3f, Vec3.ZERO);
            say(pl, 1);
        }));
    }

    /** The False God on the Blood Sea, put there if he is not. */
    private static FalseGodEntity god(ServerLevel sea) {
        var found = sea.getEntitiesOfClass(FalseGodEntity.class, new AABB(GOD_AT, GOD_AT).inflate(8));
        if (!found.isEmpty()) return found.get(0);
        FalseGodEntity god = ModEntities.FALSE_GOD.get().create(sea);
        if (god == null) return null;
        god.moveTo(GOD_AT.x, GOD_AT.y, GOD_AT.z, 90f, 0f); // facing west, the arrival
        sea.addFreshEntity(god);
        return god;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.dimension() != BloodRingEvent.BLOOD_SEA
                || !(event.level instanceof ServerLevel sea)) return;
        long now = sea.getGameTime();
        for (ServerPlayer p : sea.players()) {
            if (VISITORS.get(p.getUUID()) != Stage.COMING) continue;
            double dx = p.getX() - GOD_AT.x, dz = p.getZ() - GOD_AT.z;
            if (dx * dx + dz * dz < REACH * REACH) speak(p);
            else if (now % COME_EVERY == 0) say(p, 1);
        }
        // nobody to talk to: he goes
        if (now % 100 == 0 && sea.players().stream().noneMatch(p -> VISITORS.containsKey(p.getUUID()))) {
            sea.getEntitiesOfClass(FalseGodEntity.class, new AABB(GOD_AT, GOD_AT).inflate(16)).forEach(FalseGodEntity::discard);
        }
    }

    /** Close enough: he talks, they listen without moving, and then they wake up at home. */
    private static void speak(ServerPlayer p) {
        UUID id = p.getUUID();
        VISITORS.put(id, Stage.LISTENING);
        MinecraftServer server = p.getServer();
        ItemStack heard = BloodRingEvent.ringStack(p);
        int visit = heard.isEmpty() ? 1 : Math.min(SPEECHES.length, heard.getOrCreateTag().getInt(KEY_VISITS) + 1);
        int[][] speech = SPEECHES[visit - 1];
        int total = 0;
        for (int[] line : speech) total += line[1];
        int end = total + 60;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, end, 255, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, end, -10, false, false, false)); // below zero: no jumping
        ModNetwork.sendWhisper(p, 0, end); // no chat while he speaks
        int t = 20;
        for (int[] line : speech) {
            int n = line[0];
            boolean laugh = line[2] == 1;
            Fx.later(t, () -> BloodRingEvent.withPlayer(server, id, pl -> {
                say(pl, n);
                if (laugh) laugh(pl);
            }));
            t += line[1];
        }
        Fx.later(t, () -> BloodRingEvent.withPlayer(server, id, pl -> say(pl, 0)));
        Fx.later(end, () -> BloodRingEvent.withPlayer(server, id, pl -> {
            VISITORS.remove(id);
            ItemStack ring = BloodRingEvent.ringStack(pl);
            if (!ring.isEmpty()) order(pl, ring, visit);
            pl.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
            BloodRingEvent.sound(pl, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.4f, Vec3.ZERO);
            ModNetwork.sendWhisper(pl, 0, 0);
            Fx.later(30, () -> BloodRingEvent.withPlayer(server, id, BloodRingEvent::sendHome));
        }));
    }

    /** End of visit N: his order N goes onto the ring, and a reminder into the chat. */
    private static void order(ServerPlayer p, ItemStack ring, int visit) {
        var tag = ring.getOrCreateTag();
        tag.putBoolean(KEY_CALLED, false);
        tag.putInt(KEY_VISITS, visit);
        tag.putInt(KEY_QUEST, visit);
        if (visit == QUEST_REVENGE) {
            if (tag.hasUUID(KEY_NEMESIS)) {
                tag.putUUID(KEY_TARGET, tag.getUUID(KEY_NEMESIS));
                tag.putString(KEY_TARGET_NAME, tag.getString(KEY_NEMESIS_NAME));
                tell(p, "revenge", tag.getString(KEY_NEMESIS_NAME));
            } else tell(p, "revenge_next");
        } else if (visit == QUEST_OFFERINGS) tell(p, "offerings", OFFERINGS);
        else if (visit == QUEST_VESSEL) tell(p, "vessel", VESSEL_DEATHS);
        else {
            tag.putInt(KEY_QUEST, QUEST_DONE);
            escape(p, ring);
        }
    }

    /** Deaths that matter to him: who killed the wearer, revenge, offerings, the vessel. */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.isCanceled()) return;
        var victim = event.getEntity();
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer k && k != victim ? k : null;
        // the wearer died
        if (victim instanceof ServerPlayer p) {
            ItemStack ring = BloodRingEvent.ringStack(p);
            if (!ring.isEmpty() && BloodRingItem.tier(ring) == 2) {
                var tag = ring.getOrCreateTag();
                if (killer != null) {
                    tag.putUUID(KEY_NEMESIS, killer.getUUID());
                    tag.putString(KEY_NEMESIS_NAME, killer.getGameProfile().getName());
                    if (tag.getInt(KEY_QUEST) == QUEST_REVENGE && !tag.hasUUID(KEY_TARGET)) {
                        tag.putUUID(KEY_TARGET, killer.getUUID());
                        tag.putString(KEY_TARGET_NAME, killer.getGameProfile().getName());
                        tell(p, "revenge", killer.getGameProfile().getName());
                    }
                }
                if (tag.getInt(KEY_QUEST) == QUEST_VESSEL) {
                    int n = tag.getInt(KEY_VESSEL) + 1;
                    tag.putInt(KEY_VESSEL, n);
                    if (n >= VESSEL_DEATHS) {
                        tag.putInt(KEY_QUEST, 0);
                        tag.putBoolean(KEY_CALLED, true);
                        tell(p, "vessel_done");
                    } else tell(p, "vessel_count", n, VESSEL_DEATHS);
                }
            }
        }
        // the wearer killed
        if (killer == null) return;
        ItemStack ring = BloodRingEvent.ringStack(killer);
        if (ring.isEmpty() || BloodRingItem.tier(ring) != 2) return;
        var tag = ring.getOrCreateTag();
        int quest = tag.getInt(KEY_QUEST);
        if (quest == QUEST_REVENGE && victim instanceof ServerPlayer v && tag.hasUUID(KEY_TARGET) && tag.getUUID(KEY_TARGET).equals(v.getUUID())) {
            tag.putInt(KEY_QUEST, 0);
            tag.putBoolean(KEY_CALLED, true);
            laughAt(killer);
            tell(killer, "revenge_done");
        } else if (quest == QUEST_OFFERINGS && !(victim instanceof net.minecraft.world.entity.player.Player)) {
            String kind = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(victim.getType()).toString();
            var list = tag.getList(KEY_OFFERINGS, net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                if (list.getString(i).equals(kind)) {
                    killer.displayClientMessage(text("offering_known", list.size(), OFFERINGS), true);
                    return;
                }
            }
            list.add(net.minecraft.nbt.StringTag.valueOf(kind));
            tag.put(KEY_OFFERINGS, list);
            if (list.size() >= OFFERINGS) {
                tag.putInt(KEY_QUEST, 0);
                tag.putBoolean(KEY_CALLED, true);
                laughAt(killer);
                tell(killer, "offerings_done");
            } else killer.displayClientMessage(text("offering", list.size(), OFFERINGS), true);
        }
    }

    // ---- for testing: /mythicweapons quest <1|2|3|done> --------------------------------------------------------

    /** Order N right away, as if visit N had just ended (the ring becomes tier II, the order's progress starts from zero). */
    public static boolean giveOrder(ServerPlayer p, int quest) {
        ItemStack ring = BloodRingEvent.ringStack(p);
        if (ring.isEmpty() || quest < QUEST_REVENGE || quest > QUEST_VESSEL) return false;
        if (BloodRingItem.tier(ring) < 2) BloodRingItem.setTier(ring, 2);
        var tag = ring.getOrCreateTag();
        tag.remove(KEY_TARGET);
        tag.remove(KEY_TARGET_NAME);
        tag.remove(KEY_OFFERINGS);
        tag.remove(KEY_VESSEL);
        order(p, ring, quest);
        return true;
    }

    /** The current order counts as done: he calls them at their next death (after order 3: the last visit). */
    public static boolean finishOrder(ServerPlayer p) {
        ItemStack ring = BloodRingEvent.ringStack(p);
        if (ring.isEmpty() || BloodRingItem.tier(ring) != 2) return false;
        var tag = ring.getOrCreateTag();
        int quest = tag.getInt(KEY_QUEST);
        if (quest < QUEST_REVENGE || quest > QUEST_VESSEL) return false;
        tag.putInt(KEY_QUEST, 0);
        tag.putBoolean(KEY_CALLED, true);
        laughAt(p);
        tell(p, quest == QUEST_REVENGE ? "revenge_done" : quest == QUEST_OFFERINGS ? "offerings_done" : "vessel_done");
        return true;
    }

    public static final String KEY_ESCAPED = "mythicweapons.escaped";

    /** End of the last visit: the ring cracks and is gone, he is out (in them); the title once they are home. */
    private static void escape(ServerPlayer p, ItemStack ring) {
        ring.shrink(1);
        p.getPersistentData().putInt(KEY_ESCAPED, 1);
        BloodRingEvent.sound(p, SoundEvents.ITEM_BREAK, 1f, 0.5f, Vec3.ZERO);
        BloodRingEvent.sound(p, SoundEvents.WITHER_SPAWN, 0.6f, 0.6f, Vec3.ZERO);
        Vessel.sync(p);
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        Fx.later(70, () -> BloodRingEvent.withPlayer(server, id, FalseGod::escapedTitle)); // sent home at 30
    }

    public static boolean escaped(net.minecraft.world.entity.player.Player p) {
        return p.getPersistentData().getInt(KEY_ESCAPED) > 0;
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        int e = event.getOriginal().getPersistentData().getInt(KEY_ESCAPED);
        if (e > 0) event.getEntity().getPersistentData().putInt(KEY_ESCAPED, e);
    }

    /** "Something got out." */
    private static void escapedTitle(ServerPlayer pl) {
        {
            pl.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(20, 90, 40));
            pl.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(net.minecraft.network.chat.Component.empty()));
            pl.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                    net.minecraft.network.chat.Component.translatable("title.mythicweapons.false_god.escaped")
                            .withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withBold(true))));
            BloodRingEvent.sound(pl, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.4f, Vec3.ZERO);
            BloodRingEvent.sound(pl, SoundEvents.EVOKER_CELEBRATE, 0.7f, 0.4f, Vec3.ZERO);
        }
    }

    private static void laughAt(ServerPlayer p) {
        BloodRingEvent.sound(p, SoundEvents.EVOKER_CELEBRATE, 1f, 0.45f, Vec3.ZERO);
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return net.minecraft.network.chat.Component.translatable("message.mythicweapons.false_god." + key, args)
                .withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true));
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.sendSystemMessage(text(key, args));
    }

    /** One of his lines in the middle of the screen (client/GodSpeech); 0 clears it. A low rumble with each. */
    private static void say(ServerPlayer p, int line) {
        ModNetwork.sendWhisper(p, -7, line);
        if (line > 0) sound(p, SoundEvents.WARDEN_ROAR, 0.25f, 0.5f);
    }

    private static void laugh(ServerPlayer p) {
        sound(p, SoundEvents.WITCH_CELEBRATE, 1f, 0.45f);
        sound(p, SoundEvents.EVOKER_CELEBRATE, 0.8f, 0.5f);
    }

    /** From his direction, so it comes from him. */
    private static void sound(ServerPlayer p, SoundEvent event, float volume, float pitch) {
        Vec3 from = GOD_AT.add(0, 5, 0);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.Holder.direct(event), SoundSource.HOSTILE, from.x, from.y, from.z, volume, pitch, p.getRandom().nextLong()));
    }

    private FalseGod() {}
}
