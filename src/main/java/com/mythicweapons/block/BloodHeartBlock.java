package com.mythicweapons.block;

import com.mythicweapons.RitualBlocks;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** The Blood Heart: the middle of the blood altar; it remembers whether its altar works (BloodHeartBlockEntity). */
public class BloodHeartBlock extends Block implements EntityBlock {
    public BloodHeartBlock() {
        super(Properties.of().mapColor(MapColor.COLOR_RED).strength(1.5f).sound(SoundType.HONEY_BLOCK).lightLevel(s -> 4));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BloodHeartBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != RitualBlocks.BLOOD_HEART_ENTITY.get()) return null;
        return (l, p, s, be) -> BloodHeartBlockEntity.serverTick(l, p, s, (BloodHeartBlockEntity) be);
    }
}
