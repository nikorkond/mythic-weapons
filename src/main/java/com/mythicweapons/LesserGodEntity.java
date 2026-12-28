package com.mythicweapons;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** One of the lesser gods (GodScene, client/LesserGodRenderer): watching his structure, or standing before you. */
public class LesserGodEntity extends GodEntity {
    private static final EntityDataAccessor<Integer> GOD = SynchedEntityData.defineId(LesserGodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WATCHING = SynchedEntityData.defineId(LesserGodEntity.class, EntityDataSerializers.BOOLEAN);

    public LesserGodEntity(EntityType<? extends LesserGodEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(GOD, 0);
        entityData.define(WATCHING, false);
    }

    public LesserGod god() {
        return LesserGod.values()[entityData.get(GOD)];
    }

    /** Not greeting you yet: turned the way his yaw says (to his structure); Alyg sits and waits in the dark. */
    public boolean watching() {
        return entityData.get(WATCHING);
    }

    private int turned;

    /** Ticks since he turned to you, or since he appeared (client/GodPoses). */
    public int poseTime() {
        return tickCount - turned;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WATCHING.equals(key)) turned = tickCount;
    }

    void be(LesserGod god, boolean watching) {
        entityData.set(GOD, god.ordinal());
        entityData.set(WATCHING, watching);
    }

    /** The god of fire burns a little. */
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide || god() != LesserGod.XIUHTECUHTLI) return;
        for (int i = 0; i < 2; i++) {
            level().addParticle(random.nextInt(4) == 0 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME, getRandomX(0.9), getY() + random.nextDouble() * 3.6,
                    getRandomZ(0.9), 0, 0.02 + random.nextDouble() * 0.03, 0);
        }
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.mythicweapons." + god().id);
    }
}
