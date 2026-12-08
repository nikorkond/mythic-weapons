package com.mythicweapons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** Power: 0..MAX points stored in the player's persistent data; abilities spend it. Server side only. */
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
        player.getPersistentData().putInt(KEY, Mth.clamp(value, 0, MAX));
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

    /** Shows the Power bar above the hotbar (action bar). */
    public static void show(ServerPlayer player) {
        int value = get(player);
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < MAX; i++) bar.append(i < value ? '◆' : '◇');
        player.displayClientMessage(Component.translatable("hud.mythicweapons.power")
                .append(" " + bar)
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    private Power() {}
}
