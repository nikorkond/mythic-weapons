package com.mythicweapons;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** THE HOLY in his own world (HolyRealm, client/HolyRenderer). */
public class HolyEntity extends GodEntity {
    public HolyEntity(EntityType<? extends HolyEntity> type, Level level) {
        super(type, level);
    }
}
