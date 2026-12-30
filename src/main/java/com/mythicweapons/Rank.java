package com.mythicweapons;

import com.mythicweapons.item.CrossItem;
import com.mythicweapons.network.ModNetwork;
import com.mythicweapons.network.RankPacket;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Inquisitors' ladder, from the very bottom up. A rank is never kept: it is worked out from the orders the player has
 * done (HolyQuest) and from their level in the Bible (Bible); both are needed. Kept is only the highest one they were already given a reward for (NBT mythicweapons.rank).
 * It is shown before the name in the chat, in the list of players and over the head (RankPacket tells the clients).
 * Whoever has the blood (the Blood Ring or the heart) has no rank, until they are rid of it.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public enum Rank {
    /** Did not speak to THE HOLY yet. */
    NONE(0xFFFFFF, 0),
    /** Has an order from THE HOLY. */
    NOVICE(0xC9B08A, 1),
    /** THE HOLY's first three orders. */
    MONK(0x9EDCEB, 5),
    /** And those of Xiuhtecuhtli and Nestis. */
    PRIEST(0xFFF1B8, 12),
    /** And those of Kairos and Alyg, and THE HOLY's fourth. */
    INQUISITOR(0xFFB52E, 20);

    private static final String KEY = "mythicweapons.rank";
    /** What everyone knows: on the server, and (its own copy) on each client. */
    private static final Map<UUID, Rank> SHOWN = new HashMap<>(), CLIENT = new HashMap<>();

    public final int color;
    /** The level of the Bible it needs. */
    public final int level;

    Rank(int color, int level) {
        this.color = color;
        this.level = level;
    }

    public boolean atLeast(Rank other) {
        return ordinal() >= other.ordinal();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public MutableComponent title() {
        return Component.translatable("rank.mythicweapons." + id()).withStyle(s -> s.withColor(color));
    }

    // ---------- who has which ----------

    /** By the orders done and the level, blood or not. */
    static Rank earned(ServerPlayer p) {
        Rank rank = byOrders(p);
        while (rank.level > Bible.level(p)) rank = values()[rank.ordinal() - 1];
        return rank;
    }

    /** The orders are done, only the level is too low. */
    static boolean waitsForLevel(ServerPlayer p) {
        return byOrders(p) != earned(p);
    }

    private static Rank byOrders(ServerPlayer p) {
        int holy = HolyQuest.finished(p, HolyQuest.God.THE_HOLY);
        if (holy < 3) return HolyQuest.isNew(p, HolyQuest.God.THE_HOLY) ? NONE : NOVICE;
        if (!done(p, HolyQuest.God.XIUHTECUHTLI) || !done(p, HolyQuest.God.NESTIS)) return MONK;
        return holy > 3 && done(p, HolyQuest.God.KAIROS) && done(p, HolyQuest.God.ALYG) ? INQUISITOR : PRIEST;
    }

    private static boolean done(ServerPlayer p, HolyQuest.God god) {
        return HolyQuest.finished(p, god) > 0;
    }

    public static Rank of(ServerPlayer p) {
        return BloodRingEvent.hasBlood(p) ? NONE : earned(p);
    }

    /** After a talk with a god: a higher rank than ever before is announced and rewarded. */
    static void check(ServerPlayer p) {
        Rank now = of(p);
        int before = p.getPersistentData().getInt(KEY);
        if (now.ordinal() <= before) return;
        p.getPersistentData().putInt(KEY, now.ordinal());
        for (int i = before + 1; i <= now.ordinal(); i++) p.getInventory().placeItemBackInInventory(values()[i].reward());
        show(p);
        p.connection.send(new ClientboundSetTitlesAnimationPacket(15, 70, 25));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.mythicweapons.rank.new").withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC)));
        p.connection.send(new ClientboundSetTitleTextPacket(now.title().withStyle(ChatFormatting.BOLD)));
        BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 1.5f, 0.7f, Vec3.ZERO);
        BloodRingEvent.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 0.9f, Vec3.ZERO);
        Fx.risingSpiral(p.serverLevel(), ParticleTypes.WAX_ON, p.position(), 0.9, 2.4, 3, 30);
        p.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.mythicweapons.rank.everyone", p.getGameProfile().getName(), now.title()), false);
        p.sendSystemMessage(Component.translatable("message.mythicweapons.rank.next." + now.id()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    private ItemStack reward() {
        return switch (this) {
            case NOVICE -> new ItemStack(ModItems.CROSSES.get(0).get());
            case MONK -> new ItemStack(ModItems.HOLY_WATER.get(0).get(), 3);
            case PRIEST -> new ItemStack(ModItems.CROSSES.get(1).get());
            case INQUISITOR -> new ItemStack(ModItems.goldenCross());
            case NONE -> ItemStack.EMPTY;
        };
    }

    /** For testing (/mw rank): exactly this rank, as if just earned. */
    public static void set(ServerPlayer p, Rank rank) {
        HolyQuest.setRank(p, rank);
        if (rank != NONE) Bible.raise(p, rank.level);
        p.getPersistentData().putInt(KEY, Math.max(0, rank.ordinal() - 1));
        check(p);
        show(p);
    }

    static void forget(ServerPlayer p) {
        p.getPersistentData().remove(KEY);
    }

    // ---------- what only a rank may craft: the silver and the golden cross ----------

    /** The cross vanishes from the crafting table's result before they can take it. */
    @SubscribeEvent
    public static void onCrafting(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.isCreative()) return;
        for (Slot slot : p.containerMenu.slots) {
            if (!(slot instanceof ResultSlot) || !(slot.getItem().getItem() instanceof CrossItem cross) || of(p).atLeast(cross.rank())) continue;
            slot.set(ItemStack.EMPTY);
            p.displayClientMessage(Component.translatable("message.mythicweapons.cross.rank", cross.rank().title()), true);
            BloodRingEvent.sound(p, SoundEvents.VILLAGER_NO, 0.6f, 0.8f, Vec3.ZERO);
        }
    }

    // ---------- before the name ----------

    /** If it is not what everyone sees now: tell them all. */
    private static void show(ServerPlayer p) {
        Rank now = of(p);
        if (SHOWN.getOrDefault(p.getUUID(), NONE) == now) return;
        SHOWN.put(p.getUUID(), now);
        p.refreshDisplayName();
        p.refreshTabListName();
        ModNetwork.sendRanks(null, new RankPacket(Map.of(p.getUUID(), now.ordinal())));
    }

    private static Component named(Player p, Component name) {
        Rank rank = (p.level().isClientSide ? CLIENT : SHOWN).getOrDefault(p.getUUID(), NONE);
        return rank == NONE ? name : Component.empty().append(Component.literal("[").append(rank.title()).append("] ").withStyle(s -> s.withColor(rank.color))).append(name);
    }

    @SubscribeEvent
    public static void onName(PlayerEvent.NameFormat event) {
        event.setDisplayname(named(event.getEntity(), event.getDisplayname()));
    }

    @SubscribeEvent
    public static void onTabName(PlayerEvent.TabListNameFormat event) {
        if (SHOWN.getOrDefault(event.getEntity().getUUID(), NONE) != NONE) event.setDisplayName(named(event.getEntity(), event.getEntity().getName()));
    }

    /** On a client: these players' ranks. */
    public static void learn(Map<UUID, Integer> ranks, Iterable<? extends Player> players) {
        ranks.forEach((id, rank) -> CLIENT.put(id, values()[rank]));
        for (Player p : players) if (ranks.containsKey(p.getUUID())) p.refreshDisplayName();
    }

    /** On a client: left the world. */
    public static void clearClient() {
        CLIENT.clear();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Map<UUID, Integer> all = new HashMap<>();
        SHOWN.forEach((id, rank) -> all.put(id, rank.ordinal()));
        ModNetwork.sendRanks(p, new RankPacket(all));
        show(p);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer p && p.tickCount % 20 == 10) show(p); // the blood may come and go
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        event.getEntity().getPersistentData().putInt(KEY, event.getOriginal().getPersistentData().getInt(KEY));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SHOWN.clear();
    }
}
