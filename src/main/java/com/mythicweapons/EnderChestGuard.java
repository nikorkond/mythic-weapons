package com.mythicweapons;

import com.mythicweapons.item.MythicWeaponItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Mythic weapons cannot go into an ender chest, not even inside a shulker box or bundle.
 * The ender chest's slots are swapped for ones that refuse them (click, shift-click, number keys, dragging).
 * Server side here; the client does the same in {@code client/ClientEvents} so the item does not flicker.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class EnderChestGuard {
    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (event.getContainer() instanceof ChestMenu menu && menu.getContainer() instanceof PlayerEnderChestContainer) {
            protect(menu);
        }
    }

    /** Replaces every non-player-inventory slot of the menu with one that refuses mythic weapons. */
    public static void protect(AbstractContainerMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot old = menu.slots.get(i);
            if (old.container instanceof Inventory || old instanceof NoWeaponSlot) continue;
            NoWeaponSlot slot = new NoWeaponSlot(old);
            slot.index = old.index;
            menu.slots.set(i, slot);
        }
    }

    /** The stack is a mythic weapon or a container item (shulker box, bundle, backpack) holding one. */
    public static boolean holdsWeapon(ItemStack stack) {
        return holdsWeaponNbt(stack) || handlerHoldsWeapon(stack, 0);
    }

    /** Backpacks and modded pouches keep their items behind an item handler, not in NBT. */
    private static boolean handlerHoldsWeapon(ItemStack stack, int depth) {
        if (depth > 3 || stack.isEmpty() || stack.getItem() instanceof MythicWeaponItem) return false;
        return stack.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).map(h -> {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack in = h.getStackInSlot(i);
                if (in.getItem() instanceof MythicWeaponItem || holdsWeaponNbt(in) || handlerHoldsWeapon(in, depth + 1)) return true;
            }
            return false;
        }).orElse(false);
    }

    /** The stack is a mythic weapon, or holds one in its NBT (shulker box, bundle). */
    public static boolean holdsWeaponNbt(ItemStack stack) {
        if (stack.getItem() instanceof MythicWeaponItem) return true;
        CompoundTag tag = stack.getTag();
        if (tag == null) return false;
        if (tag.getCompound("BlockEntityTag").contains("Items", Tag.TAG_LIST)
                && listHoldsWeapon(tag.getCompound("BlockEntityTag").getList("Items", Tag.TAG_COMPOUND))) {
            return true;
        }
        return tag.contains("Items", Tag.TAG_LIST) && listHoldsWeapon(tag.getList("Items", Tag.TAG_COMPOUND));
    }

    private static boolean listHoldsWeapon(ListTag items) {
        for (int i = 0; i < items.size(); i++) {
            if (holdsWeaponNbt(ItemStack.of(items.getCompound(i)))) return true;
        }
        return false;
    }

    private static final class NoWeaponSlot extends Slot {
        NoWeaponSlot(Slot old) {
            super(old.container, old.getContainerSlot(), old.x, old.y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !holdsWeapon(stack) && super.mayPlace(stack);
        }
    }

    private EnderChestGuard() {}
}
