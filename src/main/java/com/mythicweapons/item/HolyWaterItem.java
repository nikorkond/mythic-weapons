package com.mythicweapons.item;

import com.mythicweapons.BiblePowers;
import com.mythicweapons.BloodRingEvent;
import com.mythicweapons.BloodRingPower;
import com.mythicweapons.HolyQuest;
import com.mythicweapons.HolyRite;
import com.mythicweapons.ModItems;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.Vessel;
import com.mythicweapons.block.HolyCauldronBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Holy Water in three sizes: right click THE HOLY's statue with a glass bottle, once his first order is done (HolyQuest),
 * for a small one once a day; or make it: each size of the one before, in a cauldron (HolyRite). Drunk it takes away bad effects and heals; thrown
 * (sneaking) it burns the undead and does the same good to the players around. Whoever has the blood (the ring or the
 * heart) is burnt by it either way and loses drops of blood; the heart's own player only burns and gets sick from it (sicken).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public class HolyWaterItem extends Item {
    public static final int BLUE = 0x9EDCEB;
    private static final int REGEN_AMPLIFIER = 1;

    /** regen: seconds when drunk, half of it for players in the splash; hurt: the splash (drunk by the unholy: half); fire: seconds, and + 3 how long a vessel is sick. */
    public enum Size {
        SMALL(4, 4, 2.5, 3, 1), MEDIUM(8, 8, 4, 5, 3), LARGE(16, 12, 6, 8, 5);

        final int regen, hurt, fire, drops;
        final double reach;

        Size(int regen, int hurt, double reach, int fire, int drops) {
            this.regen = regen;
            this.hurt = hurt;
            this.reach = reach;
            this.fire = fire;
            this.drops = drops;
        }
    }

    private final Size size;

    public HolyWaterItem(Size size) {
        super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
        this.size = size;
    }

    // ---------- from the statue ----------

    /** A bottle held to THE HOLY's statue (block/StatueBlock). */
    public static void fill(ServerPlayer p, BlockPos statue, ItemStack bottles) {
        if (BloodRingEvent.hasBlood(p)) {
            refused(p);
            return;
        }
        if (!HolyQuest.served(p)) {
            say(p, "dry");
            return;
        }
        int wait = HolyQuest.waterWait(p);
        if (wait > 0) {
            say(p, "wait", String.format("%d:%02d", wait / 60, wait % 60));
            return;
        }
        HolyQuest.tookWater(p);
        if (!p.getAbilities().instabuild) bottles.shrink(1);
        p.getInventory().placeItemBackInInventory(new ItemStack(ModItems.HOLY_WATER.get(0).get()));
        ServerLevel level = p.serverLevel();
        Vec3 at = p.getEyePosition().add(p.getLookAngle());
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 25, 0.25, 0.25, 0.25, 0.1);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.03);
        level.playSound(null, statue, SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1f, 1.1f);
        level.playSound(null, statue, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.2f);
    }

    private static void say(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.mythicweapons.holy_water." + key, args).withStyle(s -> s.withColor(BLUE).withItalic(true)), true);
    }

    // ---------- into a cauldron ----------

    /** Three of them, for the rite that makes the next size. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        BlockState in = level.getBlockState(pos);
        if (player == null || player.isSecondaryUseActive() || !(in.getBlock() instanceof AbstractCauldronBlock)) return InteractionResult.PASS;
        BlockState out = HolyCauldronBlock.poured(in, size);
        if (out == null) { // another water in it, or full: not drunk by mistake
            if (player instanceof ServerPlayer p) {
                boolean another = in.getBlock() instanceof HolyCauldronBlock && in.getValue(HolyCauldronBlock.WATER).holy() && in.getValue(HolyCauldronBlock.WATER) != HolyCauldronBlock.Water.of(size)
                        && !in.getValue(HolyCauldronBlock.READY);
                if (another) HolyRite.say(p, "other", in.getValue(HolyCauldronBlock.WATER).bottle().getHoverName());
                else HolyCauldronBlock.explain(p, in);
            }
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, out);
            player.setItemInHand(context.getHand(), ItemUtils.createFilledResult(context.getItemInHand(), player, new ItemStack(Items.GLASS_BOTTLE)));
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1f, 1.1f);
            if (player instanceof ServerPlayer p) HolyCauldronBlock.explain(p, out);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---------- drinking and throwing ----------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive()) return ItemUtils.startUsingInstantly(level, player, hand);
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5f,
                0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));
        if (!level.isClientSide) {
            // a vanilla thrown potion that looks like the bottle and has no effects of its own: onImpact does the rest
            ItemStack flying = stack.copyWithCount(1);
            flying.getOrCreateTag().putInt("CustomPotionColor", BLUE);
            ThrownPotion thrown = new ThrownPotion(level, player);
            thrown.setItem(flying);
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), -20f, 0.6f, 1f);
            level.addFreshEntity(thrown);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.isCanceled() || !(event.getProjectile() instanceof ThrownPotion thrown) || !(thrown.getItem().getItem() instanceof HolyWaterItem water)
                || !(thrown.level() instanceof ServerLevel level)) return;
        Size size = water.size;
        double reach = size.reach;
        Vec3 at = event.getRayTraceResult().getLocation();
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.3, at.z, (int) (reach * 8), reach * 0.3, 0.4, reach * 0.3, 0.05);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.3, at.z, (int) (reach * 20), reach * 0.38, 0.3, reach * 0.38, 0.2);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 0.9f);
        float hurt = size.hurt + (thrown.getOwner() instanceof ServerPlayer p && BiblePowers.has(p, "t") ? 2 : 0);
        DamageSource burn = level.damageSources().indirectMagic(thrown, thrown.getOwner());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, reach * 2, reach * 2, reach * 2), e -> e.isAlive() && e.distanceToSqr(at) < reach * reach)) {
            if (unholy(e)) burn(e, burn, hurt, size);
            else if (e instanceof Player) bless(e, size.regen * 10);
        }
    }

    /** The undead, and whoever has the blood of the ring. */
    static boolean unholy(LivingEntity e) {
        return e.getMobType() == MobType.UNDEAD || BloodRingEvent.hasBlood(e);
    }

    /**
     * Holy things do not hurt the player with the heart (Vessel) by themselves: they set them on fire and make them weak
     * and dizzy, and blind, for a short time. False = not such a player, so the usual burn.
     */
    public static boolean sicken(LivingEntity e, int seconds, int fire, boolean blind, @Nullable Entity by) {
        if (!(e instanceof ServerPlayer p) || !Vessel.is(p)) return false;
        if (p.isCreative() || p.isSpectator() || by instanceof Player from && from != p && !from.canHarmPlayer(p)) return true;
        p.setSecondsOnFire(fire);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, seconds * 20));
        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, (seconds + 2) * 20)); // its last seconds hardly show
        if (blind) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, seconds * 20));
        return true;
    }

    /** The gods' statues do not speak to whoever has the blood. */
    public static void refused(ServerPlayer p) {
        touched(p);
        say(p, "blood");
    }

    /** Whoever has the blood touched something holy: the cross, the statue, the cauldron. */
    public static void touched(ServerPlayer p) {
        if (!sicken(p, 3, 2, true, null)) p.hurt(p.damageSources().magic(), 2);
    }

    private static void burn(LivingEntity e, DamageSource source, float amount, Size size) {
        if (sicken(e, size.fire + 3, size.fire, true, source.getEntity())) {
            e.level().playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 0.7f);
            return;
        }
        if (!e.hurt(source, amount)) return; // no harm between friends, in creative...
        e.setSecondsOnFire(size.fire);
        if (e instanceof ServerPlayer p) {
            BloodRingPower.setCharges(p, BloodRingPower.charges(p) - size.drops);
            say(p, "burns");
        }
        e.level().playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    private static void bless(LivingEntity e, int regenTicks) {
        for (MobEffectInstance bad : List.copyOf(e.getActiveEffects())) if (bad.getEffect().getCategory() == MobEffectCategory.HARMFUL) e.removeEffect(bad.getEffect());
        e.clearFire();
        e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, regenTicks, REGEN_AMPLIFIER));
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
        if (unholy(entity)) burn(entity, level.damageSources().magic(), size.hurt / 2f, size);
        else {
            bless(entity, size.regen * 20);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.3f);
        }
        if (entity instanceof ServerPlayer p) p.awardStat(Stats.ITEM_USED.get(this));
        if (!(entity instanceof Player p && p.getAbilities().instabuild)) stack.shrink(1);
        return stack;
    }

    // ---------- looks ----------

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(BLUE));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.holy_water.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.mythicweapons.holy_water.drink", size.regen).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mythicweapons.holy_water.throw", size.hurt / 2).withStyle(ChatFormatting.GRAY));
        if (size != Size.LARGE) tooltip.add(Component.translatable("item.mythicweapons.holy_water.pour").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mythicweapons.holy_water.blood").withStyle(ChatFormatting.RED));
    }
}
