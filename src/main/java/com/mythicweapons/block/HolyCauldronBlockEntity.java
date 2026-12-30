package com.mythicweapons.block;

import com.mythicweapons.HolyRite;
import com.mythicweapons.PantheonBlocks;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The rite going on over a holy cauldron (HolyRite). Nothing of it is saved: after a restart it has to begin again. */
public class HolyCauldronBlockEntity extends BlockEntity {
    /** The light goes on this long after the rite. */
    public static final int GLOW = 50;
    /** The cross comes every 5 ticks (item/CrossItem); this long without it and the rite is over. */
    private static final int PATIENCE = 8;

    @Nullable private UUID priest;
    private long last;
    int waves;
    /** Known to the clients too: when it began (-1 = no rite), how long it takes, when the last one was done (-1 = none). */
    private long start = -1, done = -1;
    private int length;

    public HolyCauldronBlockEntity(BlockPos pos, BlockState state) {
        super(PantheonBlocks.CAULDRON_ENTITY.get(), pos, state);
    }

    @Nullable
    public UUID priest() {
        return priest;
    }

    public void begin(ServerPlayer p, int ticks) {
        priest = p.getUUID();
        start = last = level.getGameTime();
        length = ticks;
        waves = 0;
        done = -1;
        sync();
    }

    /** The cross is still up: ticks since the beginning. */
    public int goOn() {
        last = level.getGameTime();
        return (int) (last - start);
    }

    /** How long this rite takes, in ticks. */
    public int length() {
        return length;
    }

    /** Which wave of the undead comes now (HolyRite), counted from 0. */
    public int nextWave() {
        return waves++;
    }

    public int waves() {
        return waves;
    }

    /** well: the water is holy now; otherwise the light just goes out. */
    public void end(boolean well) {
        priest = null;
        start = -1;
        done = well ? level.getGameTime() : -1;
        sync();
    }

    void serverTick() {
        if (priest != null && level.getGameTime() - last > PATIENCE) HolyRite.stopped(this);
    }

    /** 0 = no rite, up to 1 at its end. */
    public float progress(float partialTick) {
        return start < 0 || length == 0 ? 0 : Mth.clamp((level.getGameTime() - start + partialTick) / length, 0.001f, 1);
    }

    /** After a rite that went well: 1 down to 0. */
    public float glow(float partialTick) {
        return done < 0 ? 0 : Mth.clamp(1 - (level.getGameTime() - done + partialTick) / GLOW, 0, 1);
    }

    void clientTick() {
        float now = progress(0), glow = glow(0);
        if (now == 0 && glow == 0) return;
        RandomSource r = level.random;
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + HolyCauldronBlock.height(getBlockState()), z = worldPosition.getZ() + 0.5;
        // sparks climb around the light, the water steams more and more
        if (r.nextFloat() < 0.25f + now * 0.6f + glow) {
            float a = r.nextFloat() * Mth.TWO_PI, d = 0.45f + r.nextFloat() * 0.35f;
            level.addParticle(ParticleTypes.WAX_ON, x + Mth.cos(a) * d, y + 0.2 + r.nextFloat() * (0.6 + 2.2 * Math.max(now, glow)), z + Mth.sin(a) * d, 0, 6, 0);
        }
        if (r.nextFloat() < now * 0.22f) level.addParticle(ParticleTypes.CLOUD, x + (r.nextDouble() - 0.5) * 0.6, y + 0.1, z + (r.nextDouble() - 0.5) * 0.6, 0, 0.06, 0);
        if (r.nextFloat() < now * 0.5f) level.addParticle(ParticleTypes.SPLASH, x + (r.nextDouble() - 0.5) * 0.7, y + 0.05, z + (r.nextDouble() - 0.5) * 0.7, 0, 0.1, 0);
    }

    // ---------- to the clients ----------

    private void sync() {
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Start", start);
        tag.putLong("Done", done);
        tag.putInt("Length", length);
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        start = tag.contains("Start") ? tag.getLong("Start") : -1;
        done = tag.contains("Done") ? tag.getLong("Done") : -1;
        length = tag.getInt("Length");
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return start < 0 && done < 0 ? new AABB(worldPosition).inflate(1) : INFINITE_EXTENT_AABB;
    }
}
