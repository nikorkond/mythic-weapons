package com.mythicweapons.block;

import com.mythicweapons.PantheonBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Sits in a statue's anchor block, without data: only so client/StatueRenderer can draw the statue. */
public class StatueBlockEntity extends BlockEntity {
    public StatueBlockEntity(BlockPos pos, BlockState state) {
        super(PantheonBlocks.STATUE_ENTITY.get(), pos, state);
    }

    /** The whole statue: drawn also when only its head or a hand is on the screen. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2, 0, 2).expandTowards(0, 4, 0);
    }
}
