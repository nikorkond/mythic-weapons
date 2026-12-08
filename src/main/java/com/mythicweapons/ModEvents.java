package com.mythicweapons;

import com.mythicweapons.item.CrimsonCleaverItem;
import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.RootspearItem;
import com.mythicweapons.item.VoidEdgeItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Passive abilities, unique kills and Power regeneration. */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class ModEvents {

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
        }
        if (held.getItem() instanceof CrimsonCleaverItem) {
            player.heal(event.getAmount() * CrimsonCleaverItem.lifeSteal(tier));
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
        int tier = MythicWeaponItem.getTier(held);
        if (isNew && tier < MythicWeaponItem.MAX_TIER
                && MythicWeaponItem.getKills(held) == MythicWeaponItem.killsForTier(tier + 1)) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.upgrade_ready", held.getHoverName())
                    .withStyle(ChatFormatting.GREEN), false);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % Power.REGEN_TICKS == 0 && Power.get(player) < Power.MAX) Power.add(player, 1);

        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof RootspearItem && player.tickCount % 20 == 0) {
            int tier = MythicWeaponItem.getTier(held);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, tier >= 3 ? 2 : 1, true, false));
            if (tier >= 2) {
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, tier >= 3 ? 1 : 0, true, false));
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Power.sync(player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Power.sync(player);
    }

    private ModEvents() {}
}
