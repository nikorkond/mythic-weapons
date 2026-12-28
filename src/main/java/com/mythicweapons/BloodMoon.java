package com.mythicweapons;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The natural blood moon: every EVERY-th night (the night of day 19, 39, 59... of the overworld), by itself, for
 * everyone. Mobs killed by players may drop Sacrificial Bones and Blood Hearts (BloodRingPower.onDrops), nobody can sleep through it, a player who dies drops their head, and the sky turns red (client/PurgeSky works it out from the
 * time, so it needs no packet). The Purge's own blood moon is apart from this (Purge).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BloodMoon {
    public static final int EVERY = 20;
    private static final long DUSK = 12500L, DAWN = 23000L;
    private static boolean wasUp;

    private BloodMoon() {}

    /** Is the natural blood moon up, by this day time (the overworld's)? */
    public static boolean up(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        return t >= DUSK && t < DAWN && Math.floorDiv(dayTime, 24000L) % EVERY == EVERY - 1;
    }

    public static boolean up(Level level) {
        return level != null && level.dimension() == Level.OVERWORLD && up(level.getDayTime());
    }

    /** -1 while it is up; 0 if it comes tonight; else how many nights until it does. */
    public static long nightsUntil(long dayTime) {
        if (up(dayTime)) return -1;
        long day = Math.floorDiv(dayTime, 24000L);
        if (Math.floorMod(dayTime, 24000L) >= DAWN) day++; // past dawn already: the next night is tomorrow's
        long target = day + Math.floorMod(EVERY - 1 - day, EVERY);
        return target - day;
    }

    /** "The blood moon: in 5 nights" (Polish plural forms: noc / noce / nocy). */
    public static Component describe(long dayTime) {
        long n = nightsUntil(dayTime);
        if (n < 0) return Component.translatable("item.mythicweapons.blood_compass.now");
        if (n == 0) return Component.translatable("item.mythicweapons.blood_compass.tonight");
        String form = n == 1 ? "one" : (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14)) ? "few" : "many";
        return Component.translatable("item.mythicweapons.blood_compass.in." + form, n);
    }

    /** A player who dies while a blood moon is up (this one or the Purge's) leaves their head behind. */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void onPlayerDrops(net.minecraftforge.event.entity.living.LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer dead)) return;
        if (!up(dead.getServer().overworld()) && !Purge.active()) return;
        var head = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
        head.getOrCreateTag().put("SkullOwner", net.minecraft.nbt.NbtUtils.writeGameProfile(new net.minecraft.nbt.CompoundTag(), dead.getGameProfile()));
        var drop = new net.minecraft.world.entity.item.ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.5, dead.getZ(), head);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    /** Rising and setting, told to everyone. */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (level.getGameTime() % 20 != 0) return;
        boolean up = up(level);
        if (up == wasUp) return;
        wasUp = up;
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            p.sendSystemMessage(Component.translatable(up ? "message.mythicweapons.blood_moon.rise" : "message.mythicweapons.blood_moon.set")
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)));
            if (up) p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1f, 0.6f);
        }
    }
}
