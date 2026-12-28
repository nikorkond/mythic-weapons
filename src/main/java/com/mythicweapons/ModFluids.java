package com.mythicweapons;

import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3f;

/** Blood: red water you cannot see through, the sea of the Blood Sea dimension (Blood Ring event, phase two). No bucket. */
public final class ModFluids {
    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, MythicWeapons.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, MythicWeapons.MOD_ID);

    /** Dark blood red; full alpha and the solid render layer make it opaque. */
    public static final int BLOOD_TINT = 0xFF5E000C;

    public static final RegistryObject<FluidType> BLOOD_TYPE = FLUID_TYPES.register("blood", () -> new FluidType(FluidType.Properties.create()
            .descriptionId("block.mythicweapons.blood")
            .canSwim(true).canDrown(true).canExtinguish(true).supportsBoating(true)
            .fallDistanceModifier(0f).density(1200).viscosity(1500)
            .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
            .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)) {
        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return new ResourceLocation("block/water_still"); }
                @Override public ResourceLocation getFlowingTexture() { return new ResourceLocation("block/water_flow"); }
                @Override public ResourceLocation getOverlayTexture() { return new ResourceLocation("block/water_overlay"); }
                @Override public int getTintColor() { return BLOOD_TINT; }

                @Override
                public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance,
                                               float darkenWorldAmount, Vector3f fluidFogColor) {
                    return new Vector3f(0.25f, 0f, 0.02f);
                }
            });
        }
    });

    public static final RegistryObject<FlowingFluid> BLOOD = FLUIDS.register("blood", () -> new ForgeFlowingFluid.Source(props()));
    public static final RegistryObject<FlowingFluid> FLOWING_BLOOD = FLUIDS.register("flowing_blood", () -> new ForgeFlowingFluid.Flowing(props()));

    public static final RegistryObject<LiquidBlock> BLOOD_BLOCK = ModBlocks.BLOCKS.register("blood",
            () -> new LiquidBlock(BLOOD, BlockBehaviour.Properties.copy(Blocks.WATER).mapColor(MapColor.COLOR_RED)) {
                /**
                 * You walk on the blood: anything above a still blood block stands on it, just over the surface.
                 * Running and falling blood (the falls at the edge of the world) is solid all through: a wall of blood.
                 */
                @Override
                public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(net.minecraft.world.level.block.state.BlockState state,
                        net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
                        net.minecraft.world.phys.shapes.CollisionContext context) {
                    // only for entities: the fluid itself asks with no entity, and a solid shape there stopped it flowing (the falls)
                    if (state.getValue(LEVEL) != 0) return context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext e && e.getEntity() != null
                            ? net.minecraft.world.phys.shapes.Shapes.block() : net.minecraft.world.phys.shapes.Shapes.empty();
                    return context.isAbove(SURFACE_SHAPE, pos, true)
                            ? SURFACE_SHAPE : net.minecraft.world.phys.shapes.Shapes.empty();
                }
            });

    /** Just over the drawn surface of a source block (8/9 high), so standing on it does not count as being in it. */
    public static final net.minecraft.world.phys.shapes.VoxelShape SURFACE_SHAPE =
            net.minecraft.world.level.block.Block.box(0, 0, 0, 16, 15, 16);

    private static ForgeFlowingFluid.Properties props() {
        // spreads one block only: the falls at the edge of the world (GodFalls) settle at once, even at its bottom
        return new ForgeFlowingFluid.Properties(BLOOD_TYPE, BLOOD, FLOWING_BLOOD).block(BLOOD_BLOCK).levelDecreasePerBlock(7);
    }

    private ModFluids() {}
}