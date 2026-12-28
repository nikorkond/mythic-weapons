package com.mythicweapons.item;

import com.mythicweapons.BloodRingEvent;
import com.mythicweapons.BloodRingPower;
import com.mythicweapons.ModItems;
import com.mythicweapons.MythicWeapons;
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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Blood of Prey: a ring wearer (any tier) or the vessel with full blood (10) and an empty glass bottle in the off hand
 * fills one bottle each second, for one drop of blood. One sip: whoever has the blood gets the drop back, anyone else
 * Regeneration II for 2 s. Stacks to 16; the texture is the Blood Vial's.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public class BloodOfPreyItem extends Item {
    private static final int REGEN_TICKS = 2 * 20, REGEN_AMPLIFIER = 1;
    /** Hunger points for the vessel (2 = one drumstick). */
    private static final int VESSEL_FOOD = 2;

    public BloodOfPreyItem() {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    }

    /** Fills the off hand's empty bottles, one a second, while the blood is full. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        ItemStack off = p.getOffhandItem();
        if (!off.is(Items.GLASS_BOTTLE) || !BloodRingEvent.hasBlood(p) || BloodRingPower.charges(p) < BloodRingPower.MAX_CHARGES) return;
        BloodRingPower.setCharges(p, BloodRingPower.MAX_CHARGES - 1);
        ItemStack filled = new ItemStack(ModItems.BLOOD_OF_PREY.get());
        if (off.getCount() == 1) p.setItemInHand(InteractionHand.OFF_HAND, filled);
        else {
            off.shrink(1);
            if (!p.getInventory().add(filled)) p.drop(filled, false);
        }
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1f, 0.6f);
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
        if (entity instanceof ServerPlayer p && BloodRingEvent.hasBlood(p)) {
            BloodRingPower.setCharges(p, BloodRingPower.charges(p) + 1);
            if (com.mythicweapons.Vessel.is(p)) p.getFoodData().eat(VESSEL_FOOD, 0.3f); // the vessel eats no ordinary food
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 1.4f);
        } else {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_TICKS, REGEN_AMPLIFIER));
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 1f, 0.8f);
        }
        if (entity instanceof ServerPlayer p) p.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
        if (entity instanceof Player p && p.getAbilities().instabuild) return stack;
        stack.shrink(1);
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (stack.isEmpty()) return bottle;
        if (entity instanceof Player p && !p.getInventory().add(bottle)) p.drop(bottle, false);
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        // stirred with Nether Wart in a brewing stand (BloodBrewing): on its way to the Potion of Fury
        Component name = com.mythicweapons.BloodBrewing.thick(stack)
                ? Component.translatable("item.mythicweapons.blood_of_prey.thick", com.mythicweapons.BloodBrewing.apples(stack), com.mythicweapons.BloodBrewing.APPLES_NEEDED)
                : super.getName(stack);
        return name.copy().withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.blood_of_prey.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.mythicweapons.blood_of_prey.drink").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mythicweapons.blood_of_prey.drink_blood").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.mythicweapons.blood_of_prey.drink_vessel").withStyle(ChatFormatting.DARK_RED));
    }
}
