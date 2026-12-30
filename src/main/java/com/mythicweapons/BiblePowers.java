package com.mythicweapons;

import com.mythicweapons.item.VoidEdgeItem;
import com.mythicweapons.network.BiblePowersPacket;
import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/**
 * What the upgrades of the Bible do (BibleSkills has the list, lang bible.mythicweapons.skill.ID.text the promises).
 * Only those of THE HOLY and of the two chosen gods work, and none for whoever has the blood. The three powers that are
 * used, not just had (the letter d of three gods), are in BibleMiracles. THE HOLY's own ones are where his things are:
 * item/CrossItem (r, v, and Xiuhtecuhtli's b1), item/HolyWaterItem (t), HolyRite (u).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BiblePowers {
    /** What is known of a player only while they play. Times are the server's ticks. */
    private static final class State {
        Set<String> on = Set.of();
        /** The last blow with a hand: whom, when, and how much of its strength it had. */
        LivingEntity target;
        int struck = -1;
        float strength;
        /** The last time they hurt someone or someone hurt them. */
        int fought = Integer.MIN_VALUE / 2;
        /** Who hurt them, and when last. */
        final Map<UUID, Integer> foes = new HashMap<>();
        float exhaustion = -1;
        int lava;
        final Set<Integer> outlined = new HashSet<>(), behind = new HashSet<>();
        int bell;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final UUID MODIFIER = UUID.fromString("6b1f3c2e-8d4a-4e7b-9a51-b1b1e0000001");
    /** On a creature: the game time until which it sees nobody. */
    private static final String BLIND = "mythicweapons.blindUntil";

    private static final int HUNGRY = 10, DARK = 7, CALM = 100, NEW_FIGHT = 1200, LAVA = 100, HEARING = 8, BEHIND = 7;

    private BiblePowers() {}

    // ---------- which ones work ----------

    /** This upgrade works for them now. */
    public static boolean has(Player p, String id) {
        State state = STATES.get(p.getUUID());
        return state != null && p instanceof ServerPlayer && state.on.contains(id);
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), id -> new State());
    }

    /** Something may have changed (bought, a god chosen, the blood came): the attributes and the client follow. */
    static void refresh(ServerPlayer p) {
        State state = state(p);
        Set<String> on = BloodRingEvent.hasBlood(p) ? Set.of() : Bible.working(p);
        if (on.equals(state.on)) return;
        boolean saw = state.on.contains("b4");
        state.on = Set.copyOf(on);
        apply(p, on);
        send(p);
        if (on.contains("c2")) p.removeEffect(MobEffects.POISON);
        MobEffectInstance blind = p.getEffect(MobEffects.BLINDNESS);
        if (saw && !on.contains("b4") && blind != null) p.connection.send(new ClientboundUpdateMobEffectPacket(p.getId(), blind)); // their game had hidden it
    }

    private static void send(ServerPlayer p) {
        Set<String> on = state(p).on;
        ModNetwork.sendBiblePowers(p, new BiblePowersPacket(on.contains("m2"), on.contains("b4"), BibleSkills.small(on, BibleSkills.DIGGING)));
    }

    /** They are saved with the player, so the extra hearts are still full after a login. */
    private static void apply(ServerPlayer p, Set<String> on) {
        modify(p, Attributes.MAX_HEALTH, BibleSkills.small(on, BibleSkills.HEALTH) * 2, Operation.ADDITION);
        modify(p, Attributes.ATTACK_DAMAGE, BibleSkills.small(on, BibleSkills.STRENGTH), Operation.ADDITION);
        modify(p, Attributes.MOVEMENT_SPEED, BibleSkills.small(on, BibleSkills.SPEED) / 100.0, Operation.MULTIPLY_BASE);
        modify(p, Attributes.ATTACK_SPEED, BibleSkills.small(on, BibleSkills.SPEED) / 100.0, Operation.MULTIPLY_BASE);
        modify(p, Attributes.ARMOR, BibleSkills.small(on, BibleSkills.ARMOR), Operation.ADDITION);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void modify(ServerPlayer p, Attribute attribute, double amount, Operation how) {
        AttributeInstance all = p.getAttribute(attribute);
        if (all == null) return;
        AttributeModifier now = all.getModifier(MODIFIER);
        if (now == null ? amount == 0 : now.getAmount() == amount) return;
        if (now != null) all.removeModifier(MODIFIER);
        if (amount != 0) all.addPermanentModifier(new AttributeModifier(MODIFIER, "mythicweapons:bible", amount, how));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) begin(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        begin(p);
        if (!event.isEndConquered() && !state(p).on.isEmpty()) p.setHealth(p.getMaxHealth());
    }

    /** A new body, or one from the disk: also takes away what does not work any more. */
    private static void begin(ServerPlayer p) {
        STATES.put(p.getUUID(), new State());
        refresh(p);
        apply(p, state(p).on);
        send(p);
    }

    /** Back from the End the body is new, but not healed: its extra hearts are kept too (Bible.onClone). */
    static void copied(ServerPlayer old, ServerPlayer now) {
        apply(now, state(old).on);
        now.setHealth(old.getHealth());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    // ---------- who is an enemy ----------

    /**
     * Monsters (a peaceful enderman is none) and whatever attacks them. Players only if they have the blood, or hurt them
     * in the last ten seconds.
     */
    static boolean foe(ServerPlayer p, LivingEntity e) {
        if (e == p || !e.isAlive()) return false;
        if (e instanceof Player other) {
            if (other.isCreative() || other.isSpectator() || !p.canHarmPlayer(other)) return false;
            Integer last = state(p).foes.get(e.getUUID());
            return BloodRingEvent.hasBlood(e) || last != null && now(p) - last < 200;
        }
        return e instanceof Mob mob && (mob.getTarget() == p || e instanceof Enemy && !(e instanceof NeutralMob));
    }

    static List<LivingEntity> foes(ServerPlayer p, double reach) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach), e -> foe(p, e) && e.distanceToSqr(p) < reach * reach);
    }

    private static int now(ServerPlayer p) {
        return p.getServer().getTickCount();
    }

    // ---------- their blows ----------

    /** The game forgets how strong a blow was before it hurts: remembered here. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof LivingEntity target)) return;
        State state = state(p);
        state.target = target;
        state.struck = now(p);
        state.strength = p.getAttackStrengthScale(0.5f);
    }

    /** Blindness takes the critical hits away, but not from whoever sees through it. */
    @SubscribeEvent
    public static void onCritical(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isVanillaCritical() || !has(p, "b4") || !p.hasEffect(MobEffects.BLINDNESS) || !(event.getTarget() instanceof LivingEntity)
                || p.getAttackStrengthScale(0.5f) <= 0.9f || p.fallDistance <= 0 || p.onGround() || p.onClimbable() || p.isInWater() || p.isPassenger() || p.isSprinting()) return;
        event.setDamageModifier(1.5f);
        event.setResult(Event.Result.ALLOW);
    }

    /** After the weapons' own multipliers (ModEvents). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer p && p != victim) {
            State state = state(p);
            boolean calm = now(p) - state.fought >= CALM;
            state.fought = now(p);
            if (source.getDirectEntity() == p && state.target == victim && state.struck == now(p)) {
                state.target = null; // once for each blow
                blow(event, p, victim, state.strength, calm);
            }
        }
        if (!(victim instanceof ServerPlayer p)) return;
        if (source.is(DamageTypeTags.IS_FIRE) && has(p, "c1")) event.setAmount(event.getAmount() / 2);
        if (!(source.getEntity() instanceof LivingEntity from) || from == p) return;
        State state = state(p);
        state.fought = now(p);
        Integer last = state.foes.put(from.getUUID(), now(p));
        if (has(p, "c3") && (last == null || now(p) - last > NEW_FIGHT)) {
            event.setAmount(event.getAmount() / 2);
            BloodRingEvent.sound(p, SoundEvents.CHAIN_PLACE, 0.7f, 1.4f, Vec3.ZERO);
        }
    }

    private static void blow(LivingHurtEvent event, ServerPlayer p, LivingEntity victim, float strength, boolean calm) {
        int more = 0;
        if (has(p, "m1") && p.isOnFire()) more += 2;
        if (has(p, "b2") && p.getFoodData().getFoodLevel() <= HUNGRY) more += 2;
        if (has(p, "b3") && victim.getHealth() > p.getHealth()) more += 2;
        if (has(p, "s3") && calm) more += 3;
        if (has(p, "l4") && p.level().getMaxLocalRawBrightness(p.blockPosition()) <= DARK) more += 2;
        if (has(p, "n4") && VoidEdgeItem.isBehind(p, victim)) more += 3;
        event.setAmount(event.getAmount() + more * (0.2f + strength * strength * 0.8f)); // a weak blow gets as little of it as of the weapon
        if (has(p, "a1") && p.getRandom().nextFloat() < 0.15f * strength) victim.setSecondsOnFire(4);
        if (has(p, "m4") && p.getRandom().nextFloat() < 0.10f * strength) blind(victim, 3);
    }

    /** What really came through the armour. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getSource().getEntity() instanceof LivingEntity from) || from == p || event.getAmount() <= 0) return;
        if (has(p, "m3")) from.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), p);
        if (has(p, "a3") && !event.getSource().is(DamageTypes.THORNS)) from.hurt(p.damageSources().thorns(p), event.getAmount() * 0.1f);
    }

    /** What does not hurt them at all. */
    @SubscribeEvent
    public static void onAttacked(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (event.getSource().is(DamageTypes.STARVE) && has(p, "d2") || event.getSource().is(DamageTypes.LAVA) && has(p, "n1") && state(p).lava < LAVA) event.setCanceled(true);
    }

    // ---------- arrows ----------

    @SubscribeEvent
    public static void onShot(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() && event.getEntity() instanceof AbstractArrow arrow && !(arrow instanceof ThrownTrident)
                && arrow.getOwner() instanceof ServerPlayer p && has(p, "l1")) arrow.setSecondsOnFire(100);
    }

    /** Back to whoever shot it, as fast as it came. */
    @SubscribeEvent
    public static void onArrow(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || arrow instanceof ThrownTrident || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ServerPlayer p) || !(arrow.getOwner() instanceof LivingEntity from) || from == p || !has(p, "n3")) return;
        if (p.isCreative() || from instanceof Player other && !other.canHarmPlayer(p) || p.getRandom().nextFloat() >= 0.25f) return;
        event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
        Vec3 at = p.position().add(0, p.getBbHeight() * 0.7, 0), way = from.position().add(0, from.getBbHeight() * 0.6, 0).subtract(at);
        double far = way.horizontalDistance();
        Vec3 speed = way.normalize().add(0, far * 0.006, 0).normalize().scale(Math.max(1.6, arrow.getDeltaMovement().length()));
        arrow.setOwner(p);
        arrow.setPos(at.add(way.normalize()));
        arrow.setDeltaMovement(speed);
        arrow.hasImpulse = true;
        arrow.hurtMarked = true;
        p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON, at.x, at.y, at.z, 10, 0.3, 0.3, 0.3, 0.4);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.5f);
    }

    // ---------- blindness ----------

    /** Players get the usual effect; creatures lose sight of whom they were after, and find nobody for as long. */
    static void blind(LivingEntity e, int seconds) {
        if (boss(e)) return;
        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, seconds * 20));
        if (!(e instanceof Mob mob)) return;
        mob.getPersistentData().putLong(BLIND, mob.level().getGameTime() + seconds * 20L);
        mob.setTarget(null);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
        mob.getNavigation().stop();
    }

    static boolean boss(LivingEntity e) {
        return !(e instanceof Player) && (!e.canChangeDimensions() || e.getType().is(net.minecraftforge.common.Tags.EntityTypes.BOSSES));
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && event.getEntity().getPersistentData().getLong(BLIND) > event.getEntity().level().getGameTime()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getLookingEntity() instanceof Enemy && has(p, "c4")) event.modifyVisibility(0.5);
    }

    // ---------- effects ----------

    @SubscribeEvent
    public static void onPoison(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect() == MobEffects.POISON && event.getEntity() instanceof ServerPlayer p && has(p, "c2")) event.setResult(Event.Result.DENY);
    }

    /** MobEffectInstance.duration */
    private static java.lang.reflect.Field duration;

    /** Bad ones last half as long; not those without particles: they belong to the mod's own scenes (a dream, the ring, the stopped heart). */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Added event) {
        MobEffectInstance effect = event.getEffectInstance();
        if (!(event.getEntity() instanceof ServerPlayer p) || !has(p, "n2") || effect.getEffect().getCategory() != MobEffectCategory.HARMFUL
                || !effect.isVisible() || effect.isInfiniteDuration() || effect.getDuration() < 2) return;
        try {
            if (duration == null) duration = ObfuscationReflectionHelper.findField(MobEffectInstance.class, "f_19503_");
            duration.setInt(effect, effect.getDuration() / 2);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------- food ----------

    @SubscribeEvent
    public static void onEat(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !event.getItem().isEdible()) return;
        if (event.getItem().is(Items.BREAD) && has(p, "l2")) p.getFoodData().eat(5, 0.6f);
        if (!has(p, "s2")) return;
        for (ServerPlayer near : p.serverLevel().players()) {
            if (near == p || !near.isAlive() || near.isSpectator() || near.distanceToSqr(p) > 8 * 8 || !near.getFoodData().needsFood() || BloodRingEvent.hasBlood(near)) continue;
            near.getFoodData().eat(2, 0.3f);
            p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, near.getX(), near.getY() + 1.2, near.getZ(), 6, 0.4, 0.4, 0.4, 0);
            BloodRingEvent.sound(near, SoundEvents.GENERIC_EAT, 0.5f, 1.1f, Vec3.ZERO);
        }
    }

    /** The game has no event for getting hungry: every tick, three tenths of what was added are taken back. */
    private static void slowHunger(ServerPlayer p, State state) {
        FoodData food = p.getFoodData();
        float now = food.getExhaustionLevel();
        if (state.exhaustion >= 0 && has(p, "a2")) {
            float more = now - state.exhaustion;
            if (more < -2) more += 4; // a point of food was just paid
            if (more > 0) food.setExhaustion(now = Math.max(0, now - more * 0.3f));
        }
        state.exhaustion = now;
    }

    // ---------- trading ----------

    /** The villager has just made its prices for this player and forgets them afterwards; the screen gets them after this. */
    @SubscribeEvent
    public static void onTrade(PlayerContainerEvent.Open event) {
        if (!(event.getContainer() instanceof MerchantMenu menu) || !(event.getEntity() instanceof ServerPlayer p) || !has(p, "l3")
                || p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(16), v -> v.getTradingPlayer() == p).isEmpty()) return;
        for (MerchantOffer offer : menu.getOffers()) offer.addToSpecialPriceDiff(-Math.round(offer.getCostA().getCount() * 0.2f));
    }

    // ---------- digging ----------

    /** Set by BiblePowersPacket: the player of this game digs so many % faster. */
    public static volatile int clientDigging;

    /** Both sides have to agree on it. */
    @SubscribeEvent
    public static void onDig(PlayerEvent.BreakSpeed event) {
        int more = event.getEntity() instanceof ServerPlayer p ? BibleSkills.small(state(p).on, BibleSkills.DIGGING) : event.getEntity().isLocalPlayer() ? clientDigging : 0;
        if (more > 0) event.setNewSpeed(event.getNewSpeed() * (1 + more / 100f));
    }

    // ---------- all the time ----------

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || !p.isAlive()) return;
        State state = state(p);
        if (p.tickCount % 10 == 0) refresh(p);
        slowHunger(p, state);
        lava(p, state);
        if (p.tickCount % 20 == 3) BibleMiracles.second(p);
        if (p.tickCount % 5 == 0) {
            outline(p, state);
            bell(p, state);
        }
        if (p.tickCount % 80 == 0 && has(p, "d2") && p.isHurt() && p.getFoodData().getFoodLevel() < 18 && p.level().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION)) p.heal(1);
        if (p.tickCount % 60 == 0 && has(p, "s1") && p.isHurt() && campfire(p)) {
            p.heal(2);
            p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, p.getX(), p.getY() + 2.1, p.getZ(), 1, 0.2, 0.1, 0.2, 0);
        }
        if (p.tickCount % 1200 == 0) state.foes.values().removeIf(last -> now(p) - last > NEW_FIGHT);
    }

    private static boolean campfire(ServerPlayer p) {
        BlockPos at = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 2, 4))) {
            BlockState block = p.level().getBlockState(pos);
            if (CampfireBlock.isLitCampfire(block)) return true;
        }
        return false;
    }

    /** Five seconds of it are free; out of it they come back as slowly as they went. */
    private static void lava(ServerPlayer p, State state) {
        if (!has(p, "n1") || !p.isInLava()) {
            if (state.lava > 0) state.lava--;
            return;
        }
        if (state.lava >= LAVA) return;
        p.clearFire();
        if (++state.lava == LAVA) BloodRingEvent.sound(p, SoundEvents.FIRE_EXTINGUISH, 0.8f, 0.7f, Vec3.ZERO);
    }

    /** An outline that only this player sees, around enemies behind a wall. The game sends the true look whenever it changes, so again and again. */
    private static void outline(ServerPlayer p, State state) {
        Set<Integer> now = new HashSet<>();
        if (has(p, "a4")) {
            for (LivingEntity e : foes(p, HEARING)) {
                if (e instanceof Player || p.hasLineOfSight(e)) continue; // players stay hidden
                now.add(e.getId());
                look(p, e, true);
            }
        }
        for (int id : state.outlined) if (!now.contains(id) && p.level().getEntity(id) instanceof LivingEntity e) look(p, e, false);
        state.outlined.clear();
        state.outlined.addAll(now);
    }

    /** The entity's first data value holds its flags; the bit 0x40 is the outline. */
    private static void look(ServerPlayer p, LivingEntity e, boolean outlined) {
        byte flags = 0;
        List<SynchedEntityData.DataValue<?>> data = e.getEntityData().getNonDefaultValues();
        if (data != null) for (SynchedEntityData.DataValue<?> value : data) if (value.id() == 0) flags = (Byte) value.value();
        if (outlined) flags |= 0x40;
        p.connection.send(new ClientboundSetEntityDataPacket(e.getId(), List.of(new SynchedEntityData.DataValue<>(0, EntityDataSerializers.BYTE, flags))));
    }

    /** Once for everyone who comes close behind their back (and whom nothing hides). */
    private static void bell(ServerPlayer p, State state) {
        if (!has(p, "s4")) return;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize(), from = null;
        Set<Integer> now = new HashSet<>();
        for (LivingEntity e : foes(p, BEHIND + 2)) {
            Vec3 way = e.position().subtract(p.position());
            boolean known = state.behind.contains(e.getId()), behind = way.multiply(1, 0, 1).normalize().dot(look) < -0.3;
            if (!behind || !known && way.length() > BEHIND || e instanceof Player || !p.hasLineOfSight(e)) continue;
            now.add(e.getId());
            if (!known) from = way;
        }
        state.behind.clear();
        state.behind.addAll(now);
        if (from == null || now(p) < state.bell) return;
        state.bell = now(p) + 40;
        BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 0.8f, 1.7f, from.normalize().scale(2));
    }
}
