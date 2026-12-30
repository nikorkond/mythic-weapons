package com.mythicweapons;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The quests of the Bible: four for a day, three for a week (from Monday), by the clock of the server's computer, so they
 * change while nobody plays too. Each time others are drawn, never one of the last ones, and the same for everybody unless
 * someone cannot do one of them yet. A finished one waits in the Bible for a click; if it is still there when new ones come,
 * its XP is given anyway. Kept with the rest of the Bible (NBT mythicweapons.bible): Quests, Counts and Claimed have a place
 * for each of the seven (the week's are the last three); Day, Fasted, Steps, Walked, Drawn.
 * Whoever has the blood gets nothing done.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BibleQuests {
    public static final int DAILY = 4, SLOTS = 7;

    /** goal; the icon in the menu (client/BibleScreen: one of Minecraft's items, or with "mod:" ours; null = the head). Texts: lang bible.mythicweapons.quest.NAME. */
    public enum Quest {
        ZOMBIES(15, null), SKELETONS(10, null), SPIDERS(8, "spider_eye"), CREEPERS(5, "gunpowder"),
        /** monsters */ ARROWS(10, "bow"), /** creatures on fire */ BURNING(8, "flint_and_steel"), /** monsters, without being hurt */ UNHURT(8, "iron_chestplate"),
        /** creatures, each once a day */ PUSHING(10, "mod:wooden_cross"), /** minutes without a bite */ FASTING(10, "bowl"),
        FISH(6, "cod"), HARVEST(50, "wheat"), ORES(30, "raw_iron"), BREEDING(4, "egg"), TRADES(8, "emerald"), /** blocks */ WALKING(2000, "iron_boots"),

        UNDEAD(300, "rotten_flesh"), WATER(5, "mod:holy_water_small"), RAID(1, "crossbow_arrow"), /** monsters in the Nether */ NETHER(100, "magma_cream"),
        BLAZES(20, "blaze_rod"), ENDERMEN(12, "ender_pearl"), DIAMONDS(10, "diamond"), MARKET(50, "bell");

        public final int goal;
        public final String icon;

        Quest(int goal, String icon) {
            this.goal = goal;
            this.icon = icon;
        }

        public boolean weekly() {
            return ordinal() >= UNDEAD.ordinal();
        }

        public int xp() {
            return weekly() ? 200 : 50;
        }

        /** What its text is called: bible.mythicweapons.quest.KEY. */
        public String key() {
            return "quest." + name().toLowerCase(Locale.ROOT);
        }

        Component title() {
            return Component.translatable("bible.mythicweapons." + key());
        }
    }

    /** On a creature, + a player's id: the day on which their cross pushed it. */
    private static final String PUSHED = "mythicweapons.pushed.";

    private BibleQuests() {}

    // ---------- the calendar ----------

    private static long today() {
        return LocalDate.now().toEpochDay();
    }

    private static long week(long day) {
        return Math.floorDiv(day + 3, 7); // day 4 was the first Monday
    }

    /** Minutes until new ones come. */
    static int minutesLeft(boolean weekly) {
        LocalDate next = LocalDate.now().plusDays(1);
        if (weekly) while (next.getDayOfWeek() != java.time.DayOfWeek.MONDAY) next = next.plusDays(1);
        return (int) Duration.between(LocalDateTime.now(), next.atStartOfDay()).toMinutes() + 1;
    }

    /** A new day or week: the old quests are gone, what was finished and not collected is paid, others are drawn. */
    static void turn(ServerPlayer p) {
        CompoundTag tag = Bible.data(p);
        long day = today();
        boolean first = quests(tag).isEmpty();
        if (!first && tag.getLong("Day") == day) return;
        boolean week = first || week(tag.getLong("Day")) != week(day);
        int[] counts = counts(tag);
        int xp = 0;
        for (int i = 0; i < SLOTS && !first; i++) {
            Quest q = quests(tag).get(i);
            if ((!q.weekly() || week) && counts[i] >= q.goal && !claimed(tag, i)) xp += q.xp();
        }
        tag.putLong("Day", day);
        draw(p, week);
        if (xp == 0) return;
        xp = BibleSkills.xp(xp, Bible.working(p));
        p.sendSystemMessage(Component.translatable("message.mythicweapons.bible.paid", xp).withStyle(ChatFormatting.GOLD));
        Bible.addXp(p, xp);
    }

    /** New ones for the day, and for the week too if week. */
    private static void draw(ServerPlayer p, boolean week) {
        CompoundTag tag = Bible.data(p);
        List<Quest> old = quests(tag);
        List<Quest> now = new ArrayList<>(some(p, false, old));
        now.addAll(week ? some(p, true, old) : old.subList(DAILY, SLOTS));
        int[] counts = counts(tag);
        for (int i = 0; i < SLOTS; i++) {
            if (i >= DAILY && !week) continue;
            counts[i] = 0;
            tag.putInt("Claimed", tag.getInt("Claimed") & ~(1 << i));
        }
        tag.putIntArray("Quests", now.stream().mapToInt(Quest::ordinal).toArray());
        tag.putIntArray("Counts", counts);
        tag.putInt("Fasted", 0);
        tag.putInt("Steps", 0);
    }

    private static List<Quest> some(ServerPlayer p, boolean weekly, List<Quest> old) {
        CompoundTag tag = Bible.data(p);
        long day = tag.getLong("Day"), seed = p.server.getWorldData().worldGenOptions().seed() + (weekly ? -1 - week(day) : day) * 1000 + tag.getInt("Drawn");
        seed = (seed ^ seed >>> 30) * 0xBF58476D1CE4E5B9L; // days next to each other must not look alike
        List<Quest> all = new ArrayList<>(List.of(Quest.values()));
        all.removeIf(q -> q.weekly() != weekly);
        Collections.shuffle(all, new Random(seed ^ seed >>> 27));
        all.removeIf(q -> old.contains(q) || q == Quest.WATER && !HolyQuest.served(p));
        return all.stream().limit(weekly ? SLOTS - DAILY : DAILY).sorted().toList();
    }

    /** For testing (/mw quest new): others, all from the beginning. */
    static boolean renew(ServerPlayer p) {
        if (!active(p)) return false;
        turn(p);
        Bible.data(p).putInt("Drawn", Bible.data(p).getInt("Drawn") + 1);
        draw(p, true);
        return true;
    }

    // ---------- how far they are ----------

    /** The seven they have now; empty before the first ones. */
    static List<Quest> quests(CompoundTag tag) {
        int[] quests = tag.getIntArray("Quests");
        return quests.length != SLOTS ? List.of() : Arrays.stream(quests).mapToObj(n -> Quest.values()[Math.floorMod(n, Quest.values().length)]).toList();
    }

    static int[] counts(CompoundTag tag) {
        int[] counts = tag.getIntArray("Counts");
        return counts.length == SLOTS ? counts : new int[SLOTS];
    }

    private static boolean claimed(CompoundTag tag, int slot) {
        return (tag.getInt("Claimed") >> slot & 1) != 0;
    }

    /** They have this quest now and it is not done yet: its place; otherwise -1. */
    private static int open(ServerPlayer p, Quest q) {
        if (!active(p)) return -1;
        turn(p);
        CompoundTag tag = Bible.data(p);
        int slot = quests(tag).indexOf(q);
        return slot >= 0 && counts(tag)[slot] < q.goal ? slot : -1;
    }

    private static boolean active(ServerPlayer p) {
        return Bible.has(p) && !BloodRingEvent.hasBlood(p);
    }

    private static void add(ServerPlayer p, Quest q) {
        int slot = open(p, q);
        if (slot >= 0) set(p, q, counts(Bible.data(p))[slot] + 1);
    }

    private static void set(ServerPlayer p, Quest q, int count) {
        int slot = open(p, q);
        if (slot < 0) return;
        CompoundTag tag = Bible.data(p);
        int[] counts = counts(tag);
        if (count == counts[slot]) return;
        counts[slot] = Math.min(count, q.goal);
        tag.putIntArray("Counts", counts);
        if (count < q.goal) return;
        BloodRingEvent.sound(p, SoundEvents.UI_TOAST_IN, 1f, 1f, Vec3.ZERO);
        BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 0.6f, 1.6f, Vec3.ZERO);
        p.sendSystemMessage(Component.translatable("message.mythicweapons.bible.quest", q.title()).withStyle(ChatFormatting.GOLD));
    }

    /** A click on a finished quest (network/BibleClaimPacket). */
    static void claim(ServerPlayer p, int slot) {
        if (slot < 0 || slot >= SLOTS || !active(p)) return;
        turn(p);
        CompoundTag tag = Bible.data(p);
        Quest q = quests(tag).get(slot);
        if (counts(tag)[slot] < q.goal || claimed(tag, slot)) return;
        tag.putInt("Claimed", tag.getInt("Claimed") | 1 << slot);
        Bible.addXp(p, BibleSkills.xp(q.xp(), Bible.working(p)));
    }

    /** For testing (/mw quest done). False if there was nothing left to do. */
    static boolean finish(ServerPlayer p) {
        if (!active(p)) return false;
        turn(p);
        boolean any = false;
        for (Quest q : quests(Bible.data(p))) {
            any |= open(p, q) >= 0;
            set(p, q, q.goal);
        }
        return any;
    }

    // ---------- what counts ----------

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (event.isCanceled() || victim.level().isClientSide || victim instanceof Player) return;
        if (!((event.getSource().getEntity() instanceof ServerPlayer direct ? direct : victim.getKillCredit()) instanceof ServerPlayer p)) return;
        if (victim instanceof Zombie) add(p, Quest.ZOMBIES);
        if (victim instanceof AbstractSkeleton) add(p, Quest.SKELETONS);
        if (victim instanceof Spider) add(p, Quest.SPIDERS);
        if (victim instanceof Creeper) add(p, Quest.CREEPERS);
        if (victim instanceof Blaze) add(p, Quest.BLAZES);
        if (victim instanceof EnderMan) add(p, Quest.ENDERMEN);
        if (victim.getMobType() == MobType.UNDEAD) add(p, Quest.UNDEAD);
        if (victim.isOnFire()) add(p, Quest.BURNING);
        if (!(victim instanceof Enemy)) return;
        add(p, Quest.UNHURT);
        if (event.getSource().getDirectEntity() instanceof AbstractArrow) add(p, Quest.ARROWS);
        if (victim.level().dimension() == Level.NETHER) add(p, Quest.NETHER);
    }

    /** Any harm at all: the monsters killed without it are counted from the beginning. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHarm(LivingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0 || !(event.getEntity() instanceof ServerPlayer p)) return;
        int slot = open(p, Quest.UNHURT);
        if (slot < 0 || counts(Bible.data(p))[slot] == 0) return;
        set(p, Quest.UNHURT, 0);
        BloodRingEvent.sound(p, SoundEvents.DECORATED_POT_SHATTER, 0.7f, 0.8f, Vec3.ZERO);
    }

    /** Ripe crops, and ores that give what is in them (with Silk Touch the same one could be mined again and again). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer p) || p.isCreative()) return;
        BlockState block = event.getState();
        if (block.getBlock() instanceof CropBlock crop ? crop.isMaxAge(block) : block.is(Blocks.NETHER_WART) && block.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE) add(p, Quest.HARVEST);
        if (!block.is(Tags.Blocks.ORES) || !p.hasCorrectToolForDrops(block) || EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, p.getMainHandItem()) > 0) return;
        add(p, Quest.ORES);
        if (block.is(Tags.Blocks.ORES_DIAMOND)) add(p, Quest.DIAMONDS);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFish(ItemFishedEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer p) add(p, Quest.FISH);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBaby(BabyEntitySpawnEvent event) {
        if (!event.isCanceled() && event.getCausedByPlayer() instanceof ServerPlayer p) add(p, Quest.BREEDING);
    }

    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        add(p, Quest.TRADES);
        add(p, Quest.MARKET);
    }

    /** Their cross pushed this one away (item/CrossItem). */
    public static void pushed(ServerPlayer p, LivingEntity e) {
        CompoundTag mark = e.getPersistentData();
        if (mark.getLong(PUSHED + p.getUUID()) == today()) return;
        mark.putLong(PUSHED + p.getUUID(), today());
        add(p, Quest.PUSHING);
    }

    /** Any size of holy water is ready in their cauldron (HolyRite). */
    static void blessed(ServerPlayer p) {
        add(p, Quest.WATER);
    }

    /** Whoever helped to win a raid becomes the hero of the village. */
    @SubscribeEvent
    public static void onHero(MobEffectEvent.Added event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getEffectInstance().getEffect() == MobEffects.HERO_OF_THE_VILLAGE) add(p, Quest.RAID);
    }

    /** A bite: the ten minutes begin again (HolyQuest). */
    static void ate(ServerPlayer p) {
        if (open(p, Quest.FASTING) < 0) return;
        Bible.data(p).putInt("Fasted", 0);
        set(p, Quest.FASTING, 0);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 5 || !p.isAlive() || !Bible.has(p)) return;
        turn(p);
        CompoundTag tag = Bible.data(p);
        int walked = 0;
        for (ResourceLocation way : new ResourceLocation[] {Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.CROUCH_ONE_CM}) walked += p.getStats().getValue(Stats.CUSTOM.get(way));
        int steps = tag.contains("Walked") ? Math.max(0, walked - tag.getInt("Walked")) : 0;
        tag.putInt("Walked", walked);
        if (p.isSpectator()) return;
        if (open(p, Quest.WALKING) >= 0) {
            tag.putInt("Steps", tag.getInt("Steps") + steps);
            set(p, Quest.WALKING, tag.getInt("Steps") / 100);
        }
        if (open(p, Quest.FASTING) >= 0) {
            tag.putInt("Fasted", tag.getInt("Fasted") + 1);
            set(p, Quest.FASTING, tag.getInt("Fasted") / 60);
        }
    }
}
