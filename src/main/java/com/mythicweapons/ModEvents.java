package com.mythicweapons;

import com.mythicweapons.item.CrimsonCleaverItem;
import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.RootspearItem;
import com.mythicweapons.item.VoidEdgeItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Passive abilities, unique kills, Power regeneration and the weapons' visual effects (hit, kill, held). */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class ModEvents {
    /** Ambient effects (held weapon, tier III aura) start after standing still this long. */
    private static final int IDLE_TICKS_FOR_AMBIENT = 60;
    /** Moving more than this (blocks) in one tick counts as moving. */
    private static final double MOVE_EPSILON = 0.03;

    private static final class Idle {
        Vec3 last = Vec3.ZERO;
        int ticks;
    }

    /** Per player: last position and how long they have stood still. Server side. */
    private static final Map<UUID, Idle> IDLE = new HashMap<>();

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        ItemStack held = player.getMainHandItem();
        LivingEntity target = event.getEntity();
        int tier = MythicWeaponItem.getTier(held);

        if (held.getItem() instanceof VoidEdgeItem && VoidEdgeItem.isBehind(player, target)) {
            event.setAmount(event.getAmount() * VoidEdgeItem.backstabMultiplier(tier));
            ((ServerLevel) player.level()).sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
            VoidEdgeItem.mark((ServerLevel) player.level(), player, target, tier);
        }
        if (held.getItem() instanceof CrimsonCleaverItem) {
            player.heal(event.getAmount() * CrimsonCleaverItem.lifeSteal(tier));
        }
        if (held.getItem() instanceof MythicWeaponItem weapon) {
            weapon.hitEffect((ServerLevel) player.level(), target, tier);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof MythicWeaponItem)) return;

        LivingEntity dead = event.getEntity();
        String victim = dead instanceof Player p
                ? "player:" + p.getUUID()
                : BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString();
        boolean isNew = MythicWeaponItem.addKill(held, victim);
        Power.add(player, 1);
        MythicWeaponItem weapon = (MythicWeaponItem) held.getItem();
        ServerLevel level = (ServerLevel) player.level();
        weapon.killEffect(level, dead, isNew);
        int tier = MythicWeaponItem.getTier(held);
        if (isNew && tier < MythicWeaponItem.MAX_TIER
                && MythicWeaponItem.getKills(held) == MythicWeaponItem.killsForTier(tier + 1)) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.upgrade_ready", held.getHoverName())
                    .withStyle(ChatFormatting.GREEN), false);
            // the weapon "wakes up": a spiral in the next tier's colour around the player
            Fx.risingSpiral(level, Fx.dust(weapon.theme().tierColor(tier + 1), 1.1f), player.position(), 1.0, 2.2, 20, 2);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.2f);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % Power.REGEN_TICKS == 0 && Power.get(player) < Power.MAX) Power.add(player, 1);

        ItemStack held = player.getMainHandItem();
        boolean still = standingStill(player);
        if (still && held.getItem() instanceof MythicWeaponItem weapon && !player.isSpectator()) {
            ServerLevel level = (ServerLevel) player.level();
            int tier = MythicWeaponItem.getTier(held);
            if (player.tickCount % 5 == 0) weapon.heldEffect(level, player, tier);
            if (tier >= 3 && player.tickCount % 2 == 0 && !player.isInvisible()) {
                // tier III aura: two motes circling the player's waist
                double a = player.tickCount * 0.18;
                for (int i = 0; i < 2; i++) {
                    double b = a + i * Math.PI;
                    Fx.dot(level, Fx.dust(i == 0 ? weapon.theme().tierColor(3) : weapon.theme().light(), 0.7f),
                            player.position().add(Math.cos(b) * 0.75, 0.9 + Math.sin(a * 0.5) * 0.25, Math.sin(b) * 0.75));
                }
            }
        }
        if (held.getItem() instanceof RootspearItem && player.tickCount % 20 == 0) {
            int tier = MythicWeaponItem.getTier(held);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, tier >= 3 ? 2 : 1, true, false));
            if (tier >= 2) {
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, tier >= 3 ? 1 : 0, true, false));
            }
        }
    }

    /** Counts ticks without moving; true once the player has stood still long enough for ambient effects. */
    private static boolean standingStill(ServerPlayer player) {
        Idle idle = IDLE.computeIfAbsent(player.getUUID(), id -> new Idle());
        Vec3 pos = player.position();
        if (pos.distanceToSqr(idle.last) > MOVE_EPSILON * MOVE_EPSILON) idle.ticks = 0;
        else idle.ticks++;
        idle.last = pos;
        return idle.ticks >= IDLE_TICKS_FOR_AMBIENT;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        IDLE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Power.sync(player);
            AbilityCooldowns.sync(player);
        }
    }

    /** Cooldowns carry over death, so dying doesn't reset them. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        AbilityCooldowns.copy(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Power.sync(player);
    }

    private ModEvents() {}
}
