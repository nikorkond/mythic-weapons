package com.mythicweapons.block;

import com.mythicweapons.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Holds no data: it exists so the client can draw the offering floating above the altar (client.AltarRenderer). */
public class AltarBlockEntity extends BlockEntity {
    public AltarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ALTAR_ENTITY.get(), pos, state);
    }

    /** The floating items reach above and around the block. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1, 0, 1).expandTowards(0, 2, 0);
    }
}
