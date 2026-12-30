package com.mythicweapons;

import com.mythicweapons.item.HolyWaterItem;
import com.mythicweapons.network.BiblePacket;
import com.mythicweapons.network.ModNetwork;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Bible (item/BibleItem) on the server: the player's level, what they bought (BibleSkills) and which two gods are with
 * them. It all belongs to the player (NBT mythicweapons.bible), not to the book: a lost book loses nothing.
 * Click a statue with it: that god's tree. Shift + click: that god is with you, or no longer (only after his order is done, HolyQuest); never more than two, the third
 * takes the place of the one chosen earlier. THE HOLY is always with you. All upgrades can be bought, only the powers of the
 * gods who are with you work.
 * Levels come from quests (BibleQuests); a rank needs a level too (Rank).
 * What the upgrades do: BiblePowers, BibleMiracles.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class Bible {
    private static final String KEY = "mythicweapons.bible";
    public static final int MAX_LEVEL = 99, XP_PER_LEVEL = 300;

    private Bible() {}

    static CompoundTag data(ServerPlayer p) {
        CompoundTag all = p.getPersistentData();
        if (!all.contains(KEY)) all.put(KEY, new CompoundTag());
        return all.getCompound(KEY);
    }

    private static int level(CompoundTag tag) {
        return Math.max(1, tag.getInt("Level"));
    }

    static int level(ServerPlayer p) {
        return level(data(p));
    }

    /** THE HOLY gave it to them once (they may have lost the book since). */
    static boolean has(ServerPlayer p) {
        return data(p).getBoolean("Given");
    }

    private static Set<String> have(CompoundTag tag) {
        Set<String> have = new LinkedHashSet<>();
        for (Tag id : tag.getList("Have", Tag.TAG_STRING)) if (BibleSkills.get(id.getAsString()) != null) have.add(id.getAsString());
        return have;
    }

    /** What they bought from THE HOLY and from the gods who are with them now. */
    static Set<String> working(ServerPlayer p) {
        CompoundTag tag = data(p);
        int[] gods = gods(p);
        Set<String> have = have(tag);
        have.removeIf(id -> {
            int god = BibleSkills.get(id).god();
            return god != 0 && god != gods[0] && god != gods[1];
        });
        return have;
    }

    /** The two gods who are with them, 0 = nobody. Only a god whose order they have done. */
    private static int[] gods(ServerPlayer p) {
        int[] kept = data(p).getIntArray("Gods"), gods = new int[2];
        for (int i = 0; i < 2 && kept.length == 2; i++) if (kept[i] > 0 && HolyQuest.obeyed(p, order(kept[i]))) gods[i] = kept[i];
        return gods;
    }

    private static HolyQuest.God order(int god) {
        return LesserGod.byId(BibleSkills.GODS.get(god)).quest;
    }

    // ---------- opening it ----------

    /** Right click in the air. */
    public static void open(ServerPlayer p) {
        if (BloodRingEvent.hasBlood(p)) HolyWaterItem.refused(p);
        else send(p, BiblePacket.MENU);
    }

    private static void send(ServerPlayer p, int page) {
        BibleQuests.turn(p);
        CompoundTag tag = data(p);
        int[] gods = gods(p);
        ModNetwork.sendBible(p, new BiblePacket(page, tag.getInt("Open"), level(tag), tag.getInt("Xp"), gods[0], gods[1], have(tag),
                Rank.of(p).ordinal(), HolyQuest.progress(p),
                tag.getIntArray("Quests"), BibleQuests.counts(tag), tag.getInt("Claimed"), BibleQuests.minutesLeft(false), BibleQuests.minutesLeft(true)));
    }

    /** Shift + right click in the air: a great power, or the book if they have none. */
    public static void power(ServerPlayer p) {
        if (BloodRingEvent.hasBlood(p) || !BibleMiracles.use(p)) open(p);
    }

    /** The Bible touched a statue. */
    public static void statue(ServerPlayer p, BlockPos pos, int god, boolean shift) {
        if (BloodRingEvent.hasBlood(p)) {
            HolyWaterItem.refused(p);
            return;
        }
        if (!knows(p, god)) {
            LesserGod who = LesserGod.byId(BibleSkills.GODS.get(god));
            p.displayClientMessage(Component.translatable("message.mythicweapons.rank.too_low", name(god), who.needs().title()), true);
            return;
        }
        if (shift) {
            choose(p, pos, god);
            return;
        }
        data(p).putInt("Open", god);
        send(p, BiblePacket.TREE);
    }

    /** THE HOLY knows everyone, the others only from their rank on. */
    private static boolean knows(ServerPlayer p, int god) {
        return god == 0 || Rank.earned(p).atLeast(LesserGod.byId(BibleSkills.GODS.get(god)).needs());
    }

    private static Component name(int god) {
        return Component.translatable("entity.mythicweapons." + BibleSkills.GODS.get(god));
    }

    private static void choose(ServerPlayer p, BlockPos pos, int god) {
        if (god == 0) {
            say(p, Component.translatable("message.mythicweapons.bible.always", name(0)));
            return;
        }
        CompoundTag tag = data(p);
        int[] gods = gods(p);
        for (int i = 0; i < 2; i++) {
            if (gods[i] != god) continue;
            gods[i] = 0;
            tag.putIntArray("Gods", gods);
            BiblePowers.refresh(p);
            say(p, Component.translatable("message.mythicweapons.bible.left", name(god)));
            BloodRingEvent.sound(p, SoundEvents.BEACON_DEACTIVATE, 0.6f, 1.4f, Vec3.ZERO);
            return;
        }
        if (!HolyQuest.obeyed(p, order(god))) {
            say(p, Component.translatable("message.mythicweapons.bible.order", name(god), Component.translatable("quest.mythicweapons.holy." + (order(god).before + 1))));
            return;
        }
        int at = gods[0] == 0 ? 0 : gods[1] == 0 ? 1 : 1 - tag.getInt("Newest"), before = gods[at];
        gods[at] = god;
        tag.putIntArray("Gods", gods);
        tag.putInt("Newest", at);
        BiblePowers.refresh(p);
        say(p, before == 0 ? Component.translatable("message.mythicweapons.bible.chosen", name(god))
                : Component.translatable("message.mythicweapons.bible.instead", name(god), name(before)));
        LesserGod who = LesserGod.byId(BibleSkills.GODS.get(god));
        BloodRingEvent.sound(p, SoundEvents.BEACON_ACTIVATE, 0.6f, 1.5f, Vec3.ZERO);
        BloodRingEvent.sound(p, who.voice, 0.6f, 0.7f, Vec3.ZERO);
        Vec3 c = Vec3.atCenterOf(pos);
        p.serverLevel().sendParticles(who.sparks, c.x, c.y + 0.6, c.z, 30, 0.7, 1, 0.7, 0.03);
        p.serverLevel().sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.6, c.z, 12, 0.7, 1, 0.7, 0.03);
    }

    private static void say(ServerPlayer p, Component text) {
        p.displayClientMessage(text.copy().withStyle(ChatFormatting.GOLD), true);
    }

    // ---------- buying ----------

    /** From the menu (network/BibleBuyPacket). The menu only offers what can be bought, but never trust it. */
    public static void buy(ServerPlayer p, String id) {
        BibleSkills.Skill skill = BibleSkills.get(id);
        if (skill == null || BloodRingEvent.hasBlood(p) || !knows(p, skill.god()) || !holds(p)) return;
        CompoundTag tag = data(p);
        Set<String> have = have(tag);
        if (BibleSkills.status(skill, have, BibleSkills.points(level(tag), have)) == BibleSkills.Status.CAN) {
            ListTag list = tag.getList("Have", Tag.TAG_STRING);
            list.add(StringTag.valueOf(id));
            tag.put("Have", list);
            BiblePowers.refresh(p);
        }
        send(p, BiblePacket.REFRESH);
    }

    private static boolean holds(ServerPlayer p) {
        return p.getInventory().hasAnyMatching(s -> s.is(ModItems.BIBLE.get()));
    }

    // ---------- growing ----------

    /** From the menu (network/BibleClaimPacket): a finished quest was clicked. */
    public static void claim(ServerPlayer p, int quest) {
        if (!holds(p)) return;
        BibleQuests.claim(p, quest);
        send(p, BiblePacket.REFRESH);
    }

    /** Dying never takes any of it. */
    static void addXp(ServerPlayer p, int xp) {
        CompoundTag tag = data(p);
        int before = level(tag), all = tag.getInt("Xp") + xp, level = Math.min(MAX_LEVEL, before + all / XP_PER_LEVEL);
        tag.putInt("Level", level);
        tag.putInt("Xp", level == MAX_LEVEL ? 0 : all % XP_PER_LEVEL);
        if (level == before) return;
        BloodRingEvent.sound(p, SoundEvents.PLAYER_LEVELUP, 0.9f, 0.8f, Vec3.ZERO);
        p.sendSystemMessage(Component.translatable("message.mythicweapons.bible.level_up", level, (level - before) * 2).withStyle(ChatFormatting.GOLD));
        Rank.check(p);
    }

    // ---------- getting the book ----------

    /** THE HOLY gives it with his first order. */
    static void give(ServerPlayer p) {
        if (data(p).getBoolean("Given") || BloodRingEvent.hasBlood(p) || HolyQuest.isNew(p, HolyQuest.God.THE_HOLY)) return;
        data(p).putBoolean("Given", true);
        hand(p);
        p.sendSystemMessage(Component.translatable("message.mythicweapons.bible.given").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
    }

    /** They talk to his statue and do not have it: another one. */
    static void giveAgain(ServerPlayer p) {
        if (data(p).getBoolean("Given") && !BloodRingEvent.hasBlood(p)) hand(p);
    }

    private static void hand(ServerPlayer p) {
        if (!holds(p)) p.getInventory().placeItemBackInInventory(new ItemStack(ModItems.BIBLE.get()));
    }

    // ---------- for testing: /mw bible <level>, /mw rank <rank>, /mw quest reset ----------

    /** A book and at least this level. */
    static void raise(ServerPlayer p, int level) {
        CompoundTag tag = data(p);
        tag.putBoolean("Given", true);
        tag.putInt("Level", Math.max(level, level(tag)));
        hand(p);
    }

    static void forget(ServerPlayer p) {
        p.getPersistentData().remove(KEY);
    }

    /** Exactly this level (and a book). If what they bought costs more than that, it is all given back. Returns the points left. */
    public static int setLevel(ServerPlayer p, int level) {
        CompoundTag tag = data(p);
        tag.putBoolean("Given", true);
        tag.putInt("Level", level);
        tag.putInt("Xp", 0);
        if (BibleSkills.points(level, have(tag)) < 0) tag.remove("Have");
        hand(p);
        Rank.check(p);
        return BibleSkills.points(level, have(tag));
    }

    // ---------- keeping it ----------

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (old.contains(KEY)) event.getEntity().getPersistentData().put(KEY, old.getCompound(KEY).copy());
        if (!event.isWasDeath() && event.getOriginal() instanceof ServerPlayer before && event.getEntity() instanceof ServerPlayer now) BiblePowers.copied(before, now);
    }
}
