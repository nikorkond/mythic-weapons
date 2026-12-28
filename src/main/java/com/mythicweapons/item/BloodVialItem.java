package com.mythicweapons.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A Blood Vial: the blood of a ring wearer slain during the Purge, for whoever killed them. 7 sips (NBT Uses, no tag =
 * full); each gives Strength IV for 1.5 minutes. The last one leaves an empty glass bottle.
 */
public class BloodVialItem extends Item {
    public static final int MAX_USES = 7;
    private static final int STRENGTH_TICKS = 90 * 20, STRENGTH_AMPLIFIER = 3;

    public BloodVialItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    public static ItemStack filled() {
        ItemStack stack = new ItemStack(com.mythicweapons.ModItems.BLOOD_VIAL.get());
        stack.getOrCreateTag().putInt("Uses", MAX_USES);
        return stack;
    }

    /** A vial with only some sips (the altar trial's: 1). */
    public static ItemStack filled(int uses) {
        ItemStack stack = filled();
        stack.getOrCreateTag().putInt("Uses", Math.max(1, Math.min(MAX_USES, uses)));
        return stack;
    }

    public static int uses(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("Uses") ? Math.min(MAX_USES, stack.getTag().getInt("Uses")) : MAX_USES; // vials from when it was 20 hold 7 at most
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide) return stack;
        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, STRENGTH_TICKS, STRENGTH_AMPLIFIER));
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 1.2f);
        if (entity instanceof ServerPlayer p) p.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
        if (entity instanceof Player p && p.getAbilities().instabuild) return stack;
        int left = uses(stack) - 1;
        if (left > 0) {
            stack.getOrCreateTag().putInt("Uses", left);
            return stack;
        }
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return uses(stack) < MAX_USES;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * uses(stack) / MAX_USES);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BloodRingItem.BLOOD_RED;
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.blood_vial.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.mythicweapons.blood_vial.drink").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mythicweapons.blood_vial.uses", uses(stack), MAX_USES).withStyle(ChatFormatting.RED));
    }
}
