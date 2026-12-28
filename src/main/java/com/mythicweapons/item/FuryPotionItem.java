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
 * Potion of Fury: brewed in an ordinary brewing stand (BloodBrewing): Blood of Prey, then Nether Wart, then a Golden
 * Apple. Strength III for 30 s, and Blindness for 15 s. Not a vanilla potion: anyone can drink it.
 * Potion of Fury II (NBT Tier 2, enchantment glint): the Potion of Fury brewed with an Enchanted Golden Apple;
 * Strength IV instead of III. Either brewed with Gunpowder: the splash one (NBT Splash), thrown like a splash potion,
 * the same effects on everyone it hits (a vanilla ThrownPotion carrying them as custom effects).
 */
public class FuryPotionItem extends Item {
    private static final int STRENGTH_TICKS = 30 * 20, STRENGTH_AMPLIFIER = 2, BLIND_TICKS = 15 * 20, BLIND_TICKS_2 = 22 * 20;
    private static final String TIER = "Tier", SPLASH = "Splash";
    private static final int GOLD = 0xE0B020;

    private static int blindTicks(ItemStack stack) {
        return tier(stack) == 2 ? BLIND_TICKS_2 : BLIND_TICKS;
    }

    public static boolean splash(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(SPLASH);
    }

    /** The same potion, to throw. */
    public static ItemStack toSplash(ItemStack in) {
        ItemStack out = in.copyWithCount(1);
        out.getOrCreateTag().putBoolean(SPLASH, true);
        return out;
    }

    private static java.util.List<MobEffectInstance> effects(ItemStack stack) {
        return java.util.List.of(new MobEffectInstance(MobEffects.DAMAGE_BOOST, STRENGTH_TICKS, STRENGTH_AMPLIFIER + tier(stack) - 1),
                new MobEffectInstance(MobEffects.BLINDNESS, blindTicks(stack), 0));
    }

    public static int tier(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getInt(TIER) == 2 ? 2 : 1;
    }

    /** Fury II, keeping whether it is the splash one. */
    public static ItemStack second(ItemStack in) {
        ItemStack stack = new ItemStack(com.mythicweapons.ModItems.FURY_POTION.get());
        stack.getOrCreateTag().putInt(TIER, 2);
        if (splash(in)) stack.getTag().putBoolean(SPLASH, true);
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return tier(stack) == 2 || super.isFoil(stack);
    }

    public FuryPotionItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!splash(stack)) return ItemUtils.startUsingInstantly(level, player, hand);
        // thrown: a vanilla splash potion in the air, carrying the fury's effects in gold
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5f,
                0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));
        if (!level.isClientSide) {
            ItemStack flying = net.minecraft.world.item.alchemy.PotionUtils.setCustomEffects(new ItemStack(Items.SPLASH_POTION), effects(stack));
            flying.getOrCreateTag().putInt("CustomPotionColor", GOLD);
            net.minecraft.world.entity.projectile.ThrownPotion thrown = new net.minecraft.world.entity.projectile.ThrownPotion(level, player);
            thrown.setItem(flying);
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), -20f, 0.5f, 1f);
            level.addFreshEntity(thrown);
        }
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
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
        for (MobEffectInstance e : effects(stack)) entity.addEffect(e);
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.6f, 1.3f);
        if (entity instanceof ServerPlayer p) p.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
        if (entity instanceof Player p && p.getAbilities().instabuild) return stack;
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    @Override
    public Component getName(ItemStack stack) {
        String key = "item.mythicweapons.fury_potion" + (splash(stack) ? ".splash" : "") + (tier(stack) == 2 ? ".2" : "");
        return Component.translatable(key).withStyle(s -> s.withColor(GOLD));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.fury_potion.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable(tier(stack) == 2 ? "item.mythicweapons.fury_potion.strength.2" : "item.mythicweapons.fury_potion.strength").withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.translatable("item.mythicweapons.fury_potion.blind", String.format("0:%02d", blindTicks(stack) / 20)).withStyle(ChatFormatting.RED));
    }
}
