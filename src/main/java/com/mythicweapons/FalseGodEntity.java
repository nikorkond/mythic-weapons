package com.mythicweapons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * The False God, waiting in the Blood Sea for those who died ten different ways. A giant Nikorkon with a gold crown
 * (client/FalseGodRenderer), with red wings full of eyes. He does not move, cannot
 * be hurt, and floats a little above the blood. Or he sits on the edge of the falls (GodFalls), where the vessel
 * wakes up after dying: then he can be talked to (right click).
 */
public class FalseGodEntity extends Entity {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> SITTING =
            net.minecraft.network.syncher.SynchedEntityData.defineId(FalseGodEntity.class, net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);

    public FalseGodEntity(EntityType<? extends FalseGodEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(SITTING, false);
    }

    public boolean sitting() {
        return entityData.get(SITTING);
    }

    public void setSitting(boolean sitting) {
        entityData.set(SITTING, sitting);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setSitting(tag.getBoolean("Sitting"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Sitting", sitting());
    }

    /** At the falls: right click to talk to him. */
    @Override
    public net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (!sitting() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) return net.minecraft.world.InteractionResult.PASS;
        if (player instanceof net.minecraft.server.level.ServerPlayer p) GodFalls.talk(p);
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return sitting();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
