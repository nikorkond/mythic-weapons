package com.mythicweapons;

import com.mythicweapons.block.AltarBlock;
import com.mythicweapons.block.AltarBlock.Offering;
import com.mythicweapons.item.WeaponTheme;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The altar ritual: takes the offering from the player's inventory (free in creative mode), then for
 * DURATION ticks draws the weapon's colours spiralling into the altar, and ends with a flash, a harmless
 * lightning bolt and the weapon left floating one block above the ground. The altar works once: it crumbles when the
 * weapon appears. Breaking the altar midway returns the offering.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class AltarRitual {
    public static final int DURATION = 100;
    private static final Set<String> ACTIVE = new HashSet<>();

    public static void tryStart(ServerLevel level, BlockPos pos, ServerPlayer player, AltarBlock altar) {
        String key = level.dimension().location() + "@" + pos.asLong();
        if (ACTIVE.contains(key)) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.altar.busy")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        List<ItemStack> taken = new ArrayList<>();
        if (!player.getAbilities().instabuild) {
            MutableComponent missing = Component.empty();
            boolean any = false;
            for (Offering o : altar.getOfferings()) {
                int have = player.getInventory().countItem(o.item().get());
                if (have >= o.count()) continue;
                if (any) missing.append(", ");
                missing.append(AltarBlock.describe(new Offering(o.item(), o.count() - have)));
                any = true;
            }
            if (any) {
                player.displayClientMessage(Component.translatable("message.mythicweapons.altar.missing", missing)
                        .withStyle(ChatFormatting.RED), true);
                level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_DEPLETE.get(), SoundSource.BLOCKS, 0.6f, 1.4f);
                return;
            }
            for (Offering o : altar.getOfferings()) {
                player.getInventory().clearOrCountMatchingItems(s -> s.is(o.item().get()), o.count(),
                        player.inventoryMenu.getCraftSlots());
                taken.add(new ItemStack(o.item().get(), o.count()));
            }
        }
        ACTIVE.add(key);
        run(level, pos, altar, key, taken, player);
    }

    private static void run(ServerLevel level, BlockPos pos, AltarBlock altar, String key, List<ItemStack> taken,
                            ServerPlayer player) {
        WeaponTheme t = WeaponTheme.of(altar.getWeaponId());
        Vec3 base = Vec3.atBottomCenterOf(pos);
        Vec3 core = base.add(0, 1.5, 0); // where the weapon forms, above the plate
        boolean[] aborted = {false};
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1f, 1.2f);

        for (int tick = 0; tick <= DURATION; tick++) {
            final int k = tick;
            Fx.later(k, () -> {
                if (aborted[0]) return;
                if (level.getBlockState(pos).getBlock() != altar) { // altar gone: give the offering back
                    aborted[0] = true;
                    ACTIVE.remove(key);
                    for (ItemStack s : taken) level.addFreshEntity(new ItemEntity(level, core.x, core.y, core.z, s.copy()));
                    return;
                }
                float p = k / (float) DURATION;
                // four streams spiralling in towards the core, rising as the ritual goes on
                double radius = 2.4 * (1 - p) + 0.35;
                for (int s = 0; s < 4; s++) {
                    double a = k * 0.3 + s * Math.PI / 2;
                    Vec3 at = base.add(Math.cos(a) * radius, 0.2 + p * 1.2, Math.sin(a) * radius);
                    Fx.dot(level, Fx.dust(s % 2 == 0 ? t.accent() : t.light(), 1.0f + p * 0.6f), at);
                    if (k % 3 == 0) Fx.moving(level, ParticleTypes.END_ROD, at, core.subtract(at).scale(0.06));
                }
                Fx.dot(level, Fx.dust(t.title(), 0.6f + p * 1.6f), core);
                if (k % 10 == 0) Fx.ring(level, Fx.dust(t.accent(), 1.2f), base.add(0, 0.05, 0), 1.2 + p * 0.6, 20);
                if (k % 20 == 0 && k < DURATION) {
                    level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1f, 0.6f + p);
                    level.playSound(null, pos, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.8f, 0.8f + p);
                }
                if (k == DURATION) finish(level, pos, altar, key, t, base, core, player);
            });
        }
    }

    private static void finish(ServerLevel level, BlockPos pos, AltarBlock altar, String key, WeaponTheme t,
                               Vec3 base, Vec3 core, ServerPlayer player) {
        ACTIVE.remove(key);
        // the altar is spent: it crumbles (break particles and sound) and leaves nothing behind
        level.levelEvent(2001, pos, Block.getId(level.getBlockState(pos)));
        level.removeBlock(pos, false);
        Fx.burst(level, ParticleTypes.LARGE_SMOKE, base.add(0, 0.5, 0), 20, 0.05);
        level.playSound(null, pos, SoundEvents.DEEPSLATE_BRICKS_BREAK, SoundSource.BLOCKS, 1.2f, 0.6f);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) { // only the look and sound: no fire, no damage
            bolt.moveTo(core.x, base.y + 1, core.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        Fx.dot(level, ParticleTypes.FLASH, core);
        Fx.burst(level, Fx.dust(t.light(), 1.5f), core, 40, 0.25);
        Fx.burst(level, ParticleTypes.END_ROD, core, 30, 0.15);
        Fx.shockwave(level, Fx.dust(t.accent(), 1.5f), base.add(0, 0.1, 0), 4, 12);
        Fx.risingSpiral(level, Fx.dust(t.title(), 1.2f), base, 1.0, 3.0, 30, 3);
        level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1f, 1f);
        level.playSound(null, pos, SoundEvents.TOTEM_USE, SoundSource.BLOCKS, 0.6f, 1.3f);

        // the weapon hangs in the air one block above the ground, where the altar stood, until picked up
        ItemEntity weapon = new ItemEntity(level, base.x, base.y + 1, base.z, new ItemStack(altar.getResult()), 0, 0, 0);
        weapon.setNoGravity(true);
        weapon.setUnlimitedLifetime();
        weapon.setPickUpDelay(20);
        level.addFreshEntity(weapon);
        if (player.isAlive()) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.altar.done",
                    altar.getResult().getDescription()).withStyle(s -> s.withColor(t.title())), false);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }

    private AltarRitual() {}
}
