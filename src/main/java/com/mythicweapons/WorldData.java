package com.mythicweapons;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** What the mod remembers for the whole world (data/mythicweapons.dat): kids mode and where the Pantheon stands. */
final class WorldData extends SavedData {
    private boolean kidsMode;
    /** Given with the last {@code /mw start dream x y z}; null = never. */
    private BlockPos pantheon;

    static WorldData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldData::load, WorldData::new, MythicWeapons.MOD_ID);
    }

    private static WorldData load(CompoundTag tag) {
        WorldData data = new WorldData();
        data.kidsMode = tag.getBoolean("KidsMode");
        if (tag.contains("Pantheon", Tag.TAG_COMPOUND)) data.pantheon = NbtUtils.readBlockPos(tag.getCompound("Pantheon"));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("KidsMode", kidsMode);
        if (pantheon != null) tag.put("Pantheon", NbtUtils.writeBlockPos(pantheon));
        return tag;
    }

    boolean kidsMode() {
        return kidsMode;
    }

    void setKidsMode(boolean value) {
        kidsMode = value;
        setDirty();
    }

    BlockPos pantheon() {
        return pantheon;
    }

    void setPantheon(BlockPos pos) {
        pantheon = pos.immutable();
        setDirty();
    }
}
