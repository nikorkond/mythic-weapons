package com.mythicweapons;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MythicWeapons.MOD_ID);

    /** About three times a player: 1.8 wide, 5.4 tall. */
    public static final RegistryObject<EntityType<FalseGodEntity>> FALSE_GOD = ENTITIES.register("false_god",
            () -> EntityType.Builder.<FalseGodEntity>of(FalseGodEntity::new, MobCategory.MISC)
                    .sized(1.8f, 5.4f).clientTrackingRange(16).fireImmune().build("false_god"));

    private ModEntities() {}
}
