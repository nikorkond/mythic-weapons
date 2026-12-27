package com.mythicweapons;

import com.mythicweapons.item.BloodRingItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Kids mode ({@code /mythicweapons kidsmode on|off}, world game rule {@code mythicweaponsKidsMode}): a player killed
 * because the Blood Ring demands it keeps their items and experience, like keepInventory, for that one death.
 * The kills it demands: the revenge order (the wearer's target, FalseGod) and the kill that starts the Purge.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class KidsMode {
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("mythicweaponsKidsMode", GameRules.Category.PLAYER, GameRules.BooleanValue.create(false));
    private static final String KEY = "mythicweapons.kidsKeep";
    /** Victims of a demanded kill, decided before anything else changes the quest (game time of the death). */
    private static final Map<UUID, Long> PENDING = new HashMap<>();

    private KidsMode() {}

    /** Loads the class, so the game rule is registered before any world. */
    public static void init() {}

    public static boolean on(net.minecraft.server.MinecraftServer server) {
        return server.getGameRules().getBoolean(RULE);
    }

    public static void set(net.minecraft.server.MinecraftServer server, boolean value) {
        server.getGameRules().getRule(RULE).set(value, server);
    }

    /** Was this a kill the ring demands? Checked first, before the Purge or the False God react to it. */
    private static boolean demanded(LivingDeathEvent event, ServerPlayer dead, ServerPlayer killer) {
        ItemStack ring = BloodRingEvent.ringStack(killer);
        if (ring.isEmpty()) return false;
        int tier = BloodRingItem.tier(ring);
        // revenge: the player who last killed the wearer
        CompoundTag tag = ring.getTag();
        if (tier == 2 && tag != null && tag.getInt(FalseGod.KEY_QUEST) == FalseGod.QUEST_REVENGE
                && tag.hasUUID(FalseGod.KEY_TARGET) && tag.getUUID(FalseGod.KEY_TARGET).equals(dead.getUUID())) return true;
        // the Purge: full blood, bare hands
        return tier < 2 && !Purge.active() && BloodRingEvent.wearsRing(killer)
                && event.getSource().getDirectEntity() == killer && killer.getMainHandItem().isEmpty()
                && BloodRingPower.charges(killer) >= BloodRingPower.MAX_CHARGES;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeathFirst(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer dead) || !(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == dead) return;
        if (!on(dead.getServer()) || dead.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        if (demanded(event, dead, killer)) PENDING.put(dead.getUUID(), dead.level().getGameTime());
    }

    /** The death really happens (not cheated): the inventory and experience are put aside, kept in the dead player's data. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer dead)) return;
        Long at = PENDING.remove(dead.getUUID());
        if (at == null || at != dead.level().getGameTime()) return;
        CompoundTag keep = new CompoundTag();
        keep.put("inventory", dead.getInventory().save(new ListTag()));
        keep.put("other", new ListTag());
        keep.putInt("level", dead.experienceLevel);
        keep.putFloat("progress", dead.experienceProgress);
        keep.putInt("total", dead.totalExperience);
        dead.getInventory().clearContent();
        dead.getPersistentData().put(KEY, keep);
        dead.displayClientMessage(Component.translatable("message.mythicweapons.kids_mode.kept").withStyle(ChatFormatting.GREEN), false);
    }

    /** Whatever still drops (Curios slots and such) is kept too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer dead) || !dead.getPersistentData().contains(KEY)) return;
        ListTag other = dead.getPersistentData().getCompound(KEY).getList("other", Tag.TAG_COMPOUND);
        for (ItemEntity drop : event.getDrops()) other.add(drop.getItem().save(new CompoundTag()));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead && dead.getPersistentData().contains(KEY)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        CompoundTag keep = event.getOriginal().getPersistentData().getCompound(KEY);
        if (keep.isEmpty() || !(event.getEntity() instanceof ServerPlayer p)) return;
        p.getPersistentData().remove(KEY);
        p.getInventory().load(keep.getList("inventory", Tag.TAG_COMPOUND));
        ListTag other = keep.getList("other", Tag.TAG_COMPOUND);
        for (int i = 0; i < other.size(); i++) p.getInventory().placeItemBackInInventory(ItemStack.of(other.getCompound(i)));
        p.experienceLevel = keep.getInt("level");
        p.experienceProgress = keep.getFloat("progress");
        p.totalExperience = keep.getInt("total");
    }
}
