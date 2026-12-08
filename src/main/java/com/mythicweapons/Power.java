package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Power: 0..MAX points stored in the player's persistent data; abilities spend it. Kept on the server;
 * every change is sent to the client (client.ClientPower) for the Power bar and the weapon screen.
 */
public final class Power {
    public static final int MAX = 5;
    /** Ticks per regenerated point (20 s). */
    public static final int REGEN_TICKS = 400;
    private static final String KEY = MythicWeapons.MOD_ID + ".power";

    public static int get(Player player) {
        var data = player.getPersistentData();
        return data.contains(KEY) ? data.getInt(KEY) : MAX;
    }

    public static void set(Player player, int value) {
        int clamped = Mth.clamp(value, 0, MAX);
        boolean changed = get(player) != clamped;
        player.getPersistentData().putInt(KEY, clamped);
        if (changed && player instanceof ServerPlayer sp) ModNetwork.sendPower(sp, clamped, regenPhase(sp));
    }

    /** Sends the current Power to the player's client (on login and respawn). */
    public static void sync(ServerPlayer player) {
        ModNetwork.sendPower(player, get(player), regenPhase(player));
    }

    /** Ticks into the current regeneration cycle; a point is regenerated when it wraps to 0 (see ModEvents). */
    private static int regenPhase(ServerPlayer player) {
        return player.tickCount % REGEN_TICKS;
    }


    public static void add(Player player, int delta) {
        set(player, get(player) + delta);
    }

    public static boolean tryConsume(Player player, int cost) {
        int current = get(player);
        if (current < cost) return false;
        set(player, current - cost);
        return true;
    }


    private Power() {}
}
