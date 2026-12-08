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
 * A mythic weapon: three tiers (stats and abilities change), unique-kill counter, upgrade on an anvil
 * (sneak + right click) once the next tier's unique kills are reached ({@link #killsForTier}).
 * Abilities spend {@link Power}.
 */
public abstract class MythicWeaponItem extends SwordItem {
    public static final int MAX_TIER = 3;
    /** Unique kills needed to upgrade to tier 2 and tier 3. */
    private static final int[] KILLS_FOR_TIER = {0, 0, 10, 25};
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

    // ---------- description (for the weapon screen) ----------

    public String getWeaponId() {
        return id;
    }

    /** Attack damage shown in game (incl. the player's base 1) at tier 1..3. */
    public float getDamage(int tier) {
        return damage[tier - 1];
    }

    public float getSpeed(int tier) {
        return speed[tier - 1];
    }

    public List<Ability> getAbilities() {
        return abilities;
    }

    // ---------- tier and kills (stored in the stack's NBT) ----------

    public static int getTier(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 1 : Math.max(1, Math.min(MAX_TIER, tag.getInt(TAG_TIER)));
    }

    /** Unique kills needed to reach the given tier (2 or 3). */
    public static int killsForTier(int tier) {
        return KILLS_FOR_TIER[Math.max(1, Math.min(MAX_TIER, tier))];
    }

    /** Picks the value for the tier: a at I, b at II, c at III. */
    protected static float pick(int tier, float a, float b, float c) {
        return tier >= 3 ? c : tier == 2 ? b : a;
    }

    public static int getKills(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getList(TAG_KILLS, Tag.TAG_STRING).size();
    }

    /** Unique victims in the order they were first killed: entity type ids or "player:<uuid>". */
    public static List<String> getVictims(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return List.of();
        ListTag list = tag.getList(TAG_KILLS, Tag.TAG_STRING);
        List<String> out = new java.util.ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) out.add(list.getString(i));
        return out;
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
        return getTier(stack) >= 2 || super.isFoil(stack);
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
        return InteractionResultHolder.success(stack);
    }

    /** Sneak + right click on an anvil: upgrade to the next tier once enough unique kills are collected. */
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
        int tier = getTier(stack);
        if (tier >= MAX_TIER) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.already_upgraded")
                    .withStyle(ChatFormatting.GRAY), true);
        } else if (getKills(stack) < killsForTier(tier + 1)) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.need_kills",
                    getKills(stack), killsForTier(tier + 1)).withStyle(ChatFormatting.RED), true);
        } else {
            stack.getOrCreateTag().putInt(TAG_TIER, tier + 1);
            Vec3 p = ctx.getClickLocation();
            level.playSound(null, p.x, p.y, p.z, SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1f, 0.8f);
            level.playSound(null, p.x, p.y, p.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
            ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.x, p.y + 0.5, p.z, 40, 0.3, 0.5, 0.3, 0.3);
            player.displayClientMessage(Component.translatable("message.mythicweapons.upgraded", stack.getHoverName(),
                            Component.translatable("tooltip.mythicweapons.tier" + (tier + 1)))
                    .withStyle(ChatFormatting.GOLD), false);
        }
        return InteractionResult.CONSUME;
    }

    // ---------- tooltip ----------

    /** The name in the weapon's colour (instead of the rarity's purple). */
    @Override
    public Component getName(ItemStack stack) {
        WeaponTheme t = WeaponTheme.of(id);
        return Component.translatable(getDescriptionId(stack)).withStyle(s -> s.withColor(t.title()));
    }

    /** Hide the vanilla "When in Main Hand" lines: the tooltip shows damage and speed itself. */
    @Override
    public int getDefaultTooltipHideFlags(ItemStack stack) {
        return ItemStack.TooltipPart.MODIFIERS.getMask();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        int tier = getTier(stack);
        WeaponTheme t = WeaponTheme.of(id);
        int tierColor = t.tierColor(tier);

        tip.add(Component.literal("✦".repeat(tier) + " ")
                .append(Component.translatable("tooltip.mythicweapons.rarity",
                        Component.translatable("tooltip.mythicweapons.tier" + tier)))
                .withStyle(s -> s.withColor(tierColor)));
        tip.add(Component.translatable("item.mythicweapons." + id + ".lore")
                .withStyle(s -> s.withColor(t.lore()).withItalic(true)));
        tip.add(Component.translatable("tooltip.mythicweapons.stats",
                        value(formatStat(getDamage(tier))), value(formatStat(getSpeed(tier))))
                .withStyle(s -> s.withColor(t.lore())));
        tip.add(Component.empty());

        for (Ability a : abilities) {
            boolean passive = a.type().equals("passive");
            MutableComponent line = Component.translatable("tooltip.mythicweapons.key." + a.type())
                    .withStyle(s -> s.withColor(passive ? t.lore() : t.accent()))
                    .append(Component.literal(" "))
                    .append(Component.translatable("ability.mythicweapons." + a.key()).withStyle(ChatFormatting.WHITE));
            if (a.cost() > 0) {
                line.append(Component.literal(" " + "◆".repeat(a.cost())).withStyle(s -> s.withColor(t.title())));
            }
            tip.add(line);
            tip.add(Component.literal("  ")
                    .append(Component.translatable("ability.mythicweapons." + a.key() + ".t" + tier))
                    .withStyle(ChatFormatting.GRAY));
        }
        tip.add(Component.empty());

        int kills = getKills(stack);
        if (tier >= MAX_TIER) {
            tip.add(Component.translatable("tooltip.mythicweapons.kills_done", value(String.valueOf(kills)))
                    .withStyle(s -> s.withColor(tierColor)));
        } else {
            int need = killsForTier(tier + 1);
            int filled = Math.min(10, kills * 10 / need);
            MutableComponent bar = Component.empty();
            for (int i = 0; i < 10; i++) { // 10 squares = progress to the next tier
                int c = i < filled ? t.tierColor(tier + 1) : t.dark();
                bar.append(Component.literal("■").withStyle(s -> s.withColor(c)));
            }
            tip.add(Component.translatable("tooltip.mythicweapons.kills", bar,
                            value(Math.min(kills, need) + "/" + need),
                            Component.translatable("tooltip.mythicweapons.tier" + (tier + 1)))
                    .withStyle(s -> s.withColor(t.lore())));
            if (kills >= need) {
                tip.add(Component.translatable("tooltip.mythicweapons.upgrade_ready").withStyle(ChatFormatting.GREEN));
            }
        }
        tip.add(Component.translatable("tooltip.mythicweapons.details",
                Component.keybind("key.mythicweapons.weapon_info")).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component value(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    /** 6 -> "6", 1.1 -> "1.1". */
    public static String formatStat(float v) {
        return v == Math.floor(v) ? String.valueOf((int) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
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
