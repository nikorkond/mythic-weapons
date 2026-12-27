package com.mythicweapons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MythicWeapons.MOD_ID);

    /**
     * Heartstop (Blood Ring event, the answer "no"): does nothing while it lasts, but when it runs out the heart
     * stops and the player dies (BloodRingEvent.onExpired). Milk takes it away, like any effect.
     */
    public static final RegistryObject<MobEffect> HEARTSTOP = EFFECTS.register("heartstop",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x3A0008) {});

    /**
     * Blood Rage (Blood Ring, right click with an empty hand): +6 attack damage, as much as Strength II, for one blow;
     * BloodRingPower.onRageHit takes it away when the hit lands.
     */
    public static final RegistryObject<MobEffect> BLOOD_RAGE = EFFECTS.register("blood_rage",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x9A0010) {}
                    .addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                            "3f1c6d2a-5b7e-4c19-8e2d-b100d4a9e001", 6.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));

    /** Damage type data/mythicweapons/damage_type/heartstop.json: own death message, goes through everything. */
    public static final ResourceKey<DamageType> HEARTSTOP_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(MythicWeapons.MOD_ID, "heartstop"));

    public static DamageSource heartstop(LivingEntity entity) {
        return new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HEARTSTOP_DAMAGE));
    }

    private ModEffects() {}
}