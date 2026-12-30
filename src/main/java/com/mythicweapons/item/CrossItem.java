package com.mythicweapons.item;

import com.mythicweapons.BiblePowers;
import com.mythicweapons.BibleQuests;
import com.mythicweapons.BloodRingEvent;
import com.mythicweapons.CrossScene;
import com.mythicweapons.HolyRite;
import com.mythicweapons.Rank;
import com.mythicweapons.Vessel;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * A cross: hold right click to raise it (client/CrossPose). While it is up, the undead and whoever has the blood (the
 * ring or the heart) are pushed away and slowed; silver and gold also burn them. It wears out by 1 each second.
 * Whoever has the blood cannot raise one: it burns their hand. Next to a cauldron that is ready, it makes Holy Water instead (HolyRite).
 */
public class CrossItem extends Item {
    /** reach: blocks; hurt: damage each second; seconds: how long it lasts. */
    public enum Kind {
        WOODEN(4, 0, 120, Rarity.COMMON), SILVER(6, 2, 400, Rarity.UNCOMMON), GOLDEN(8, 4, 900, Rarity.RARE);

        final int reach, hurt, seconds;
        final Rarity rarity;

        Kind(int reach, int hurt, int seconds, Rarity rarity) {
            this.reach = reach;
            this.hurt = hurt;
            this.seconds = seconds;
            this.rarity = rarity;
        }
    }

    private static final int PUSH_EVERY = 5, HURT_EVERY = 20;

    private final Kind kind;

    public CrossItem(Kind kind) {
        super(new Properties().durability(kind.seconds).rarity(kind.rarity));
        this.kind = kind;
    }

    /** Whoever crafts it needs at least this rank (Rank.onCrafting). */
    public Rank rank() {
        return switch (kind) {
            case WOODEN -> Rank.NONE;
            case SILVER -> Rank.PRIEST;
            case GOLDEN -> Rank.INQUISITOR;
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && BloodRingEvent.hasBlood(player)) {
            HolyWaterItem.touched((ServerPlayer) player);
            if (!Vessel.is(player)) player.setSecondsOnFire(2);
            player.getCooldowns().addCooldown(this, 20);
            player.displayClientMessage(Component.translatable("message.mythicweapons.cross.blood").withStyle(s -> s.withColor(BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        int up = getUseDuration(stack) - left;
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer p)) return;
        if (BloodRingEvent.hasBlood(p)) { // it came to them while the cross was up
            p.stopUsingItem();
            return;
        }
        if (up % PUSH_EVERY != 0) return;
        boolean second = up > 0 && up % HURT_EVERY == 0;
        if (up % (kind == Kind.GOLDEN ? 10 : 20) == 0) { // few and not too near: they must not hide the enemy
            Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(1.6));
            server.sendParticles(kind == Kind.WOODEN ? ParticleTypes.WAX_OFF : ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.5, 0.4, 0.5, 0.01);
        }
        int reach = kind.reach + (BiblePowers.has(p, "r") ? 1 : 0), hurt = kind == Kind.WOODEN && BiblePowers.has(p, "b1") ? 1 : kind.hurt;
        boolean blessing = HolyRite.cross(p, kind, up);
        if (!blessing) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach),
                e -> e != p && e.isAlive() && HolyWaterItem.unholy(e) && e.distanceToSqr(p) < reach * reach && p.hasLineOfSight(e))) {
            if (e instanceof Player other && (other.isCreative() || other.isSpectator() || !p.canHarmPlayer(other))) continue;
            push(p, e, reach);
            BibleQuests.pushed(p, e);
            if (!second || hurt == 0) continue;
            if (HolyWaterItem.sicken(e, 3, 2, kind == Kind.GOLDEN, p)) continue; // the heart's player: only on fire, weak and dizzy
            if (e.hurt(level.damageSources().indirectMagic(p, p), hurt)) e.setSecondsOnFire(2);
        }
        if (second) {
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.7f + kind.ordinal() * 0.25f);
            if (!BiblePowers.has(p, "v") || p.getRandom().nextBoolean()) stack.hurtAndBreak(1, p, broken -> broken.broadcastBreakEvent(p.getUsedItemHand()));
        }
    }

    /** Away from the cross, stronger the closer they are; bosses do not move. */
    private static void push(ServerPlayer p, LivingEntity e, int reach) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false, true));
        if (!e.canChangeDimensions()) return;
        Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1);
        double near = 1 - Math.min(1, away.length() / reach), resist = e.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0 : e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (away.lengthSqr() < 0.001) away = p.getLookAngle().multiply(1, 0, 1);
        Vec3 speed = away.normalize().scale((0.25 + near * 0.55) * (1 - Math.min(1, resist)));
        e.setDeltaMovement(speed.x, e.getDeltaMovement().y, speed.z);
        e.hurtMarked = true;
    }

    /** Without this the cross would dip each second, when it wears. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !before.is(now.getItem());
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // client/CrossPose
    }

    @Override
    public boolean isValidRepairItem(ItemStack cross, ItemStack with) {
        return switch (kind) {
            case WOODEN -> with.is(ItemTags.PLANKS);
            case SILVER -> with.is(Items.IRON_INGOT);
            case GOLDEN -> with.is(Items.GOLD_INGOT);
        };
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new com.mythicweapons.client.CrossPose());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.mythicweapons.cross.hold", kind.reach).withStyle(ChatFormatting.GRAY));
        if (kind.hurt > 0) tooltip.add(Component.translatable("item.mythicweapons.cross.burn", kind.hurt / 2).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(getDescriptionId() + ".bless").withStyle(s -> s.withColor(HolyWaterItem.BLUE)));
        if (kind == Kind.GOLDEN && CrossScene.BY_HIT) tooltip.add(Component.translatable("item.mythicweapons.cross.judge").withStyle(ChatFormatting.GOLD));
        if (kind != Kind.WOODEN) tooltip.add(Component.translatable("item.mythicweapons.cross.rank", rank().title()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mythicweapons.cross.blood").withStyle(ChatFormatting.RED));
    }
}
