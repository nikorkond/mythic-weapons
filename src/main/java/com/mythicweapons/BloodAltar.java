package com.mythicweapons;

import com.mythicweapons.block.AltarBlock.Offering;
import com.mythicweapons.block.BloodHeartBlockEntity;
import com.mythicweapons.item.BloodPotionItem;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The blood altar as a potion table: 8 Sacrificial Bones around a Blood Heart with a player's head on it. It works
 * after the Purge is done on it, or after its own blood moon (Purge.startTrial: 20 mobs before dawn); damaged, it
 * stops working until woken again. Potions brewed with Blood of Prey instead of water, one recipe at a time on the
 * sign above the head (client/BloodAltarRenderer). Right click on the altar's left / right column (as you look at it):
 * previous / next recipe; on the middle: make it, the ingredients taken from the inventory (free in creative).
 * Only the vessel (a player with the heart) can use it. The Blood Candle pressed to it: another blood moon, UPGRADE_KILLS
 * mobs, and it is tier II, with stronger recipes (recipes(tier)).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BloodAltar {
    /** result: shown on the sign and copied when made; tier: the altar's tier it needs. */
    public record Recipe(ItemStack result, List<Offering> ingredients, int tier) {}

    /** How far from the altar's middle (blocks, sideways) a click counts as an arrow. */
    private static final double ARROW = 0.5;
    private static List<Recipe> recipes;
    private static final List<List<Recipe>> BY_TIER = new ArrayList<>();
    public static final int UPGRADE_KILLS = 50;

    private BloodAltar() {}

    /** The 3x3 of bones around the heart at core, and a player's head on the heart. */
    public static boolean whole(Level level, BlockPos core) {
        if (!level.getBlockState(core).is(RitualBlocks.BLOOD_HEART.get()) || !level.getBlockState(core.above()).is(Blocks.PLAYER_HEAD)) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !level.getBlockState(core.offset(dx, 0, dz)).is(RitualBlocks.SACRIFICIAL_BONE.get())) return false;
            }
        }
        return true;
    }

    /** The heart of a working altar that the block at pos belongs to (the head, the heart or a bone), or null. */
    @Nullable
    public static BloodHeartBlockEntity working(Level level, BlockPos pos) {
        for (BlockPos at : new BlockPos[] {pos, pos.below()}) {
            if (level.getBlockEntity(at) instanceof BloodHeartBlockEntity h && h.active() && whole(level, at)) return h;
        }
        if (!level.getBlockState(pos).is(RitualBlocks.SACRIFICIAL_BONE.get())) return null;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos at = pos.offset(dx, 0, dz);
                if (level.getBlockEntity(at) instanceof BloodHeartBlockEntity h && h.active() && whole(level, at)) return h;
            }
        }
        return null;
    }

    /** Makes the altar at core work (the Purge done on it, or its blood moon survived). */
    public static void wake(Level level, BlockPos core) {
        if (level.getBlockEntity(core) instanceof BloodHeartBlockEntity h) h.setActive(true);
    }

    /** Only the vessel (the heart in them) can use the altar; anyone else is told so. */
    private static boolean refused(ServerPlayer p) {
        if (Vessel.is(p)) return false;
        p.displayClientMessage(Component.translatable("message.mythicweapons.blood_altar.no_heart")
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.6f, 0.5f);
        return true;
    }

    /** The sign over it was clicked (network/AltarClickPacket): -1 / +1 an arrow, 0 the potion. */
    public static void signClicked(ServerPlayer p, BlockPos heartPos, int action) {
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(heartPos) || p.distanceToSqr(heartPos.getCenter()) > 10 * 10) return;
        if (!(level.getBlockEntity(heartPos) instanceof BloodHeartBlockEntity heart) || !heart.active() || !whole(level, heartPos)) return;
        if (refused(p)) return;
        if (action != 0) {
            heart.turn(action);
            level.playSound(null, heartPos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.7f);
        } else craft(p, level, heartPos.above(), recipes(heart.tier()).get(heart.recipe()));
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Level level = event.getLevel();
        BloodHeartBlockEntity heart = working(level, event.getPos());
        if (heart == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level.isClientSide || !(event.getEntity() instanceof ServerPlayer p) || refused(p)) return;
        BlockPos core = heart.getBlockPos();
        if (event.getItemStack().is(ModItems.BLOOD_CANDLE.get())) { upgrade(p, (ServerLevel) level, heart, event.getItemStack()); return; }
        // sideways from the altar's middle, as the player looks at it: right = (-cos yaw, -sin yaw)
        double yaw = Math.toRadians(p.getYRot());
        Vec3 off = event.getHitVec().getLocation().subtract(core.getCenter());
        double side = off.x * -Math.cos(yaw) + off.z * -Math.sin(yaw);
        if (Math.abs(side) > ARROW) {
            heart.turn(side > 0 ? 1 : -1);
            level.playSound(null, core, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.7f);
            return;
        }
        craft(p, (ServerLevel) level, core.above(), recipes(heart.tier()).get(heart.recipe()));
    }

    /** The Blood Candle pressed to a working tier I altar: its blood moon, UPGRADE_KILLS mobs, then tier II (Purge.startUpgrade). */
    private static void upgrade(ServerPlayer p, ServerLevel level, BloodHeartBlockEntity heart, ItemStack seal) {
        String no = heart.tier() >= 2 ? "already" : Purge.active() ? "busy" : null;
        if (no != null) {
            p.displayClientMessage(Component.translatable("message.mythicweapons.blood_candle." + no)
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return;
        }
        if (!p.getAbilities().instabuild) seal.shrink(1);
        level.playSound(null, heart.getBlockPos(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.BLOCKS, 1.2f, 0.5f);
        level.sendParticles(new DustParticleOptions(new org.joml.Vector3f(0.6f, 0f, 0.05f), 1.6f),
                heart.getBlockPos().getX() + 0.5, heart.getBlockPos().getY() + 1.5, heart.getBlockPos().getZ() + 0.5, 60, 0.6, 0.5, 0.6, 0);
        Purge.startUpgrade(p, level, heart.getBlockPos());
    }

    /** The altar after its upgrade blood moon. */
    public static void raise(Level level, BlockPos core) {
        if (level.getBlockEntity(core) instanceof BloodHeartBlockEntity h) h.setTier(2);
    }

    /** The recipes an altar of this tier shows: tier I's, then (tier II) the stronger ones. */
    public static List<Recipe> recipes(int tier) {
        if (BY_TIER.isEmpty()) {
            BY_TIER.add(recipes().stream().filter(r -> r.tier() <= 1).toList());
            BY_TIER.add(recipes());
        }
        return BY_TIER.get(Math.max(1, Math.min(2, tier)) - 1);
    }

    /**
     * Every recipe. Each potion lasts only 20 s (BloodPotionItem), so no long versions; the strong one takes more.
     * The base: 3 Blood of Prey, 4 Nether Wart, 16 Rotten Flesh and the brewing ingredient, many of it;
     * strong: + 2 more Blood of Prey and 16 Glowstone Dust.
     */
    public static List<Recipe> recipes() {
        if (recipes != null) return recipes;
        List<Recipe> all = new ArrayList<>();
        Object[][] table = {
                // ingredient, how many, potion, strong potion
                {Items.SUGAR, 32, Potions.SWIFTNESS, Potions.STRONG_SWIFTNESS},
                {Items.BLAZE_POWDER, 12, Potions.STRENGTH, Potions.STRONG_STRENGTH},
                {Items.GLISTERING_MELON_SLICE, 8, Potions.HEALING, Potions.STRONG_HEALING},
                {Items.GHAST_TEAR, 4, Potions.REGENERATION, Potions.STRONG_REGENERATION},
                {Items.MAGMA_CREAM, 12, Potions.FIRE_RESISTANCE, null},
                {Items.GOLDEN_CARROT, 12, Potions.NIGHT_VISION, null},
                {Items.PUFFERFISH, 6, Potions.WATER_BREATHING, null},
                {Items.RABBIT_FOOT, 6, Potions.LEAPING, Potions.STRONG_LEAPING},
                {Items.PHANTOM_MEMBRANE, 8, Potions.SLOW_FALLING, null},
                {Items.TURTLE_HELMET, 2, Potions.TURTLE_MASTER, Potions.STRONG_TURTLE_MASTER}};
        for (Object[] row : table) {
            Item ingredient = (Item) row[0];
            int count = (Integer) row[1];
            add(all, (Potion) row[2], List.of(new Offering(() -> ingredient, count)), false);
            if (row[3] != null) add(all, (Potion) row[3], List.of(new Offering(() -> ingredient, count)), true);
        }
        // invisibility: night vision's carrots spoiled with fermented spider eyes
        add(all, Potions.INVISIBILITY, List.of(new Offering(() -> Items.GOLDEN_CARROT, 12), new Offering(() -> Items.FERMENTED_SPIDER_EYE, 6)), false);
        // tier II: a level above the strong potions, and three no brewing stand makes; still 20 s each
        Object[][] second = {
                {Items.SUGAR, 64, BloodPotionItem.of(Potions.STRONG_SWIFTNESS, 1)},
                {Items.BLAZE_POWDER, 24, BloodPotionItem.of(Potions.STRONG_STRENGTH, 1)},
                {Items.GLISTERING_MELON_SLICE, 16, BloodPotionItem.of(Potions.STRONG_HEALING, 1)},
                {Items.GHAST_TEAR, 8, BloodPotionItem.of(Potions.STRONG_REGENERATION, 1)},
                {Items.RABBIT_FOOT, 12, BloodPotionItem.of(Potions.STRONG_LEAPING, 1)},
                {Items.SHULKER_SHELL, 4, BloodPotionItem.custom("resistance", net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 1)},
                {Items.AMETHYST_SHARD, 32, BloodPotionItem.custom("haste", net.minecraft.world.effect.MobEffects.DIG_SPEED, 1)},
                {Items.GOLDEN_APPLE, 4, BloodPotionItem.custom("absorption", net.minecraft.world.effect.MobEffects.ABSORPTION, 2)}};
        for (Object[] row : second) {
            Item ingredient = (Item) row[0];
            int count = (Integer) row[1];
            List<Offering> list = new ArrayList<>();
            list.add(new Offering(ModItems.BLOOD_OF_PREY, 6));
            list.add(new Offering(() -> Items.NETHER_WART, 8));
            list.add(new Offering(() -> Items.ROTTEN_FLESH, 32));
            list.add(new Offering(() -> ingredient, count));
            list.add(new Offering(() -> Items.GLOWSTONE_DUST, 32));
            all.add(new Recipe((ItemStack) row[2], List.copyOf(list), 2));
        }
        return recipes = List.copyOf(all);
    }

    private static void add(List<Recipe> all, Potion result, List<Offering> own, boolean strong) {
        List<Offering> list = new ArrayList<>();
        list.add(new Offering(ModItems.BLOOD_OF_PREY, strong ? 5 : 3));
        list.add(new Offering(() -> Items.NETHER_WART, 4));
        list.add(new Offering(() -> Items.ROTTEN_FLESH, 16));
        list.addAll(own);
        if (strong) list.add(new Offering(() -> Items.GLOWSTONE_DUST, 16));
        all.add(new Recipe(BloodPotionItem.of(result), List.copyOf(list), 1));
    }

    private static void craft(ServerPlayer p, ServerLevel level, BlockPos pos, Recipe recipe) {
        boolean free = p.getAbilities().instabuild;
        if (!free) {
            for (Offering o : recipe.ingredients()) {
                if (p.getInventory().countItem(o.item().get()) < o.count()) {
                    p.displayClientMessage(Component.translatable("message.mythicweapons.blood_table.missing", o.item().get().getDescription())
                            .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED)), true);
                    level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.6f, 0.5f);
                    return;
                }
            }
            for (Offering o : recipe.ingredients()) take(p, o.item().get(), o.count());
        }
        ItemStack potion = recipe.result().copy();
        if (!p.getInventory().add(potion)) p.drop(potion, false);
        level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 0.6f);
        level.playSound(null, pos, SoundEvents.WARDEN_HEARTBEAT, SoundSource.BLOCKS, 0.8f, 1.3f);
        level.sendParticles(new DustParticleOptions(new org.joml.Vector3f(0.6f, 0f, 0.05f), 1.2f),
                pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.25, 0.2, 0.25, 0);
    }

    private static void take(Player p, Item item, int count) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int n = Math.min(count, s.getCount());
            s.shrink(n);
            count -= n;
        }
    }

}
