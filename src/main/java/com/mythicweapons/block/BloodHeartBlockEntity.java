package com.mythicweapons.block;

import com.mythicweapons.BloodAltar;
import com.mythicweapons.RitualBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The Blood Heart in the middle of a blood altar: whether the altar works (after the Purge, or after its blood moon,
 * BloodAltar), its tier (2 after the Blood Candle's blood moon: more recipes) and which potion recipe it shows. Any damage to the altar and it stops working for good, until woken again.
 */
public class BloodHeartBlockEntity extends BlockEntity {
    private boolean active;
    private int recipe;
    private int tier = 1;

    public BloodHeartBlockEntity(BlockPos pos, BlockState state) {
        super(RitualBlocks.BLOOD_HEART_ENTITY.get(), pos, state);
    }

    public boolean active() {
        return active;
    }

    public void setActive(boolean on) {
        active = on;
        sync();
    }

    public int tier() {
        return Math.max(1, Math.min(2, tier));
    }

    public void setTier(int t) {
        tier = t;
        sync();
    }

    public int recipe() {
        int n = BloodAltar.recipes(tier()).size();
        return ((recipe % n) + n) % n;
    }

    /** Previous (-1) or next (+1) recipe, for everyone looking. */
    public void turn(int by) {
        recipe = recipe() + by;
        recipe = recipe();
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** Server, once a second: an active altar that is no longer whole stops working. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, BloodHeartBlockEntity heart) {
        if (!heart.active || level.getGameTime() % 20 != 0) return;
        if (!BloodAltar.whole(level, pos)) heart.setActive(false);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("Active", active);
        tag.putInt("Recipe", recipe);
        tag.putInt("Tier", tier());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        active = tag.getBoolean("Active");
        recipe = tag.getInt("Recipe");
        tier = tag.contains("Tier") ? tag.getInt("Tier") : 1;
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1.5, 0, 1.5).expandTowards(0, 4, 0);
    }
}
