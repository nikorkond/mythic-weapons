package com.mythicweapons;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * How the wearer learns what the Blood Ring does: the ring itself tells them at the right moments (red lines scattered
 * over the screen like the whispers, and in chat to reread), and the diary of the ring's last wearer, lying near home when they wake there, tells all of tier I and
 * the Purge. Each hint once per player (persistent data, kept over death), except "full", every time the blood fills up.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class RingHints {
    private static final String KEY = "mythicweapons.ringHints";
    private static final int WORN = 1, FIRST_DROP = 2, TIER_II = 4;
    /** The hints' names, in the order of their codes (packet -11: name index * 16 + line). */
    private static final String[] NAMES = {"worn", "first_drop", "full", "tier_two"};
    /** Lines in lang: ring.mythicweapons.hint.<name>.1 .. n. */
    private static final int WORN_LINES = 4, FIRST_DROP_LINES = 2, FULL_LINES = 2, TIER_II_LINES = 2;
    /** Pages in lang: book.mythicweapons.diary.page.1 .. PAGES. */
    private static final int PAGES = 10;
    /** Between two lines of one hint, in ticks. */
    private static final int GAP = 140;

    private RingHints() {}

    /**
     * The ring was just put on (BloodRingEvent): the player is sent home after homeTicks; a moment later the diary
     * lies on the ground a few blocks from them, and the ring speaks.
     */
    public static void ringTaken(ServerPlayer p, int homeTicks) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        Fx.later(homeTicks + 5, () -> BloodRingEvent.withPlayer(server, id, RingHints::dropDiaryNear));
        once(p, WORN, "worn", WORN_LINES, homeTicks + 60);
    }

    /** The diary on the ground 3-5 blocks away, on a floor with room for it; if there is none around, at the player's feet. */
    private static void dropDiaryNear(ServerPlayer p) {
        net.minecraft.server.level.ServerLevel level = p.serverLevel();
        net.minecraft.util.RandomSource rnd = p.getRandom();
        net.minecraft.core.BlockPos feet = p.blockPosition();
        net.minecraft.world.phys.Vec3 at = null;
        for (int tries = 0; tries < 24 && at == null; tries++) {
            double angle = rnd.nextDouble() * Math.PI * 2, dist = 3 + rnd.nextDouble() * 2;
            int x = feet.getX() + (int) Math.round(Math.cos(angle) * dist), z = feet.getZ() + (int) Math.round(Math.sin(angle) * dist);
            for (int dy = 2; dy >= -3; dy--) {
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, feet.getY() + dy, z);
                net.minecraft.core.BlockPos below = pos.below();
                if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                        && level.getFluidState(pos).isEmpty()
                        && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                        && level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP)) {
                    at = net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0, 0.05, 0);
                    break;
                }
            }
        }
        if (at == null) at = p.position();
        net.minecraft.world.entity.item.ItemEntity book = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, diary(), 0, 0, 0);
        book.setPickUpDelay(20);
        book.setUnlimitedLifetime(); // waits for them as long as it takes
        level.addFreshEntity(book);
    }

    /** A kill gave a blood charge (BloodRingPower.onKill). */
    public static void charged(ServerPlayer p, int before, int now, int tier) {
        if (before == 0) once(p, FIRST_DROP, "first_drop", FIRST_DROP_LINES, 10);
        if (now >= BloodRingPower.MAX_CHARGES && tier == 1 && !Purge.active() && BloodRingEvent.wearsRing(p)) {
            // at most once in 10 minutes: Blood Rage spends a drop and the next kill fills it up again
            CompoundTag data = p.getPersistentData();
            long time = p.serverLevel().getGameTime();
            if (data.contains(KEY_FULL_AT) && time - data.getLong(KEY_FULL_AT) < FULL_EVERY && time >= data.getLong(KEY_FULL_AT)) return;
            data.putLong(KEY_FULL_AT, time);
            say(p, "full", FULL_LINES, 10);
        }
    }

    private static final String KEY_FULL_AT = "mythicweapons.ringHints.fullAt";
    private static final long FULL_EVERY = 10 * 60 * 20;

    /** The Purge is done, the ring is tier II (Purge.ritual). */
    public static void tierTwo(ServerPlayer p) {
        once(p, TIER_II, "tier_two", TIER_II_LINES, 80);
    }

    private static void once(ServerPlayer p, int bit, String name, int lines, int delay) {
        CompoundTag data = p.getPersistentData();
        int shown = data.getInt(KEY);
        if ((shown & bit) != 0) return;
        data.putInt(KEY, shown | bit);
        say(p, name, lines, delay);
    }

    /** The lines one after another; each only if the player is still online. */
    private static void say(ServerPlayer p, String name, int lines, int delay) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        int index = java.util.Arrays.asList(NAMES).indexOf(name);
        for (int i = 1; i <= lines; i++) {
            int code = index * 16 + i;
            Fx.later(delay + (i - 1) * GAP, () -> BloodRingEvent.withPlayer(server, id, pl -> line(pl, code)));
        }
    }

    /** The lang key of a hint code (both sides). */
    public static String key(int code) {
        int index = code >> 4;
        return "ring.mythicweapons.hint." + (index >= 0 && index < NAMES.length ? NAMES[index] : NAMES[0]) + "." + (code & 15);
    }

    /** Scattered over the screen like the whispers (client/WhisperOverlay.hint); the client also keeps it in chat, seen only when chat is opened. */
    private static void line(ServerPlayer p, int code) {
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -11, code);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.7f, 0.5f);
    }

    private static final net.minecraft.resources.ResourceLocation ENCHANTING_SCRIPT = new net.minecraft.resources.ResourceLocation("minecraft", "alt");

    /** The last wearer's diary: a written book whose pages are translated on the reader's side, written in riddles and in the enchanting script. */
    public static ItemStack diary() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Diary");
        tag.putString("author", "?");
        tag.putInt("generation", 3); // "tattered": cannot be copied
        ListTag pages = new ListTag();
        for (int i = 1; i <= PAGES; i++) {
            // in the enchanting table's script (the game's own "alt" font): it has to be deciphered; letters only, no diacritics in lang
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable("book.mythicweapons.diary.page." + i)
                    .withStyle(s -> s.withFont(ENCHANTING_SCRIPT)))));
        }
        tag.put("pages", pages);
        tag.putBoolean("resolved", true);
        book.setHoverName(Component.translatable("book.mythicweapons.diary")
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(false)));
        return book;
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData(), now = event.getEntity().getPersistentData();
        if (old.getInt(KEY) != 0) now.putInt(KEY, old.getInt(KEY));
        if (old.contains(KEY_FULL_AT)) now.putLong(KEY_FULL_AT, old.getLong(KEY_FULL_AT));
    }
}
