package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The orders of the Pantheon's gods: THE HOLY's, given by his statue (HolyRealm.talk), and the lesser gods', given where
 * they are met (GodScene). They speak in riddles (lang holy.mythicweapons.line.N); what they mean is on the quest panel afterwards
 * (client/HolyQuestHud), one panel for each god. Player NBT mythicweapons.holyQuest / kairosQuest / ...:
 * Quest (0 = none), Count, Finished (how many orders are done and told to him).
 * THE HOLY 1. cleansing: kill 50 zombies, any kind (husks, drowned...).
 * Kairos 1. debts: kill 20 creatures (not players) that hurt you before you hurt them.
 * Xiuhtecuhtli 1. burning: kill 30 creatures (not players) while they are on fire. More orders come later.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class HolyQuest {
    public static final int CLEANSING = 1, DEBTS = 11, BURNING = 21;

    /** Who gives orders: where they are kept, the first one's number - 1, and how many there are so far. */
    public enum God {
        THE_HOLY("mythicweapons.holyQuest", 0, 1), KAIROS("mythicweapons.kairosQuest", 10, 1), XIUHTECUHTLI("mythicweapons.xiuhtecuhtliQuest", 20, 1);

        final String key;
        final int before, orders;

        God(String key, int before, int orders) {
            this.key = key;
            this.before = before;
            this.orders = orders;
        }
    }

    /** On a creature, + a player's id: true = it hurt them first, false = they hurt it first. */
    private static final String FIRST_BLOW = "mythicweapons.firstBlow.";

    /** His lines: {line, ticks}. */
    private static final int[][] ORDER_1 = {{1, 90}, {2, 80}, {3, 90}, {4, 90}, {5, 100}, {6, 95}, {7, 95}};
    private static final int[][] NOT_DONE = {{8, 90}};
    private static final int[][] DONE_1 = {{9, 80}, {10, 95}, {11, 100}};
    private static final int[][] NOTHING_YET = {{12, 90}};

    /** How many kills an order needs. */
    public static int goal(int quest) {
        return quest == CLEANSING ? 50 : quest == DEBTS ? 20 : quest == BURNING ? 30 : 0;
    }

    private static CompoundTag data(Player p, God god) {
        CompoundTag all = p.getPersistentData();
        if (!all.contains(god.key)) all.put(god.key, new CompoundTag());
        return all.getCompound(god.key);
    }

    /** The number of the order they have from this god now, 0 = none. */
    private static int quest(CompoundTag tag, God god) {
        return tag.getInt("Quest") == 0 ? 0 : god.before + tag.getInt("Quest");
    }

    private static boolean done(CompoundTag tag, God god) {
        int quest = quest(tag, god);
        return quest > 0 && tag.getInt("Count") >= goal(quest);
    }

    /** They have not had any order from him yet. */
    static boolean isNew(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        return tag.getInt("Quest") == 0 && tag.getInt("Finished") == 0;
    }

    /** What he says to this player now. */
    static int[][] speech(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        LesserGod lesser = LesserGod.byQuest(god);
        if (lesser != null) return tag.getInt("Quest") == 0 ? lesser.nothing : done(tag, god) ? lesser.done : lesser.notDone; // his first order comes with the scene
        if (tag.getInt("Quest") > 0) return done(tag, god) ? DONE_1 : NOT_DONE;
        return tag.getInt("Finished") < god.orders ? ORDER_1 : NOTHING_YET;
    }

    /** He has finished speaking: a new order, or the old one is behind you. */
    static void heard(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        if (tag.getInt("Quest") > 0) {
            if (!done(tag, god)) return;
            tag.putInt("Finished", tag.getInt("Quest"));
            tag.putInt("Quest", 0);
            tag.putInt("Count", 0);
        } else if (tag.getInt("Finished") < god.orders) {
            tag.putInt("Quest", tag.getInt("Finished") + 1);
            tag.putInt("Count", 0);
            tag.putBoolean("New", true);
        }
    }

    /** After he has spoken: the panel appears (or goes), a new order is announced. */
    static void back(ServerPlayer p) {
        sync(p);
        for (God god : God.values()) {
            CompoundTag tag = data(p, god);
            if (!tag.getBoolean("New")) continue;
            tag.remove("New");
            BloodRingEvent.sound(p, SoundEvents.UI_TOAST_IN, 1f, 0.8f, Vec3.ZERO);
            BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 0.7f, 1.4f, Vec3.ZERO);
            p.sendSystemMessage(text("new", Component.translatable("quest.mythicweapons.holy." + quest(tag, god))));
        }
    }

    /** The panels (packet -14): quest * 1000 + count; the number before a god's first order = he has none for them. */
    static void sync(ServerPlayer p) {
        for (God god : God.values()) {
            CompoundTag tag = data(p, god);
            int quest = quest(tag, god);
            ModNetwork.sendWhisper(p, -14, quest == 0 ? god.before * 1000 : quest * 1000 + Math.min(tag.getInt("Count"), goal(quest)));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        boolean direct = event.getSource().getEntity() instanceof ServerPlayer; // or they hit it and the fire did the rest
        if (!((direct ? event.getSource().getEntity() : event.getEntity().getKillCredit()) instanceof ServerPlayer p)) return;
        for (God god : God.values()) {
            CompoundTag tag = data(p, god);
            int quest = quest(tag, god);
            if (quest == 0 || done(tag, god) || !direct && quest != BURNING || !counts(quest, p, event.getEntity())) continue;
            tag.putInt("Count", tag.getInt("Count") + 1);
            sync(p);
            if (done(tag, god)) completed(p, quest);
            else BloodRingEvent.sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.2f, Vec3.ZERO);
        }
    }

    private static boolean counts(int quest, ServerPlayer p, LivingEntity victim) {
        if (quest == DEBTS) return victim.getPersistentData().getBoolean(FIRST_BLOW + p.getUUID());
        if (quest == BURNING) return !(victim instanceof Player) && victim.isOnFire();
        return quest == CLEANSING && victim instanceof Zombie; // husks, drowned, zombie villagers and zombified piglins too
    }

    /** Kairos counts who hurt whom first; a creature that now owes you shows golden sparks (only to you). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity from) || from == event.getEntity()) return;
        boolean owes = event.getEntity() instanceof ServerPlayer;
        if (!((owes ? event.getEntity() : from) instanceof ServerPlayer p)) return;
        LivingEntity other = owes ? from : event.getEntity();
        CompoundTag tag = data(p, God.KAIROS), mark = other.getPersistentData();
        if (other instanceof Player || quest(tag, God.KAIROS) != DEBTS || done(tag, God.KAIROS) || mark.contains(FIRST_BLOW + p.getUUID())) return;
        mark.putBoolean(FIRST_BLOW + p.getUUID(), owes);
        if (!owes) return;
        p.serverLevel().sendParticles(p, ParticleTypes.WAX_ON, true, other.getX(), other.getY() + other.getBbHeight() * 0.7, other.getZ(), 14, 0.35, 0.45, 0.35, 0.4);
        BloodRingEvent.sound(p, SoundEvents.CHAIN_PLACE, 0.7f, 1.3f, Vec3.ZERO);
    }

    private static void completed(ServerPlayer p, int quest) {
        BloodRingEvent.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f, Vec3.ZERO);
        p.sendSystemMessage(text("done." + quest));
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("message.mythicweapons.holy_quest." + key, args).withStyle(s -> s.withColor(0xFFD77A).withItalic(true));
    }

    // ---------- for testing: /mythicweapons holy <reset|done> ----------

    /** Everything from the beginning: the gods do not know them. */
    public static void reset(ServerPlayer p) {
        for (God god : God.values()) p.getPersistentData().remove(god.key);
        sync(p);
    }

    /** The current orders count as done; false without one. */
    public static boolean finish(ServerPlayer p) {
        boolean any = false;
        for (God god : God.values()) {
            CompoundTag tag = data(p, god);
            int quest = quest(tag, god);
            if (quest == 0 || done(tag, god)) continue;
            tag.putInt("Count", goal(quest));
            completed(p, quest);
            any = true;
        }
        sync(p);
        return any;
    }

    // ---------- keeping it ----------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        for (God god : God.values()) {
            if (old.contains(god.key)) event.getEntity().getPersistentData().put(god.key, old.getCompound(god.key).copy());
        }
    }

    private HolyQuest() {}
}
