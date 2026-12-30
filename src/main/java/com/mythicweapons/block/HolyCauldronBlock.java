package com.mythicweapons.block;

import com.mythicweapons.BloodRingEvent;
import com.mythicweapons.HolyRite;
import com.mythicweapons.ModItems;
import com.mythicweapons.PantheonBlocks;
import com.mythicweapons.item.CrossItem;
import com.mythicweapons.item.HolyWaterItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A cauldron with Holy Water, or with water waiting for the rite (HolyRite): each size of Holy Water is made of the one
 * before. READY: what the rite needs is in the water. A cauldron with ordinary water becomes this block when a gold ingot
 * goes in; one with nothing in it when Holy Water is poured in.
 */
public class HolyCauldronBlock extends AbstractCauldronBlock implements EntityBlock {
    /** What is inside. ticks: how long the rite is; cross: the weakest cross that can do it. */
    public enum Water implements StringRepresentable {
        PLAIN(200, 0x3F76E4, 0), SMALL(400, 0xA8E6FF, 5), MEDIUM(600, 0xE4F8FF, 9), LARGE(0, 0xFFE27A, 13), BLOOD(0, 0x9A0A12, 0);

        public final int ticks, color, light;

        Water(int ticks, int color, int light) {
            this.ticks = ticks;
            this.color = color;
            this.light = light;
        }

        /** What must be thrown in before the rite, null = there is no rite for it. */
        @Nullable
        public Item needs() {
            return switch (this) {
                case PLAIN -> Items.GOLD_INGOT;
                case SMALL -> Items.GOLDEN_APPLE;
                case MEDIUM -> Items.GHAST_TEAR;
                default -> null;
            };
        }

        public CrossItem.Kind cross() {
            return CrossItem.Kind.values()[ordinal()];
        }

        public Water next() {
            return values()[ordinal() + 1];
        }

        public boolean holy() {
            return this == SMALL || this == MEDIUM || this == LARGE;
        }

        /** A bottle of it (only holy()). */
        public ItemStack bottle() {
            return new ItemStack(ModItems.HOLY_WATER.get(ordinal() - 1).get());
        }

        public static Water of(HolyWaterItem.Size size) {
            return values()[size.ordinal() + 1];
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Water> WATER = EnumProperty.create("water", Water.class);
    public static final IntegerProperty LEVEL = BlockStateProperties.LEVEL_CAULDRON;
    public static final BooleanProperty READY = BooleanProperty.create("ready");

    public HolyCauldronBlock() {
        super(Properties.copy(Blocks.CAULDRON).lootFrom(() -> Blocks.CAULDRON).lightLevel(s -> s.getValue(WATER).light), Map.of());
        registerDefaultState(stateDefinition.any().setValue(WATER, Water.SMALL).setValue(LEVEL, 1).setValue(READY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATER, LEVEL, READY);
    }

    // ---------- filling and taking ----------

    /** One bottle of Holy Water goes into this cauldron; null = it does not go there. */
    @Nullable
    public static BlockState poured(BlockState in, HolyWaterItem.Size size) {
        if (in.is(Blocks.CAULDRON)) return PantheonBlocks.CAULDRON.get().defaultBlockState().setValue(WATER, Water.of(size));
        if (!(in.getBlock() instanceof HolyCauldronBlock) || in.getValue(WATER) != Water.of(size) || in.getValue(LEVEL) == 3) return null;
        return in.setValue(LEVEL, in.getValue(LEVEL) + 1);
    }

    /** Tells p why the bottle did not go in, or how much there is now. */
    public static void explain(ServerPlayer p, BlockState in) {
        if (!(in.getBlock() instanceof HolyCauldronBlock)) {
            HolyRite.say(p, "other", (in.is(Blocks.WATER_CAULDRON) ? Blocks.WATER : in.getBlock()).getName());
            return;
        }
        Water water = in.getValue(WATER);
        if (water == Water.BLOOD) HolyRite.say(p, "bad");
        else if (in.getValue(READY)) HolyRite.say(p, "ready", ModItems.CROSSES.get(water.cross().ordinal()).get().getDescription());
        else if (in.getValue(LEVEL) < 3) HolyRite.say(p, "level", water.bottle().getHoverName(), in.getValue(LEVEL));
        else if (water.needs() == null) HolyRite.say(p, "last");
        else HolyRite.say(p, "full", water.needs().getDescription());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        Water water = state.getValue(WATER);
        boolean ready = state.getValue(READY);
        if (water == Water.BLOOD) {
            if (!stack.isEmpty() && !stack.is(Items.BUCKET)) return InteractionResult.PASS;
            if (!level.isClientSide) {
                level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1f, 0.8f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (BloodRingEvent.hasBlood(player)) {
            if (player instanceof ServerPlayer p) {
                HolyWaterItem.touched(p);
                HolyRite.say(p, "burns");
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (ready) {
            if (stack.is(Items.GLASS_BOTTLE) || stack.is(Items.BUCKET) || stack.is(Items.WATER_BUCKET) || stack.is(water.needs())) {
                if (player instanceof ServerPlayer p) explain(p, state);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!stack.isEmpty() || !player.isSecondaryUseActive()) return InteractionResult.PASS;
            if (!level.isClientSide) { // sneaking: the thing in it, back into the hand (a held click must not take out what it has just put in)
                player.setItemInHand(hand, new ItemStack(water.needs()));
                level.setBlockAndUpdate(pos, water == Water.PLAIN
                        ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(LEVEL, 3) : state.setValue(READY, false));
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.2f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.GLASS_BOTTLE)) {
            if (!level.isClientSide) {
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, water.bottle()));
                int left = state.getValue(LEVEL) - 1;
                level.setBlockAndUpdate(pos, left == 0 ? Blocks.CAULDRON.defaultBlockState() : state.setValue(LEVEL, left));
                level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1f, 1.1f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.BUCKET)) { // poured away: the cauldron is free for other water
            if (!level.isClientSide) {
                level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1f, 1f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.WATER_BUCKET)) { // it would wash the Holy Water away
            if (player instanceof ServerPlayer p) HolyRite.say(p, "other", water.bottle().getHoverName());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (water.needs() != null && stack.is(water.needs())) {
            if (player instanceof ServerPlayer p) HolyRite.putIn(p, pos, stack);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    // ---------- the block ----------

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>(super.getDrops(state, params));
        if (state.getValue(READY)) drops.add(new ItemStack(state.getValue(WATER).needs()));
        return drops;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(Items.CAULDRON);
    }

    @Override
    public boolean isFull(BlockState state) {
        return state.getValue(LEVEL) == 3;
    }

    @Override
    protected double getContentHeight(BlockState state) {
        return height(state);
    }

    /** The top of the water, in blocks. */
    public static double height(BlockState state) {
        return (6 + state.getValue(LEVEL) * 3) / 16.0;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(LEVEL);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(WATER).holy() || random.nextInt(4) != 0) return;
        level.addParticle(state.getValue(WATER) == Water.LARGE ? ParticleTypes.WAX_ON : ParticleTypes.WAX_OFF,
                pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + height(state) + 0.1, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 2, 0);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HolyCauldronBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != PantheonBlocks.CAULDRON_ENTITY.get()) return null;
        return level.isClientSide ? (l, p, s, be) -> ((HolyCauldronBlockEntity) be).clientTick() : (l, p, s, be) -> ((HolyCauldronBlockEntity) be).serverTick();
    }
}
