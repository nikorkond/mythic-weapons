package com.mythicweapons;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * The Blood Ring's ability, for whoever wears it: every 5 s it wakes for 2.5 s. While awake, every hit you deal gives
 * you as many extra (absorption) hearts as the damage you dealt, for 5 s; then the borrowed blood is gone again.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class BloodRingPower {
    /** One cycle and its awake part, in ticks: wakes every 5 s for 2.5 s. */
    private static final int CYCLE = 100, AWAKE = 50;
    /** How long the borrowed hearts last, and the most there can be (in health points: 20 = 10 hearts). */
    private static final int BORROW_TICKS = 100, BORROW_TICKS_II = 140;
    private static final float BORROW_MAX = 20f;
    private static final String KEY_AMOUNT = "mythicweapons.bloodBorrowed", KEY_UNTIL = "mythicweapons.bloodBorrowedUntil";
    private static final DustParticleOptions BLOOD = new DustParticleOptions(new Vector3f(0.6f, 0f, 0.04f), 1.0f);

    private BloodRingPower() {}

    /** Awake now? Each player has their own moment in the cycle. */
    public static boolean awake(ServerPlayer p) {
        long t = p.serverLevel().getGameTime() + (p.getUUID().hashCode() & 0x7fffffff);
        return t % CYCLE < AWAKE;
    }

    /** Blood Rage is spent on the first blow that lands (the boosted damage is already counted by then). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onRageHit(LivingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer p) || !p.getPersistentData().getBoolean(KEY_RAGE)) return;
        p.getPersistentData().remove(KEY_RAGE);
        p.removeEffect(ModEffects.BLOOD_RAGE.get());
        net.minecraft.world.entity.LivingEntity target = event.getEntity();
        p.serverLevel().sendParticles(BLOOD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 25, 0.35, 0.4, 0.35, 0);
        p.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 0.6f);
    }

    /** Hits while the ring is awake: the damage dealt comes back as hearts. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p) return;
        if (!BloodRingEvent.hasBlood(p) || !awake(p)) return;
        float dealt = Math.min(event.getAmount(), event.getEntity().getHealth());
        if (dealt <= 0) return;
        CompoundTag data = p.getPersistentData();
        float borrowed = data.getFloat(KEY_AMOUNT);
        float add = Math.min(dealt, BORROW_MAX - borrowed);
        if (add <= 0) return;
        p.setAbsorptionAmount(p.getAbsorptionAmount() + add);
        data.putFloat(KEY_AMOUNT, borrowed + add);
        int borrowTicks = Vessel.is(p) || com.mythicweapons.item.BloodRingItem.tier(BloodRingEvent.ringStack(p)) >= 2 ? BORROW_TICKS_II : BORROW_TICKS;
        data.putLong(KEY_UNTIL, p.serverLevel().getGameTime() + borrowTicks); // every hit makes them last again
        sync(p, borrowed + add);
        ServerLevel level = p.serverLevel();
        net.minecraft.world.entity.LivingEntity target = event.getEntity();
        level.sendParticles(BLOOD, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 12, 0.3, 0.3, 0.3, 0);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 0.6f, 0.6f);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        keepHealthTaken(p);
        CompoundTag data = p.getPersistentData();
        long now = p.serverLevel().getGameTime();
        // the borrowed hearts run out
        float borrowed = data.getFloat(KEY_AMOUNT);
        if (borrowed > 0 && now >= data.getLong(KEY_UNTIL)) {
            p.setAbsorptionAmount(Math.max(0, p.getAbsorptionAmount() - borrowed));
            data.remove(KEY_AMOUNT);
            data.remove(KEY_UNTIL);
            sync(p, 0);
        }
        if (data.getBoolean(KEY_RAGE) && !p.hasEffect(ModEffects.BLOOD_RAGE.get())) data.remove(KEY_RAGE);
        if (now % 10 == 0 && BloodRingEvent.hasBlood(p)) shedWeapons(p);
        if (now % 5 != 0 || !BloodRingEvent.hasBlood(p)) return;
        long t = now + (p.getUUID().hashCode() & 0x7fffffff);
        ServerLevel level = p.serverLevel();
        // waking: a quiet heartbeat; awake: blood dripping around the hands
        if (t % CYCLE < 5) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.5f, 1.2f);
        if (t % CYCLE < AWAKE) level.sendParticles(BLOOD, p.getX(), p.getY() + 1.0, p.getZ(), 3, 0.35, 0.4, 0.35, 0);
    }

    /**
     * The ring wants blood by bare hands only: whoever wears it cannot hit anything with an item in hand, nor shoot,
     * throw a trident or use a mythic weapon's abilities. Cancelled on both sides, the scorn shown above the hotbar.
     */
    @SubscribeEvent
    public static void onAttack(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        net.minecraft.world.entity.player.Player p = event.getEntity();
        if (p.getMainHandItem().isEmpty() || !BloodRingEvent.wearsRing(p)) return;
        event.setCanceled(true);
        scorn(p);
    }

    @SubscribeEvent
    public static void onUseItem(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem event) {
        if (!isWeapon(event.getItemStack()) || !BloodRingEvent.wearsRing(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        scorn(event.getEntity());
    }

    /** Bows, crossbows, tridents and the like, and the mythic weapons. */
    private static boolean isWeapon(net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.item.Item item = stack.getItem();
        return item instanceof net.minecraft.world.item.ProjectileWeaponItem || item instanceof net.minecraft.world.item.TridentItem
                || item instanceof com.mythicweapons.item.MythicWeaponItem;
    }

    /** The ring's scornful lines in lang: message.mythicweapons.blood_ring.unworthy.1 .. SCORN_LINES. */
    private static final int SCORN_LINES = 12;

    private static void scorn(net.minecraft.world.entity.player.Player p) {
        if (!(p instanceof ServerPlayer sp)) return;
        int line = 1 + sp.getRandom().nextInt(SCORN_LINES);
        sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.blood_ring.unworthy." + line)
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
    }

    /** Blood charges: one per kill while the ring is worn, up to 10 (for the ring's abilities). Shown over the hunger bar. */
    public static final int MAX_CHARGES = 10;
    private static final String KEY_CHARGES = "mythicweapons.bloodCharges";

    public static int charges(ServerPlayer p) {
        return p.getPersistentData().getInt(KEY_CHARGES);
    }

    public static void setCharges(ServerPlayer p, int n) {
        n = Math.max(0, Math.min(MAX_CHARGES, n));
        p.getPersistentData().putInt(KEY_CHARGES, n);
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -5, n);
    }

    @SubscribeEvent
    public static void onKill(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p || !BloodRingEvent.hasBlood(p)) return;
        int before = charges(p);
        if (before >= MAX_CHARGES) return;
        setCharges(p, before + 1);
        RingHints.charged(p, before, before + 1, com.mythicweapons.item.BloodRingItem.tier(BloodRingEvent.ringStack(p)));
        net.minecraft.world.entity.LivingEntity dead = event.getEntity();
        ServerLevel level = p.serverLevel();
        level.sendParticles(BLOOD, dead.getX(), dead.getY() + dead.getBbHeight() * 0.5, dead.getZ(), 20, 0.3, 0.4, 0.3, 0);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 0.6f);
    }

    /**
     * The way to tier III: a tier II wearer has to die 10 different ways (one per damage type: fall, lava, drowning,
     * a mob, a player...). The ring cuts a notch for each new one; after the tenth the False God waits (FalseGod).
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onWearerDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer p)) return;
        net.minecraft.world.item.ItemStack ring = BloodRingEvent.ringStack(p);
        if (ring.isEmpty() || com.mythicweapons.item.BloodRingItem.tier(ring) != 2) return;
        String way = event.getSource().type().msgId();
        int before = com.mythicweapons.item.BloodRingItem.deaths(ring).size();
        if (before >= com.mythicweapons.item.BloodRingItem.DEATHS_FOR_III) return;
        boolean added = com.mythicweapons.item.BloodRingItem.addDeath(ring, way);
        int n = before + (added ? 1 : 0);
        if (n >= com.mythicweapons.item.BloodRingItem.DEATHS_FOR_III) ring.getOrCreateTag().putBoolean(FalseGod.KEY_CALLED, true); // the False God waits (FalseGod)
        String key = !added ? "message.mythicweapons.blood_ring.death_known"
                : n >= com.mythicweapons.item.BloodRingItem.DEATHS_FOR_III ? "message.mythicweapons.blood_ring.death_last"
                : "message.mythicweapons.blood_ring.death_new";
        p.sendSystemMessage(net.minecraft.network.chat.Component.translatable(key, n, com.mythicweapons.item.BloodRingItem.DEATHS_FOR_III)
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)));
    }

    /** The Purge altar's blocks: only during the Purge, from mobs its wearer kills, 10% for a bone, 5% for the heart (looting does not help). */
    private static final float BONE_DROP_CHANCE = 0.20f, HEART_DROP_CHANCE = 0.10f;

    @SubscribeEvent
    public static void onDrops(net.minecraftforge.event.entity.living.LivingDropsEvent event) {
        net.minecraft.world.entity.LivingEntity dead = event.getEntity();
        if (dead instanceof net.minecraft.world.entity.player.Player) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        // the natural blood moon (BloodMoon): anyone; the Purge's: its wearer (Purge or trial), and the vessels
        boolean natural = BloodMoon.up(p.getServer().overworld());
        if (!natural && !(Purge.active() && (Purge.isWearer(p) || Vessel.is(p)))) return;
        var random = p.getRandom();
        for (var item : java.util.List.of(RitualBlocks.SACRIFICIAL_BONE_ITEM, RitualBlocks.BLOOD_HEART_ITEM)) {
            float chance = item == RitualBlocks.SACRIFICIAL_BONE_ITEM ? BONE_DROP_CHANCE : HEART_DROP_CHANCE;
            if (random.nextFloat() >= chance) continue;
            var drop = new net.minecraft.world.entity.item.ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.3, dead.getZ(),
                    new net.minecraft.world.item.ItemStack(item.get()));
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
            ((ServerLevel) dead.level()).sendParticles(BLOOD, dead.getX(), dead.getY() + 0.5, dead.getZ(), 30, 0.3, 0.3, 0.3, 0);
            dead.level().playSound(null, dead.getX(), dead.getY(), dead.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.8f);
        }
    }

    /**
     * Blood Rage: right click into the air with an empty hand, 1 blood charge, Blood Rage (ModEffects, +6 damage like Strength II) for one blow: it goes with the
     * next hit that lands (or after a minute unused).
     */
    private static final int RAGE_COST = 1, RAGE_TICKS = 60 * 20;
    private static final String KEY_RAGE = "mythicweapons.bloodRage";

    public static void useAbility(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !p.getMainHandItem().isEmpty() || !BloodRingEvent.hasBlood(p)) return;
        if (p.hasEffect(ModEffects.BLOOD_RAGE.get())) return; // already raging
        if (charges(p) < RAGE_COST) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.blood_ring.no_blood")
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
            return;
        }
        setCharges(p, charges(p) - RAGE_COST);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.BLOOD_RAGE.get(), RAGE_TICKS, 0, false, false, true)); // no swirls, only the icon
        p.getPersistentData().putBoolean(KEY_RAGE, true);
        ServerLevel level = p.serverLevel();
        level.sendParticles(BLOOD, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.6, 0.4, 0);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1.2, p.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.8f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.4f, 1.4f);
    }

    /** Dying keeps the blood charges but nothing borrowed. */
    @SubscribeEvent
    public static void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        event.getEntity().getPersistentData().remove(KEY_AMOUNT);
        event.getEntity().getPersistentData().remove(KEY_UNTIL);
        event.getEntity().getPersistentData().putInt(KEY_CHARGES, event.getOriginal().getPersistentData().getInt(KEY_CHARGES));
        if (event.getEntity() instanceof ServerPlayer p) sync(p, 0);
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) setCharges(p, charges(p));
    }

    private static final java.util.UUID HEALTH_TAKEN_ID = java.util.UUID.fromString("6b1f3c2e-8d4a-4e7b-9a51-b10dc0ffee01");
    private static final java.util.UUID ARMOR_ID = java.util.UUID.fromString("6b1f3c2e-8d4a-4e7b-9a51-b10dc0ffee02");
    private static final java.util.UUID TOUGHNESS_ID = java.util.UUID.fromString("6b1f3c2e-8d4a-4e7b-9a51-b10dc0ffee03");
    private static final java.util.UUID KNOCKBACK_ID = java.util.UUID.fromString("6b1f3c2e-8d4a-4e7b-9a51-b10dc0ffee04");

    /**
     * What the worn ring does to the body: takes 10 max health (at every tier) and gives a netherite chestplate's
     * protection (armor 8, toughness 3, knockback resistance 0.1; at tier II netherite boots on top) instead of armor. Checked every tick, so it holds after
     * death, respawn and login too.
     */
    private static void keepHealthTaken(ServerPlayer p) {
        net.minecraft.world.item.ItemStack ring = BloodRingEvent.ringStack(p);
        boolean worn = !ring.isEmpty();
        keepModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, HEALTH_TAKEN_ID,
                worn ? -com.mythicweapons.item.BloodRingItem.healthTaken(ring) : 0);
        // tier II adds netherite boots: armor 3, toughness 3, knockback resistance 0.1
        boolean boots = worn && com.mythicweapons.item.BloodRingItem.tier(ring) >= 2;
        keepModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, ARMOR_ID, worn ? (boots ? 11 : 8) : 0);
        keepModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, worn ? (boots ? 6 : 3) : 0);
        keepModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, worn ? (boots ? 0.2 : 0.1) : 0);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        if (worn) shedArmor(p);
    }

    private static void keepModifier(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute attribute, java.util.UUID id, double amount) {
        var attr = p.getAttribute(attribute);
        if (attr == null) return;
        var current = attr.getModifier(id);
        if (current != null && current.getAmount() == amount) return;
        if (current != null) attr.removeModifier(id);
        if (amount != 0) attr.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id,
                "mythicweapons:blood_ring", amount, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
    }

    /** The lines when a mythic weapon is thrown away: message.mythicweapons.blood_ring.weapon.1 .. WEAPON_LINES. */
    private static final int WEAPON_LINES = 6;

    /**
     * The ring (or the False God in his vessel) wants no other mythic power: mythic weapons, also inside shulkers and
     * bags, fall out of the inventory, and cannot be picked up (ContainerGuard.onPickup).
     */
    private static void shedWeapons(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return;
        var inv = p.getInventory();
        boolean shed = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            net.minecraft.world.item.ItemStack stack = inv.getItem(i);
            if (stack.isEmpty() || !EnderChestGuard.holdsWeapon(stack)) continue;
            inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            net.minecraft.world.entity.item.ItemEntity dropped = p.drop(stack, true, false);
            if (dropped != null) dropped.setPickUpDelay(60);
            shed = true;
        }
        if (!shed) return;
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.8f, 0.7f);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.blood_ring.weapon." + (1 + p.getRandom().nextInt(WEAPON_LINES)))
                .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
    }

    /** The ring's lines when armor goes on: message.mythicweapons.blood_ring.armor.1 .. ARMOR_LINES. */
    private static final int ARMOR_LINES = 10;

    /** The ring wearer cannot wear armor: armor pieces go back to the inventory (or to the ground if it is full). */
    private static void shedArmor(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return;
        boolean shed = false;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] { net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET }) {
            net.minecraft.world.item.ItemStack worn = p.getItemBySlot(slot);
            if (!(worn.getItem() instanceof net.minecraft.world.item.ArmorItem)) continue; // elytra, heads, pumpkins stay
            p.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            if (!p.getInventory().add(worn)) p.drop(worn, false);
            shed = true;
        }
        if (shed) {
            int line = 1 + p.getRandom().nextInt(ARMOR_LINES);
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mythicweapons.blood_ring.armor." + line)
                    .withStyle(s -> s.withColor(com.mythicweapons.item.BloodRingItem.BLOOD_RED).withItalic(true)), true);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.PLAYERS, 1f, 0.5f);
        }
    }

    /** Tells the client how much of the absorption to draw as blood hearts (client/BloodHearts). */
    private static void sync(ServerPlayer p, float amount) {
        com.mythicweapons.network.ModNetwork.sendWhisper(p, -4, (int) Math.ceil(amount));
    }

    /** Logging in with borrowed hearts still there: show them as blood again. */
    @SubscribeEvent
    public static void onLogin(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            sync(p, p.getPersistentData().getFloat(KEY_AMOUNT));
            setCharges(p, charges(p));
        }
    }
}
