package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Per-ability cooldowns, kept on the server in the player's persistent data as the game time each
 * ability is ready again (so they survive relogging). Every new cooldown is sent to the client
 * (client.ClientCooldowns) for the hotbar overlay and the weapon screen.
 */
public final class AbilityCooldowns {
    private static final String KEY = MythicWeapons.MOD_ID + ".cooldowns";

    private static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(KEY, Tag.TAG_COMPOUND)) root.put(KEY, new CompoundTag());
        return root.getCompound(KEY);
    }

    /** Ticks until the ability can be used again (0 = ready). */
    public static int remaining(Player player, String ability) {
        CompoundTag tag = data(player).getCompound(ability);
        long left = tag.getLong("end") - player.level().getGameTime();
        return left > 0 ? (int) left : 0;
    }

    public static void start(ServerPlayer player, String ability, int ticks) {
        if (ticks <= 0) return;
        CompoundTag tag = new CompoundTag();
        tag.putLong("end", player.level().getGameTime() + ticks);
        tag.putInt("total", ticks);
        data(player).put(ability, tag);
        ModNetwork.sendCooldown(player, ability, ticks, ticks);
    }

    /** Sends every running cooldown to the player's client (on login and respawn). */
    public static void sync(ServerPlayer player) {
        CompoundTag all = data(player);
        for (String ability : all.getAllKeys()) {
            int left = remaining(player, ability);
            if (left > 0) ModNetwork.sendCooldown(player, ability, left, all.getCompound(ability).getInt("total"));
        }
    }

    /** Copies the cooldowns to the new player entity after death or returning from the End. */
    public static void copy(Player from, Player to) {
        CompoundTag root = from.getPersistentData();
        if (root.contains(KEY, Tag.TAG_COMPOUND)) to.getPersistentData().put(KEY, root.getCompound(KEY).copy());
    }

    private AbilityCooldowns() {}
}
