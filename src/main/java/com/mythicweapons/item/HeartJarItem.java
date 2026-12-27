package com.mythicweapons.item;

import com.mythicweapons.ModItems;
import com.mythicweapons.Vessel;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A jar for the False God's heart (crafted: a glass bottle in 8 Nether stars). Empty: Shift + right click pulls the
 * heart out of the vessel into it, with everything about it (timers in the jar's NBT, Vessel.takeOut). Filled:
 * right click puts it back (Vessel.putIn) and the jar is gone, only into the one it came from (NBT Owner). Held in
 * hand it talks (client/GodSpeech): to its host, and differently to anyone else. Indestructible like the mythic weapons.
 */
public class HeartJarItem extends Item {
    private final boolean filled;

    public HeartJarItem(boolean filled) {
        super(new Item.Properties().stacksTo(1).rarity(filled ? Rarity.EPIC : Rarity.RARE).fireResistant());
        this.filled = filled;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!filled && !player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (level.isClientSide || !(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
        if (!filled) {
            if (!Vessel.is(p)) {
                say(p, "message.mythicweapons.heart_jar.nothing");
                return InteractionResultHolder.fail(stack);
            }
            ItemStack jar = new ItemStack(ModItems.HEART_JAR_FILLED.get());
            jar.setTag(Vessel.takeOut(p));
            jar.getTag().putUUID(KEY_OWNER, p.getUUID());
            jar.getTag().putString(KEY_OWNER_NAME, p.getGameProfile().getName());
            say(p, "message.mythicweapons.heart_jar.out");
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2f, 0.5f);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.PLAYERS, 1f, 0.6f);
            return InteractionResultHolder.consume(jar);
        }
        if (!isOwner(stack, p)) {
            say(p, "message.mythicweapons.heart_jar.not_yours");
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.4f);
            return InteractionResultHolder.fail(stack);
        }
        if (Vessel.is(p)) {
            say(p, "message.mythicweapons.heart_jar.full");
            return InteractionResultHolder.fail(stack);
        }
        Vessel.putIn(p, stack.getTag());
        say(p, "message.mythicweapons.heart_jar.in");
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.7f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2f, 0.5f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_CELEBRATE, SoundSource.PLAYERS, 0.7f, 0.45f);
        return InteractionResultHolder.consume(ItemStack.EMPTY);
    }

    public static final String KEY_OWNER = "Owner", KEY_OWNER_NAME = "OwnerName";
    /** God lines (falsegod.mythicweapons.line.N) the jar says in hand: to its host, and to anyone else. */
    private static final int[] HOST_LINES = {45, 46, 47, 48, 49, 50}, STRANGER_LINES = {51, 52, 53, 54, 55, 56};
    private static final int TALK_EVERY = 240;

    /** No owner (a jar from the creative tab or a command): anyone may take it. */
    private static boolean isOwner(ItemStack stack, Player p) {
        return !stack.hasTag() || !stack.getTag().hasUUID(KEY_OWNER) || stack.getTag().getUUID(KEY_OWNER).equals(p.getUUID());
    }

    /** Held in either hand, the heart talks now and then, and beats. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!filled || level.isClientSide || !(entity instanceof ServerPlayer p)) return;
        if (!selected && p.getOffhandItem() != stack) return;
        long t = level.getGameTime() + (p.getUUID().hashCode() & 0xff);
        if (t % 40 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.4f, 0.6f);
        if (t % TALK_EVERY != 0) return;
        int[] lines = isOwner(stack, p) ? HOST_LINES : STRANGER_LINES;
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -7, lines[p.getRandom().nextInt(lines.length)]);
    }

    private static void say(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key).withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)), true);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return filled;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        String key = filled ? "item.mythicweapons.heart_jar_filled" : "item.mythicweapons.heart_jar";
        tip.add(Component.translatable(key + ".look").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
        tip.add(Component.translatable(key + ".use").withStyle(s -> s.withColor(0xD04040)));
        if (filled && stack.hasTag() && stack.getTag().contains(KEY_OWNER_NAME)) {
            tip.add(Component.translatable("item.mythicweapons.heart_jar_filled.owner", stack.getTag().getString(KEY_OWNER_NAME))
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    // indestructible, like the mythic weapons

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canBeHurtBy(DamageSource source) {
        return false;
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        return MythicWeaponItem.guardDropped(entity);
    }
}
