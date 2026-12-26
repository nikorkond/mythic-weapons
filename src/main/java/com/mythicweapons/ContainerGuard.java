package com.mythicweapons;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.PlayerArmorInvWrapper;
import net.minecraftforge.items.wrapper.PlayerInvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.wrapper.PlayerOffhandInvWrapper;

/**
 * Mythic weapons may be stored only in chests and barrels: every other container, modded ones too, gives them back.
 * <ul>
 * <li>An open menu (any mod's) that is not a chest/barrel: a weapon put into it goes straight back to the player.</li>
 * <li>Every 2 s, block entities and container entities near players (hoppers, furnaces, shulkers, modded storage,
 *     hopper minecarts...) spit out any weapon they hold, beside the block.</li>
 * <li>A weapon picked up from the ground goes to the main inventory, not into a backpack.</li>
 * <li>A dropped weapon does not stay on top of a hopper.</li>
 * </ul>
 * Work tables whose slots empty when closed (crafting, anvil, grindstone...) are left alone.
 * The ender chest additionally refuses weapons outright, see {@link EnderChestGuard}.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class ContainerGuard {
    private static final int SCAN_EVERY = 40, SCAN_CHUNKS = 4;

    // ---- allowed storage ----

    private static boolean allowedStorage(Object container) {
        if (container instanceof CompoundContainer c) return true; // double chest
        return container instanceof ChestBlockEntity || container instanceof BarrelBlockEntity;
    }

    /** Menus whose slots don't keep items (they go back when closed), and chest/barrel menus. */
    private static boolean menuAllowed(AbstractContainerMenu menu) {
        if (menu instanceof ChestMenu chest) return allowedStorage(chest.getContainer());
        return menu instanceof CraftingMenu || menu instanceof ItemCombinerMenu || menu instanceof GrindstoneMenu
                || menu instanceof StonecutterMenu || menu instanceof EnchantmentMenu || menu instanceof CartographyTableMenu
                || menu instanceof LoomMenu || menu instanceof MerchantMenu || menu instanceof BeaconMenu;
    }

    private static boolean isPlayerSlot(Slot slot) {
        if (slot.container instanceof Inventory) return true;
        if (slot instanceof SlotItemHandler s) {
            IItemHandler h = s.getItemHandler();
            return h instanceof PlayerInvWrapper || h instanceof PlayerMainInvWrapper
                    || h instanceof PlayerArmorInvWrapper || h instanceof PlayerOffhandInvWrapper;
        }
        return false;
    }

    // ---- open menus ----

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu || menuAllowed(menu)) return;
        boolean moved = false;
        for (Slot slot : menu.slots) {
            if (isPlayerSlot(slot)) continue;
            ItemStack in = slot.getItem();
            if (in.isEmpty() || !EnderChestGuard.holdsWeapon(in)) continue;
            ItemStack taken = slot.remove(in.getCount());
            if (taken.isEmpty()) { taken = in.copy(); slot.set(ItemStack.EMPTY); }
            slot.setChanged();
            giveBack(player, taken);
            moved = true;
        }
        if (moved) {
            menu.broadcastChanges();
            player.displayClientMessage(Component.translatable("message.mythicweapons.container_refused")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    private static void giveBack(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false);
    }

    // ---- block entities and container entities near players ----

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        if (level.getGameTime() % SCAN_EVERY != 0 || level.players().isEmpty()) return;
        Set<Long> seen = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            ChunkPos c = p.chunkPosition();
            for (int dx = -SCAN_CHUNKS; dx <= SCAN_CHUNKS; dx++) {
                for (int dz = -SCAN_CHUNKS; dz <= SCAN_CHUNKS; dz++) {
                    if (!seen.add(ChunkPos.asLong(c.x + dx, c.z + dz))) continue;
                    LevelChunk chunk = level.getChunkSource().getChunkNow(c.x + dx, c.z + dz);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values().toArray(BlockEntity[]::new)) sweep(level, be);
                }
            }
            double r = SCAN_CHUNKS * 16;
            for (Entity e : level.getEntities((Entity) null, new AABB(p.blockPosition()).inflate(r),
                    e -> e instanceof Container && !(e instanceof Player))) {
                sweepContainer(level, (Container) e, e.blockPosition(), e);
            }
        }
    }

    private static void sweep(ServerLevel level, BlockEntity be) {
        if (be.isRemoved() || allowedStorage(be)) return;
        if (be instanceof Container c) {
            sweepContainer(level, c, be.getBlockPos(), null);
            return;
        }
        be.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(h -> {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack in = h.getStackInSlot(i);
                if (in.isEmpty() || !EnderChestGuard.holdsWeapon(in)) continue;
                ItemStack out = h.extractItem(i, in.getCount(), false);
                if (!out.isEmpty()) eject(level, be.getBlockPos(), out);
            }
        });
    }

    private static void sweepContainer(ServerLevel level, Container c, BlockPos pos, Entity owner) {
        boolean changed = false;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack in = c.getItem(i);
            if (in.isEmpty() || !EnderChestGuard.holdsWeapon(in)) continue;
            c.setItem(i, ItemStack.EMPTY);
            eject(level, pos, in);
            changed = true;
        }
        if (changed) c.setChanged();
    }

    /** Drops the weapon on a free spot beside the block (not on top, so a hopper can't take it again). */
    private static void eject(ServerLevel level, BlockPos pos, ItemStack stack) {
        BlockPos at = freeSpotBeside(level, pos);
        ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, stack, 0, 0.1, 0);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    private static BlockPos freeSpotBeside(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = pos.relative(d);
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && !(level.getBlockState(p.below()).getBlock() instanceof HopperBlock)) return p;
        }
        return pos.above();
    }

    /** A dropped weapon lying on (or falling into) a hopper is moved off it. */
    public static void awayFromHopper(ServerLevel level, ItemEntity item) {
        BlockPos at = item.blockPosition();
        BlockPos hopper = level.getBlockState(at).getBlock() instanceof HopperBlock ? at
                : level.getBlockState(at.below()).getBlock() instanceof HopperBlock ? at.below() : null;
        if (hopper == null) return;
        BlockPos to = freeSpotBeside(level, hopper.above());
        if (to.equals(hopper.above().above())) return; // boxed in: leave it
        item.setPos(to.getX() + 0.5, to.getY() + 0.1, to.getZ() + 0.5);
        item.setDeltaMovement(0, 0, 0);
    }

    // ---- picking up: main inventory, never a backpack ----

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPickup(EntityItemPickupEvent event) {
        ItemEntity item = event.getItem();
        ItemStack stack = item.getItem();
        if (!EnderChestGuard.holdsWeapon(stack)) return;
        Player player = event.getEntity();
        int count = stack.getCount();
        ItemStack copy = stack.copy();
        if (player.getInventory().add(copy)) {
            player.take(item, count);
            item.discard();
        } else {
            item.setItem(copy); // whatever did not fit stays on the ground
        }
        event.setCanceled(true);
    }

    private ContainerGuard() {}
}
