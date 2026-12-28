package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The player the False God got out into (FalseGod.escape; player NBT mythicweapons.escaped), his heart the first one
 * on the left (client/CorruptedHeart):
 * 1. he does not let his vessel die: a death becomes one heart and 5 s of blood frenzy, once every 10 minutes;
 * 2. he is hungry: 20 minutes without a kill and the heart turns black and eats half a heart every 5 s (never his own);
 * 3. low on health, now and then he takes the eyes for a moment and turns them to the nearest prey ("Kill him.");
 * 4. the ring's powers stay without the ring (blood for kills, Blood Rage, chains, borrowed hearts), stronger, and
 *    without its rules (weapons and armor allowed): BloodRingEvent.hasBlood.
 * 5. no food but rotten flesh and spider eyes; the hunger bar fills from kills instead: 0.25 food point per max
 *    health point of what was killed (remainder kept in NBT mythicweapons.vessel.food).
 * Timers count only while online, in seconds.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class Vessel {
    private static final String KEY_SAVE = "mythicweapons.vessel.saveIn", KEY_HUNGER = "mythicweapons.vessel.hunger",
            KEY_TAKEOVER = "mythicweapons.vessel.takeoverIn";
    private static final int SAVE_COOLDOWN = 10 * 60, HUNGRY_AFTER = 20 * 60, BITE_EVERY = 5;
    private static final int FRENZY_TICKS = 5 * 20;
    private static final int TAKEOVER_COOLDOWN = 3 * 60, TAKEOVER_TICKS = 50;
    private static final float TAKEOVER_HEALTH = 6f, TAKEOVER_CHANCE = 0.08f;
    /** Client side: this client's player is a vessel (from WhisperPacket -8). */
    public static boolean clientMarked;

    private Vessel() {}

    public static boolean is(Player p) {
        return p.level().isClientSide ? clientMarked : FalseGod.escaped(p);
    }

    // ---- 1. no dying ------------------------------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !FalseGod.escaped(p) || event.isCanceled()) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return; // the void and /kill take them anyway
        CompoundTag data = p.getPersistentData();
        if (data.getInt(KEY_SAVE) > 0) return;
        event.setCanceled(true);
        data.putInt(KEY_SAVE, SAVE_COOLDOWN);
        p.setHealth(2f);
        p.clearFire();
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, FRENZY_TICKS, 1, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, FRENZY_TICKS, 1, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20, 4, false, false, false)); // a breath to get away
        ModNetwork.sendWhisper(p, -9, FRENZY_TICKS);
        ModNetwork.sendWhisper(p, -7, 41); // "Not yet. You are mine."
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_CELEBRATE, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 0.45f);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.6f);
        p.serverLevel().sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.6f, 0f, 0.04f), 1.2f),
                p.getX(), p.getY() + 1, p.getZ(), 60, 0.5, 0.8, 0.5, 0);
        sync(p);
    }

    // ---- dying anyway: the falls (GodFalls) --------------------------------------------------------------------------

    private static final String KEY_FALLS = "mythicweapons.vessel.toFalls";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRealDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer p && FalseGod.escaped(p)) p.getPersistentData().putBoolean(KEY_FALLS, true);
    }

    // ---- 2. hunger (and the timers) ---------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p || !FalseGod.escaped(p)) return;
        feed(p, event.getEntity());
        boolean wasHungry = p.getPersistentData().getInt(KEY_HUNGER) >= HUNGRY_AFTER;
        p.getPersistentData().putInt(KEY_HUNGER, 0);
        if (wasHungry) {
            ModNetwork.sendWhisper(p, -7, 43); // "Good."
            sync(p);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        if (!FalseGod.escaped(p) || !p.isAlive() || p.isSpectator() || p.isCreative()) return;
        // the blood moon (every 20th night, or the Purge's) quickens the vessel: Speed I while it is up
        if (BloodMoon.up(p.getServer().overworld()) || Purge.active()) {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 60, 0, true, false, true));
        }
        CompoundTag data = p.getPersistentData();
        boolean changed = false;
        int save = data.getInt(KEY_SAVE);
        if (save > 0) {
            data.putInt(KEY_SAVE, save - 1);
            if (save == 1) {
                changed = true;
                p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 0.5f);
            }
        }
        int hunger = data.getInt(KEY_HUNGER) + 1;
        data.putInt(KEY_HUNGER, hunger);
        if (hunger == HUNGRY_AFTER) {
            changed = true;
            ModNetwork.sendWhisper(p, -7, 42); // "I am hungry."
        }
        if (hunger >= HUNGRY_AFTER && hunger % BITE_EVERY == 0 && p.getHealth() > 2f) {
            p.hurt(p.damageSources().magic(), Math.min(1f, p.getHealth() - 2f)); // down to his heart, never below
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 0.4f);
        }
        int takeover = data.getInt(KEY_TAKEOVER);
        if (takeover > 0) data.putInt(KEY_TAKEOVER, takeover - 1);
        else if (p.getHealth() <= TAKEOVER_HEALTH && p.getRandom().nextFloat() < TAKEOVER_CHANCE) takeover(p);
        if (changed) sync(p);
    }

    // ---- 5. what the vessel eats ---------------------------------------------------------------------------------------

    private static final String KEY_FOOD = "mythicweapons.vessel.food";
    private static final float FOOD_PER_HEALTH = 0.25f, SATURATION = 0.3f;
    private static final int REFUSE_LINES = 6;

    private static boolean allowedFood(net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.ROTTEN_FLESH) || stack.is(net.minecraft.world.item.Items.SPIDER_EYE);
    }

    @SubscribeEvent
    public static void onStartEating(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof Player p) || !is(p)) return;
        var stack = event.getItem();
        // no ordinary potions either: only the Blood Ritual Table's (BloodPotionItem)
        if (stack.getItem() instanceof net.minecraft.world.item.PotionItem && !(stack.getItem() instanceof com.mythicweapons.item.BloodPotionItem)) {
            event.setCanceled(true);
            if (p instanceof ServerPlayer sp) sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.vessel.potion")
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return;
        }
        if (!stack.isEdible() || allowedFood(stack)) return;
        event.setCanceled(true);
        refuse(p);
    }

    /** Cake is eaten from the block. */
    @SubscribeEvent
    public static void onCake(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        Player p = event.getEntity();
        if (!is(p) || !(p.level().getBlockState(event.getPos()).getBlock() instanceof net.minecraft.world.level.block.CakeBlock)) return;
        if (p.isShiftKeyDown() && !p.getMainHandItem().isEmpty()) return; // placing something on it
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        refuse(p);
    }

    private static void refuse(Player p) {
        if (!(p instanceof ServerPlayer sp)) return;
        sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.vessel.food." + (1 + sp.getRandom().nextInt(REFUSE_LINES)))
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
    }

    /** A kill feeds the vessel by how much life it had. */
    private static void feed(ServerPlayer p, LivingEntity dead) {
        CompoundTag data = p.getPersistentData();
        float food = data.getFloat(KEY_FOOD) + dead.getMaxHealth() * FOOD_PER_HEALTH;
        int whole = (int) food;
        data.putFloat(KEY_FOOD, food - whole);
        if (whole > 0) {
            p.getFoodData().eat(whole, SATURATION);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EAT, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 0.6f);
        }
    }

    // ---- 3. his eyes --------------------------------------------------------------------------------------------------

    private static void takeover(ServerPlayer p) {
        LivingEntity prey = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16),
                e -> e != p && e.isAlive() && !e.isSpectator() && (e instanceof Player || e instanceof Enemy))) {
            double d = e.distanceToSqr(p);
            if (d < best) { best = d; prey = e; }
        }
        if (prey == null) return;
        p.getPersistentData().putInt(KEY_TAKEOVER, TAKEOVER_COOLDOWN);
        ModNetwork.sendWhisper(p, -10, prey.getId());
        ModNetwork.sendWhisper(p, -7, 44); // "Kill him."
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 0.5f);
        BloodRingEvent.sound(p, SoundEvents.WARDEN_ROAR, 0.25f, 0.5f, Vec3.ZERO);
    }

    /** How long (ticks) the client's eyes are his (client/CorruptedHeart). */
    public static final int TAKEOVER_LOOK = TAKEOVER_TICKS;

    // ---- the heart jar (item/HeartJarItem) -----------------------------------------------------------------------------

    /** Takes the heart out of the vessel: what it was (timers) goes into the jar's NBT; they are a plain player again. */
    public static CompoundTag takeOut(ServerPlayer p) {
        CompoundTag data = p.getPersistentData(), heart = new CompoundTag();
        for (String key : new String[] {KEY_SAVE, KEY_HUNGER, KEY_TAKEOVER}) heart.putInt(key, data.getInt(key));
        heart.putFloat(KEY_FOOD, data.getFloat(KEY_FOOD));
        for (String key : new String[] {KEY_SAVE, KEY_HUNGER, KEY_TAKEOVER, KEY_FOOD, FalseGod.KEY_ESCAPED}) data.remove(key);
        sync(p);
        return heart;
    }

    /** Puts a heart from a jar into this player: they are the vessel now, with its timers. */
    public static void putIn(ServerPlayer p, @javax.annotation.Nullable CompoundTag heart) {
        CompoundTag data = p.getPersistentData();
        data.putInt(FalseGod.KEY_ESCAPED, 2);
        if (heart != null) {
            for (String key : new String[] {KEY_SAVE, KEY_HUNGER, KEY_TAKEOVER}) data.putInt(key, heart.getInt(key));
            data.putFloat(KEY_FOOD, heart.getFloat(KEY_FOOD));
        }
        sync(p);
    }

    // ---- client state -------------------------------------------------------------------------------------------------

    /** -8: 1 = a vessel, 2 = he will save them now, 4 = hungry. */
    public static void sync(ServerPlayer p) {
        if (!FalseGod.escaped(p)) {
            ModNetwork.sendWhisper(p, -8, 0);
            return;
        }
        CompoundTag data = p.getPersistentData();
        int flags = 1 | (data.getInt(KEY_SAVE) <= 0 ? 2 : 0) | (data.getInt(KEY_HUNGER) >= HUNGRY_AFTER ? 4 : 0);
        ModNetwork.sendWhisper(p, -8, flags);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag from = event.getOriginal().getPersistentData(), to = event.getEntity().getPersistentData();
        for (String key : new String[] {KEY_SAVE, KEY_HUNGER, KEY_TAKEOVER}) if (from.contains(key)) to.putInt(key, from.getInt(key));
        if (from.contains(KEY_FOOD)) to.putFloat(KEY_FOOD, from.getFloat(KEY_FOOD));
        if (from.getBoolean(KEY_FALLS)) to.putBoolean(KEY_FALLS, true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        sync(p);
        if (p.getPersistentData().getBoolean(KEY_FALLS)) {
            p.getPersistentData().remove(KEY_FALLS);
            if (FalseGod.escaped(p) && !event.isEndConquered()) GodFalls.sendThere(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }
}
