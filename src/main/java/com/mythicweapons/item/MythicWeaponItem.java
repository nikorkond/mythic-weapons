package com.mythicweapons.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mythicweapons.Power;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A mythic weapon: two tiers (stats and abilities change), unique-kill counter, upgrade on an anvil
 * (sneak + right click) after {@link #KILLS_TO_UPGRADE} unique kills. Abilities spend {@link Power}.
 */
public abstract class MythicWeaponItem extends SwordItem {
    public static final int KILLS_TO_UPGRADE = 10;
    private static final String TAG_TIER = "MythicTier";
    private static final String TAG_KILLS = "UniqueKills";
    private static final int ABILITY_COOLDOWN = 10;

    /** type: "rmb" (right click), "shift_rmb" (sneak + right click) or "passive". */
    public record Ability(String key, String type, int cost) {}

    private final String id;
    private final float[] damage;
    private final float[] speed;
    private final List<Ability> abilities;

    protected MythicWeaponItem(String id, float[] damage, float[] speed, List<Ability> abilities) {
        super(MythicTier.INSTANCE, (int) damage[0] - 1, speed[0] - 4f,
                new Properties().rarity(Rarity.EPIC).fireResistant());
        this.id = id;
        this.damage = damage;
        this.speed = speed;
        this.abilities = abilities;
    }

    // ---------- tier and kills (stored in the stack's NBT) ----------

    public static int getTier(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getInt(TAG_TIER) >= 2 ? 2 : 1;
    }

    public static int getKills(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getList(TAG_KILLS, Tag.TAG_STRING).size();
    }

    /** Records a kill; returns true when this victim (entity type or player) is new for the weapon. */
    public static boolean addKill(ItemStack stack, String victimKey) {
        CompoundTag tag = stack.getOrCreateTag();
        ListTag list = tag.getList(TAG_KILLS, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            if (list.getString(i).equals(victimKey)) return false;
        }
        list.add(StringTag.valueOf(victimKey));
        tag.put(TAG_KILLS, list);
        return true;
    }

    // ---------- stats ----------

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) return super.getAttributeModifiers(slot, stack);
        int t = getTier(stack) - 1;
        return ImmutableMultimap.<Attribute, AttributeModifier>builder()
                .put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                        damage[t] - 1, AttributeModifier.Operation.ADDITION))
                .put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                        speed[t] - 4, AttributeModifier.Operation.ADDITION))
                .build();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getTier(stack) == 2 || super.isFoil(stack);
    }

    // ---------- abilities ----------

    /** Runs an active ability on the server. Return false to refund its Power (e.g. no target). */
    protected abstract boolean activate(String key, ServerLevel level, ServerPlayer player, ItemStack stack, int tier);

    @Nullable
    private Ability findAbility(String type) {
        for (Ability a : abilities) if (a.type().equals(type)) return a;
        return null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        Ability ability = player.isShiftKeyDown() ? findAbility("shift_rmb") : null;
        if (ability == null) ability = findAbility("rmb");
        if (ability == null) return InteractionResultHolder.pass(stack);
        if (level.isClientSide()) return InteractionResultHolder.success(stack);

        ServerPlayer sp = (ServerPlayer) player;
        if (!Power.tryConsume(sp, ability.cost())) {
            sp.displayClientMessage(Component.translatable("message.mythicweapons.no_power")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!activate(ability.key(), (ServerLevel) level, sp, stack, getTier(stack))) {
            Power.add(sp, ability.cost());
            return InteractionResultHolder.fail(stack);
        }
        sp.getCooldowns().addCooldown(this, ABILITY_COOLDOWN);
        Power.show(sp);
        return InteractionResultHolder.success(stack);
    }

    /** Sneak + right click on an anvil: upgrade to tier II once enough unique kills are collected. */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player == null || !player.isShiftKeyDown()
                || !level.getBlockState(ctx.getClickedPos()).is(BlockTags.ANVIL)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        ItemStack stack = ctx.getItemInHand();
        if (getTier(stack) >= 2) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.already_upgraded")
                    .withStyle(ChatFormatting.GRAY), true);
        } else if (getKills(stack) < KILLS_TO_UPGRADE) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.need_kills",
                    getKills(stack), KILLS_TO_UPGRADE).withStyle(ChatFormatting.RED), true);
        } else {
            stack.getOrCreateTag().putInt(TAG_TIER, 2);
            Vec3 p = ctx.getClickLocation();
            level.playSound(null, p.x, p.y, p.z, SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1f, 0.8f);
            level.playSound(null, p.x, p.y, p.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
            ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.x, p.y + 0.5, p.z, 40, 0.3, 0.5, 0.3, 0.3);
            player.displayClientMessage(Component.translatable("message.mythicweapons.upgraded", stack.getHoverName())
                    .withStyle(ChatFormatting.GOLD), false);
        }
        return InteractionResult.CONSUME;
    }

    // ---------- tooltip ----------

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        int tier = getTier(stack);
        tip.add(Component.translatable("tooltip.mythicweapons.rarity",
                Component.translatable("tooltip.mythicweapons.tier" + tier)).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("item.mythicweapons." + id + ".lore")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        for (Ability a : abilities) {
            boolean passive = a.type().equals("passive");
            MutableComponent line = Component.translatable("tooltip.mythicweapons.key." + a.type())
                    .withStyle(passive ? ChatFormatting.GRAY : ChatFormatting.AQUA)
                    .append(Component.literal(" "))
                    .append(Component.translatable("ability.mythicweapons." + a.key()).withStyle(ChatFormatting.WHITE));
            if (a.cost() > 0) {
                line.append(Component.literal(" "))
                        .append(Component.translatable("tooltip.mythicweapons.cost", a.cost())
                                .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            tip.add(line);
            tip.add(Component.literal("  ")
                    .append(Component.translatable("ability.mythicweapons." + a.key() + ".t" + tier))
                    .withStyle(ChatFormatting.GRAY));
        }
        int kills = getKills(stack);
        if (tier == 2) {
            tip.add(Component.translatable("tooltip.mythicweapons.kills_done", kills).withStyle(ChatFormatting.YELLOW));
        } else if (kills >= KILLS_TO_UPGRADE) {
            tip.add(Component.translatable("tooltip.mythicweapons.upgrade_ready", kills).withStyle(ChatFormatting.GREEN));
        } else {
            tip.add(Component.translatable("tooltip.mythicweapons.kills", kills, KILLS_TO_UPGRADE)
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    // ---------- helpers for abilities ----------

    /** First living entity along the player's view, blocks stop the ray. */
    @Nullable
    protected static LivingEntity rayTarget(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = rayBlockEnd(player, range);
        AABB box = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0);
        Predicate<Entity> filter = e -> e instanceof LivingEntity && e != player && e.isAlive() && !e.isSpectator();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, box, filter);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** Where the player's view ray stops: the first block hit, or the full range. */
    protected static Vec3 rayBlockEnd(ServerPlayer player, double range) {
        BlockHitResult block = rayBlock(player, range);
        return block.getType() == HitResult.Type.MISS
                ? player.getEyePosition().add(player.getLookAngle().scale(range))
                : block.getLocation();
    }

    protected static BlockHitResult rayBlock(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        return player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    protected static void particleLine(ServerLevel level, Vec3 from, Vec3 to, ParticleOptions particle) {
        int steps = Math.max(1, (int) (from.distanceTo(to) * 3));
        Vec3 delta = to.subtract(from);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.add(delta.scale(i / (double) steps));
            level.sendParticles(particle, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    /** Unit vector of the horizontal part of v (or zero). */
    public static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0e-6 ? Vec3.ZERO : f.normalize();
    }
}
