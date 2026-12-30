package com.mythicweapons;

import com.mythicweapons.block.HolyCauldronBlock;
import com.mythicweapons.block.HolyCauldronBlock.Water;
import com.mythicweapons.block.HolyCauldronBlockEntity;
import com.mythicweapons.item.CrossItem;
import com.mythicweapons.item.HolyWaterItem;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * How water becomes holy: a full cauldron (block/HolyCauldronBlock) under the open sky, by day, without rain; the thing it
 * needs thrown in (or a right click with it); then a cross held up next to it (item/CrossItem) until the end. Water with a
 * gold ingot and a wooden cross: small, 10 s; 3 small with a golden apple and a silver cross: medium, 20 s; 3 medium with a
 * ghast tear and a golden cross: large, 30 s, and the undead come to stop it. A third of the water goes away as steam.
 * The cross lowered: from the beginning. Someone with the blood of the ring close by: the water turns to blood.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class HolyRite {
    /** Blocks: how far the cross may be from the cauldron, how far once the rite goes on (a blow may push the priest away), and how close the blood spoils it. */
    private static final int REACH = 3, KEEPS = 7;
    private static final double SPOILS = 5;
    /** The undead of the last rite: the first ones after, then every so many ticks; how many times; how many at once. */
    private static final int WAVE_FIRST = 60, WAVE_EVERY = 180, WAVES = 3, IN_WAVE = 2;

    // ---------- the thing it needs ----------

    /** It goes into the water; false if this cauldron does not want it (or is not full). */
    private static boolean add(Level level, BlockPos pos, ItemStack stack) {
        BlockState in = level.getBlockState(pos), out = null;
        if (in.is(Blocks.WATER_CAULDRON)) {
            if (stack.is(Water.PLAIN.needs()) && in.getValue(LayeredCauldronBlock.LEVEL) == 3)
                out = PantheonBlocks.CAULDRON.get().defaultBlockState().setValue(HolyCauldronBlock.WATER, Water.PLAIN).setValue(HolyCauldronBlock.LEVEL, 3);
        } else if (in.getBlock() instanceof HolyCauldronBlock && !in.getValue(HolyCauldronBlock.READY) && in.getValue(HolyCauldronBlock.LEVEL) == 3) {
            Water water = in.getValue(HolyCauldronBlock.WATER);
            if (water.needs() != null && stack.is(water.needs())) out = in;
        }
        if (out == null) return false;
        level.setBlockAndUpdate(pos, out.setValue(HolyCauldronBlock.READY, true));
        level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.4f, 1.4f);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 0.8f);
        ((ServerLevel) level).sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 12, 0.2, 0.05, 0.2, 0.1);
        return true;
    }

    /** By hand. */
    public static void putIn(ServerPlayer p, BlockPos pos, ItemStack stack) {
        BlockState in = p.level().getBlockState(pos);
        if (!add(p.level(), pos, stack)) {
            if (in.getBlock() instanceof HolyCauldronBlock) say(p, "more", in.getValue(HolyCauldronBlock.WATER).bottle().getHoverName(), 3 - in.getValue(HolyCauldronBlock.LEVEL));
            else say(p, "fill");
            return;
        }
        if (!p.getAbilities().instabuild) stack.shrink(1);
        HolyCauldronBlock.explain(p, p.level().getBlockState(pos));
    }

    /** A gold ingot on an ordinary cauldron (with water, or it says so). */
    @SubscribeEvent
    public static void onClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSecondaryUseActive() || !event.getItemStack().is(Water.PLAIN.needs())) return;
        BlockState in = event.getLevel().getBlockState(event.getPos());
        if (!in.is(Blocks.WATER_CAULDRON) && !in.is(Blocks.CAULDRON)) return;
        if (player instanceof ServerPlayer p) putIn(p, event.getPos(), event.getItemStack());
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    /** Thrown: is it in a cauldron soon? */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        ItemStack stack = event.getEntity().getItem();
        for (Water water : Water.values()) {
            if (water.needs() != null && stack.is(water.needs()) && !event.getEntity().level().isClientSide) watch(event.getEntity(), 25);
        }
    }

    private static void watch(ItemEntity item, int times) {
        Fx.later(2, () -> {
            if (!item.isAlive() || item.getItem().isEmpty()) return;
            if (add(item.level(), item.blockPosition(), item.getItem())) {
                ItemStack left = item.getItem().copy();
                left.shrink(1);
                if (left.isEmpty()) item.discard();
                else item.setItem(left);
            } else if (times > 0) watch(item, times - 1);
        });
    }

    // ---------- the rite ----------

    /** Every 5 ticks while p holds a cross up. True: its power goes into the water now, not against the undead. */
    public static boolean cross(ServerPlayer p, CrossItem.Kind kind, int up) {
        ServerLevel level = p.serverLevel();
        BlockPos pos = nearest(level, p);
        if (pos == null || !(level.getBlockEntity(pos) instanceof HolyCauldronBlockEntity rite)) return false;
        if (rite.priest() != null && !rite.priest().equals(p.getUUID())) return false; // someone else's
        BlockState state = level.getBlockState(pos);
        Water water = state.getValue(HolyCauldronBlock.WATER);
        String why = !p.getAbilities().instabuild && !HolyQuest.served(p) ? "served" : kind.ordinal() < water.cross().ordinal() ? "cross"
                : !level.isDay() || !level.canSeeSky(pos.above()) || level.isRainingAt(pos.above()) ? "sky" : null;
        if (why != null) {
            if (rite.priest() != null) rite.end(false);
            if (up % 40 == 0) say(p, why, ModItems.CROSSES.get(water.cross().ordinal()).get().getDescription());
            return false;
        }
        if (spoiled(level, pos, state, rite)) return true;
        if (rite.priest() == null) {
            rite.begin(p, BiblePowers.has(p, "u") ? water.ticks / 2 : water.ticks);
            sound(level, pos, SoundEvents.BEACON_ACTIVATE, 1f, 1.3f);
        }
        int t = rite.goOn(), length = rite.length();
        if (t >= length) {
            finish(level, pos, state, rite, p);
            return true;
        }
        if (t % 20 < 5) say(p, "hold", (length - t + 19) / 20);
        if (t % 100 < 5) sound(level, pos, SoundEvents.BELL_BLOCK, 0.5f, 0.8f + 0.6f * t / length);
        if (water == Water.MEDIUM && rite.waves() < WAVES && t * water.ticks / length >= WAVE_FIRST + rite.waves() * WAVE_EVERY) wave(level, pos, p, rite.nextWave());
        return true;
    }

    @Nullable
    private static BlockPos nearest(ServerLevel level, ServerPlayer p) {
        BlockPos best = null, feet = p.blockPosition();
        for (BlockPos at : BlockPos.betweenClosed(feet.offset(-KEEPS, -3, -KEEPS), feet.offset(KEEPS, 3, KEEPS))) {
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof HolyCauldronBlock) || !state.getValue(HolyCauldronBlock.READY)) continue;
            if (level.getBlockEntity(at) instanceof HolyCauldronBlockEntity rite && p.getUUID().equals(rite.priest())) return at.immutable();
            boolean close = Math.abs(at.getX() - feet.getX()) <= REACH && Math.abs(at.getZ() - feet.getZ()) <= REACH && Math.abs(at.getY() - feet.getY()) <= 2;
            if (close && (best == null || at.distSqr(feet) < best.distSqr(feet))) best = at.immutable();
        }
        return best;
    }

    private static void finish(ServerLevel level, BlockPos pos, BlockState state, HolyCauldronBlockEntity rite, ServerPlayer p) {
        Water now = state.getValue(HolyCauldronBlock.WATER).next();
        level.setBlockAndUpdate(pos, state.setValue(HolyCauldronBlock.WATER, now).setValue(HolyCauldronBlock.READY, false).setValue(HolyCauldronBlock.LEVEL, 2));
        rite.end(true);
        Vec3 at = Vec3.atCenterOf(pos).add(0, 0.6, 0);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 25, 0.25, 0.1, 0.25, 0.08);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 40, 0.3, 0.1, 0.3, 0.2);
        Fx.shockwave(level, ParticleTypes.WAX_ON, at.add(0, -0.9, 0), 5, 10);
        sound(level, pos, SoundEvents.BELL_BLOCK, 2f, 0.7f);
        sound(level, pos, SoundEvents.BEACON_POWER_SELECT, 1.2f, 1.2f);
        sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 0.4f, 1.3f);
        say(p, "done", now.bottle().getHoverName());
        BibleQuests.blessed(p);
    }

    /** The cross went down, or whoever held it is gone (block/HolyCauldronBlockEntity). */
    public static void stopped(HolyCauldronBlockEntity rite) {
        ServerLevel level = (ServerLevel) rite.getLevel();
        ServerPlayer p = rite.priest() == null ? null : level.getServer().getPlayerList().getPlayer(rite.priest());
        if (p != null) say(p, "stopped");
        rite.end(false);
        sound(level, rite.getBlockPos(), SoundEvents.BEACON_DEACTIVATE, 1f, 1.3f);
    }

    private static boolean spoiled(ServerLevel level, BlockPos pos, BlockState state, HolyCauldronBlockEntity rite) {
        Vec3 at = Vec3.atCenterOf(pos);
        boolean blood = false;
        for (ServerPlayer one : level.players()) blood |= one.isAlive() && !one.isSpectator() && one.distanceToSqr(at) < SPOILS * SPOILS && BloodRingEvent.hasBlood(one);
        if (!blood) return false;
        rite.end(false);
        level.setBlockAndUpdate(pos, state.setValue(HolyCauldronBlock.WATER, Water.BLOOD).setValue(HolyCauldronBlock.READY, false));
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(Water.BLOOD.color).toVector3f(), 1.6f), at.x, at.y + 0.7, at.z, 40, 0.3, 0.3, 0.3, 0);
        sound(level, pos, SoundEvents.WITHER_HURT, 0.8f, 0.6f);
        sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
        for (ServerPlayer one : level.players()) if (one.distanceToSqr(at) < 24 * 24) say(one, "blood");
        return true;
    }

    /** The undead: all of them near turn to the priest, and new ones (that the sun does not burn) come out of the ground. */
    private static void wave(ServerLevel level, BlockPos pos, ServerPlayer p, int number) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(32), m -> m.getMobType() == MobType.UNDEAD)) mob.setTarget(p);
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (number == 0) say(p, "undead");
        for (int i = 0; i < IN_WAVE; i++) {
            Mob mob = (i == 0 ? EntityType.HUSK : EntityType.SKELETON).create(level);
            for (int tries = 0; mob != null && tries < 12; tries++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = 8 + level.random.nextDouble() * 5;
                int x = (int) Math.floor(pos.getX() + 0.5 + Math.cos(a) * d), z = (int) Math.floor(pos.getZ() + 0.5 + Math.sin(a) * d);
                BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (Math.abs(at.getY() - pos.getY()) > 6 || !level.getFluidState(at.below()).isEmpty()) continue;
                mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
                if (!level.noCollision(mob)) continue;
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null, null);
                if (i > 0) {
                    mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // against the sun
                    mob.setDropChance(EquipmentSlot.HEAD, 0);
                }
                mob.setTarget(p);
                level.addFreshEntity(mob);
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(at.below())), at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, 40, 0.3, 0.3, 0.3, 0.1);
                sound(level, at, SoundEvents.ROOTED_DIRT_BREAK, 1.2f, 0.6f);
                break;
            }
        }
    }

    private static void sound(ServerLevel level, BlockPos pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
    }

    public static void say(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.mythicweapons.holy_cauldron." + key, args).withStyle(s -> s.withColor(HolyWaterItem.BLUE).withItalic(true)), true);
    }

    private HolyRite() {}
}
