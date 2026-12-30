package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The orders of the Pantheon's gods: THE HOLY's, given in dreams (hasNews, dream), and the lesser gods', given where
 * they are met (GodScene). They speak in riddles (lang holy.mythicweapons.line.N); what they mean is on the quest panel afterwards
 * (client/HolyQuestHud), one panel for each god. Player NBT mythicweapons.holyQuest / kairosQuest / ...:
 * Quest (0 = none), Count, Finished (how many orders are done and told to him).
 * THE HOLY 1. cleansing: kill 100 zombies, any kind (husks, drowned...). 2. bones: 25 skeletons in one night. 3. vigil: a whole
 * night in the overworld without sleeping or dying. 4. (only for a Priest) the Wither; everyone near it counts.
 * Kairos 1. debts: kill 40 creatures (not players) that hurt you before you hurt them.
 * Xiuhtecuhtli 1. burning: kill 60 creatures (not players) while they are on fire.
 * Nestis 1. fasting: kill 60 monsters without eating; one bite and the count is 0 again.
 * Alyg 1. darkness: kill 30 monsters while blind (his cloth, item/BlindfoldItem, is given with the order).
 * What they add up to: Rank. Whoever has the blood (the Blood Ring or the heart) cannot do them.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class HolyQuest {
    public static final int CLEANSING = 1, BONES = 2, VIGIL = 3, CROWN = 4, DEBTS = 11, BURNING = 21, FASTING = 31, DARKNESS = 41;
    /** The night, in ticks of the day; and how much of it must be seen (NBT Seen) for a whole vigil. */
    private static final int DUSK = 13000, DAWN = 23000, WHOLE_NIGHT = 9500;

    /** Who gives orders: where they are kept, the first one's number - 1, and how many there are so far. */
    public enum God {
        THE_HOLY("mythicweapons.holyQuest", 0, 4), KAIROS("mythicweapons.kairosQuest", 10, 1), XIUHTECUHTLI("mythicweapons.xiuhtecuhtliQuest", 20, 1),
        NESTIS("mythicweapons.nestisQuest", 30, 1), ALYG("mythicweapons.alygQuest", 40, 1);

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
    private static final int[][][] ORDERS = {{{1, 90}, {2, 80}, {3, 90}, {4, 90}, {5, 100}, {6, 95}, {7, 95}}, {{201, 95}, {202, 100}, {203, 100}, {204, 105}},
            {{207, 105}, {208, 105}, {209, 105}}, {{216, 110}, {217, 95}, {218, 100}}};
    private static final int[][][] NOT_DONE = {{{8, 90}}, {{213, 90}}, {{214, 90}}, {{219, 90}}};
    private static final int[][][] DONE = {{{9, 80}, {10, 95}, {11, 100}}, {{205, 80}, {206, 100}}, {{210, 85}, {211, 95}, {212, 100}}, {{220, 85}, {221, 105}}};
    /** Until they are a Priest; until they are an Inquisitor. */
    private static final int[][] TO_FIRE_AND_HUNGER = {{215, 105}}, TO_SCALES_AND_THE_BLIND = {{222, 100}};
    private static final int[][] NOTHING_YET = {{12, 90}};
    /** All orders for the next rank are done, but their level in the Bible is too low; the same right after the vigil. */
    private static final int[][] GROW = {{223, 95}, {224, 100}}, VIGIL_BUT_GROW = {{210, 85}, {223, 95}, {224, 100}};

    /** How many kills an order needs. */
    public static int goal(int quest) {
        return switch (quest) {
            case CLEANSING, VIGIL -> 100; // the vigil: per cent of the night
            case BONES -> 25;
            case CROWN -> 1;
            case DEBTS -> 40;
            case BURNING, FASTING -> 60;
            case DARKNESS -> 30;
            default -> 0;
        };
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

    /** How many of his orders are done and told to him. */
    static int finished(ServerPlayer p, God god) {
        return data(p, god).getInt("Finished");
    }

    /** They did what this lesser god ordered (told to him or not yet): he may be with them (Bible). */
    static boolean obeyed(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        return tag.getInt("Finished") > 0 || done(tag, god);
    }

    /** The orders that ranks are made of, as the Bible's menu shows them (client/BibleScreen). */
    public static final int[] TRIALS = {CLEANSING, BONES, VIGIL, BURNING, FASTING, DEBTS, DARKNESS, CROWN};

    /** How far each of TRIALS is, up to its goal. */
    static int[] progress(ServerPlayer p) {
        int[] all = new int[TRIALS.length];
        for (int i = 0; i < all.length; i++) {
            for (God god : God.values()) {
                int nth = TRIALS[i] - god.before;
                if (nth < 1 || nth > god.orders) continue;
                CompoundTag tag = data(p, god);
                all[i] = tag.getInt("Finished") >= nth ? goal(TRIALS[i]) : tag.getInt("Quest") == nth ? Math.min(tag.getInt("Count"), goal(TRIALS[i])) : 0;
            }
        }
        return all;
    }

    /** For testing: the orders this rank needs are done, all others are not given yet (THE HOLY's next one to a Novice). */
    static void setRank(ServerPlayer p, Rank rank) {
        reset(p);
        if (rank == Rank.NONE) return;
        data(p, God.THE_HOLY).putInt("Finished", rank == Rank.INQUISITOR ? 4 : rank.atLeast(Rank.MONK) ? 3 : 0);
        if (rank == Rank.NOVICE) data(p, God.THE_HOLY).putInt("Quest", CLEANSING);
        if (rank.atLeast(Rank.PRIEST)) for (God god : new God[] {God.XIUHTECUHTLI, God.NESTIS}) data(p, god).putInt("Finished", 1);
        if (rank.atLeast(Rank.INQUISITOR)) for (God god : new God[] {God.KAIROS, God.ALYG}) data(p, god).putInt("Finished", 1);
        sync(p);
    }

    /** THE HOLY's last order is only for a Priest. */
    private static boolean mayHaveNext(ServerPlayer p, CompoundTag tag, God god) {
        return mayHave(p, tag.getInt("Finished") + 1, god);
    }

    private static boolean mayHave(ServerPlayer p, int next, God god) {
        return next <= god.orders && (god != God.THE_HOLY || next != CROWN || Rank.earned(p).atLeast(Rank.PRIEST));
    }

    // ---------- holy water (item/HolyWaterItem): THE HOLY gives it to a Monk ----------

    /** Ticks between two bottles from his statue: a day; more of it is made in a cauldron (HolyRite). */
    private static final int WATER_TICKS = 24000;

    /** They may take holy water and make it (HolyRite). */
    public static boolean served(ServerPlayer p) {
        return Rank.earned(p).atLeast(Rank.MONK);
    }

    /** Seconds until the next bottle, 0 = now. */
    public static int waterWait(ServerPlayer p) {
        CompoundTag tag = data(p, God.THE_HOLY);
        long left = tag.getLong("Water") - p.level().getGameTime();
        return !tag.contains("Water") || left <= 0 || left > WATER_TICKS ? 0 : (int) (left + 19) / 20;
    }

    public static void tookWater(ServerPlayer p) {
        data(p, God.THE_HOLY).putLong("Water", p.level().getGameTime() + WATER_TICKS);
    }

    // ---------- THE HOLY speaks of anything new only in a dream (Prophecy); his statue just reminds ----------

    /** An order is done and he has not heard of it, or there is a new one for them. */
    static boolean hasNews(ServerPlayer p) {
        CompoundTag tag = data(p, God.THE_HOLY);
        return tag.getInt("Quest") > 0 ? done(tag, God.THE_HOLY) : mayHaveNext(p, tag, God.THE_HOLY);
    }

    /** After an order that is done, the next one at once. */
    private static boolean twice(ServerPlayer p) {
        CompoundTag tag = data(p, God.THE_HOLY);
        return done(tag, God.THE_HOLY) && mayHave(p, tag.getInt("Quest") + 1, God.THE_HOLY);
    }

    static int[][] dream(ServerPlayer p) {
        int[][] first = speech(p, God.THE_HOLY);
        if (!twice(p)) return first;
        int[][] next = ORDERS[data(p, God.THE_HOLY).getInt("Quest")], all = java.util.Arrays.copyOf(first, first.length + next.length);
        System.arraycopy(next, 0, all, first.length, next.length);
        return all;
    }

    static void dreamt(ServerPlayer p) {
        boolean twice = twice(p);
        heard(p, God.THE_HOLY);
        if (twice) heard(p, God.THE_HOLY);
    }

    /** What he says to this player now. */
    static int[][] speech(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        LesserGod lesser = LesserGod.byQuest(god);
        if (lesser != null) return tag.getInt("Quest") == 0 ? lesser.nothing : done(tag, god) ? lesser.done : lesser.notDone; // his first order comes with the scene
        int now = tag.getInt("Quest"), finished = tag.getInt("Finished");
        if (now == VIGIL && done(tag, god) && Bible.level(p) < Rank.MONK.level) return VIGIL_BUT_GROW; // not a Monk yet
        if (now > 0) return (done(tag, god) ? DONE : NOT_DONE)[now - 1];
        if (mayHaveNext(p, tag, god)) return ORDERS[finished];
        if (Rank.waitsForLevel(p)) return GROW;
        return finished < god.orders ? TO_FIRE_AND_HUNGER : Rank.earned(p) == Rank.INQUISITOR ? NOTHING_YET : TO_SCALES_AND_THE_BLIND;
    }

    /** He has finished speaking: a new order, or the old one is behind you. */
    static void heard(ServerPlayer p, God god) {
        CompoundTag tag = data(p, god);
        if (tag.getInt("Quest") > 0) {
            if (!done(tag, god)) return;
            tag.putInt("Finished", tag.getInt("Quest"));
            tag.putInt("Quest", 0);
            tag.putInt("Count", 0);
        } else if (mayHaveNext(p, tag, god)) {
            tag.putInt("Quest", tag.getInt("Finished") + 1);
            tag.putInt("Count", 0);
            tag.putInt("Seen", 0);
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
        CompoundTag alyg = data(p, God.ALYG);
        if (quest(alyg, God.ALYG) == DARKNESS && !done(alyg, God.ALYG) && !p.getInventory().hasAnyMatching(s -> s.is(ModItems.BLINDFOLD.get())))
            p.getInventory().placeItemBackInInventory(new ItemStack(ModItems.BLINDFOLD.get())); // lost: another one
        Bible.give(p);
        Rank.check(p);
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
        if (event.isCanceled() || event.getEntity().level().isClientSide) return; // (a client also "kills" what it sees dying)
        if (event.getEntity() instanceof ServerPlayer dead) broken(dead, "died");
        if (event.getEntity() instanceof WitherBoss wither) {
            for (ServerPlayer near : ((ServerLevel) wither.level()).players()) if (near.isAlive() && near.distanceToSqr(wither) < 96 * 96) killed(near, wither, true, CROWN);
            return;
        }
        boolean direct = event.getSource().getEntity() instanceof ServerPlayer; // or they hit it and the fire did the rest
        if (!((direct ? event.getSource().getEntity() : event.getEntity().getKillCredit()) instanceof ServerPlayer p)) return;
        killed(p, event.getEntity(), direct, 0);
    }

    /** only: just this order, 0 = any. */
    private static void killed(ServerPlayer p, LivingEntity victim, boolean direct, int only) {
        if (BloodRingEvent.hasBlood(p)) return;
        for (God god : God.values()) {
            CompoundTag tag = data(p, god);
            int quest = quest(tag, god);
            if (quest == 0 || only != 0 && quest != only || done(tag, god) || !direct && quest != BURNING || !counts(quest, p, victim)) continue;
            tag.putInt("Count", tag.getInt("Count") + 1);
            sync(p);
            if (done(tag, god)) completed(p, quest);
            else BloodRingEvent.sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.2f, Vec3.ZERO);
        }
    }

    private static boolean counts(int quest, ServerPlayer p, LivingEntity victim) {
        if (quest == DEBTS) return victim.getPersistentData().getBoolean(FIRST_BLOW + p.getUUID());
        if (quest == BURNING) return !(victim instanceof Player) && victim.isOnFire();
        if (quest == FASTING) return victim instanceof Enemy;
        if (quest == DARKNESS) return victim instanceof Enemy && p.hasEffect(MobEffects.BLINDNESS);
        if (quest == BONES) return victim instanceof AbstractSkeleton && night(p);
        if (quest == CROWN) return victim instanceof WitherBoss;
        return quest == CLEANSING && victim instanceof Zombie; // husks, drowned, zombie villagers and zombified piglins too
    }

    // ---------- the night: THE HOLY's second and third order ----------

    private static boolean night(ServerPlayer p) {
        long time = p.getServer().overworld().getDayTime() % 24000;
        return time >= DUSK && time < DAWN;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive()) return;
        CompoundTag tag = data(p, God.THE_HOLY);
        int quest = quest(tag, God.THE_HOLY);
        if (quest != BONES && quest != VIGIL || done(tag, God.THE_HOLY)) return;
        if (!night(p)) {
            broken(p, "sun");
            return;
        }
        if (quest != VIGIL || p.level().dimension() != Level.OVERWORLD || BloodRingEvent.hasBlood(p)) return;
        if (p.isSleeping()) {
            broken(p, "slept");
            return;
        }
        int seen = tag.getInt("Seen") + 20, count = Math.min(goal(VIGIL), seen * goal(VIGIL) / WHOLE_NIGHT);
        tag.putInt("Seen", seen);
        if (count == tag.getInt("Count")) return;
        tag.putInt("Count", count);
        sync(p);
        if (done(tag, God.THE_HOLY)) completed(p, VIGIL);
    }

    /** The night is over (sun), or was not kept (slept, died; the bones do not mind): from the beginning. */
    private static void broken(ServerPlayer p, String why) {
        CompoundTag tag = data(p, God.THE_HOLY);
        int quest = quest(tag, God.THE_HOLY);
        if (quest != VIGIL && !(quest == BONES && why.equals("sun")) || done(tag, God.THE_HOLY)) return;
        boolean any = tag.getInt("Count") > 0;
        tag.putInt("Seen", 0);
        if (!any) return;
        tag.putInt("Count", 0);
        sync(p);
        BloodRingEvent.sound(p, SoundEvents.DECORATED_POT_SHATTER, 1f, 0.6f, Vec3.ZERO);
        p.sendSystemMessage(text(why.equals("sun") ? "sun." + quest : why));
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

    /** Nestis (and a quest of the Bible): they ate something, so the fast begins again (only until it is done). */
    private static void ate(ServerPlayer p) {
        BibleQuests.ate(p);
        CompoundTag tag = data(p, God.NESTIS);
        if (quest(tag, God.NESTIS) != FASTING || done(tag, God.NESTIS) || tag.getInt("Count") == 0) return;
        tag.putInt("Count", 0);
        sync(p);
        BloodRingEvent.sound(p, SoundEvents.DECORATED_POT_SHATTER, 1f, 0.6f, Vec3.ZERO);
        p.sendSystemMessage(text("ate"));
    }

    @SubscribeEvent
    public static void onEat(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getItem().isEdible()) ate(p);
    }

    /** Cake is a block, not an item: was a slice gone after the click? */
    @SubscribeEvent
    public static void onCake(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Block block = event.getLevel().getBlockState(event.getPos()).getBlock();
        if (!(block instanceof CakeBlock || block instanceof CandleCakeBlock)) return;
        int slices = p.getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE));
        Fx.later(1, () -> {
            if (p.getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE)) > slices) ate(p);
        });
    }

    private static void completed(ServerPlayer p, int quest) {
        BloodRingEvent.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f, Vec3.ZERO);
        p.sendSystemMessage(text("done." + quest));
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("message.mythicweapons.holy_quest." + key, args).withStyle(s -> s.withColor(0xFFD77A).withItalic(true));
    }

    // ---------- for testing: /mw quest <done|reset> ----------

    /** Everything from the beginning: the gods do not know them. */
    public static void reset(ServerPlayer p) {
        for (God god : God.values()) p.getPersistentData().remove(god.key);
        Rank.forget(p);
        Prophecy.forgetGods(p);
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
