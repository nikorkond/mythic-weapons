package com.mythicweapons;

import com.mojang.serialization.Codec;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * The Blood Sea's generator: three layers of bedrock (y 0-2) and the blood (y 3), always at those heights whatever the
 * dimension's floor, and only within GodFalls.WORLD_RADIUS of 0 0; past it nothing (the void). Cut while the chunk is
 * generated, before its light is worked out, so the world stays whole.
 * <p>Worlds made before keep the old flat generator in level.dat, so on loading the Blood Sea its generator is swapped
 * for this one (onLevelLoad).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public class EdgeFlatSource extends FlatLevelSource {
    public static final Codec<EdgeFlatSource> CODEC = FlatLevelGeneratorSettings.CODEC.fieldOf("settings")
            .xmap(EdgeFlatSource::new, FlatLevelSource::settings).codec();

    public static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MythicWeapons.MOD_ID);
    public static final RegistryObject<Codec<EdgeFlatSource>> EDGE_FLAT = GENERATORS.register("edge_flat", () -> CODEC);

    private static final int FLOOR = 0, SEA = 3;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public EdgeFlatSource(FlatLevelGeneratorSettings settings) {
        super(settings);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** Inside the world: the column at x, z is there. */
    public static boolean inside(long x, long z) {
        long r = GodFalls.WORLD_RADIUS;
        return x * x + z * z < r * r;
    }

    private static BlockState layer(int y) {
        if (y >= FLOOR && y < SEA) return Blocks.BEDROCK.defaultBlockState();
        if (y == SEA) return ModFluids.BLOOD_BLOCK.get().defaultBlockState();
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random,
                                                        StructureManager structures, ChunkAccess chunk) {
        Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                if (!inside(x0 + lx, z0 + lz)) continue;
                for (int y = FLOOR; y <= SEA; y++) {
                    BlockState state = layer(y);
                    chunk.setBlockState(pos.set(lx, y, lz), state, false);
                    floor.update(lx, y, lz, state);
                    surface.update(lx, y, lz, state);
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return inside(x, z) ? SEA + 1 : level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] states = new BlockState[level.getHeight()];
        boolean in = inside(x, z);
        for (int i = 0; i < states.length; i++) states[i] = in ? layer(level.getMinBuildHeight() + i) : Blocks.AIR.defaultBlockState();
        return new NoiseColumn(level.getMinBuildHeight(), states);
    }

    /** An old world's Blood Sea (level.dat still says minecraft:flat): its chunk generator becomes this one. */
    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel sea) || sea.dimension() != BloodRingEvent.BLOOD_SEA) return;
        var map = sea.getChunkSource().chunkMap;
        try {
            for (Class<?> c = map.getClass(); c != null; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (!ChunkGenerator.class.isAssignableFrom(field.getType())) continue;
                    field.setAccessible(true);
                    Object old = field.get(map);
                    if (old instanceof EdgeFlatSource) return;
                    if (old instanceof FlatLevelSource flat) {
                        field.set(map, new EdgeFlatSource(flat.settings()));
                        LOGGER.info("Blood Sea: chunk generator swapped for the edge of the world");
                    }
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("Blood Sea: could not swap the chunk generator", e);
        }
    }
}
