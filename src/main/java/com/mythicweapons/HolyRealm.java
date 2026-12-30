package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3f;

/**
 * The world of THE HOLY, the Blood Sea's opposite: an endless sea of bright blue water you walk on, under a blinding
 * sun. The prophecy brings you here in a dream (Prophecy): he waits ahead, a hand held out to you, the sun always right
 * behind his head, so his face cannot be seen (client/HolyRenderer, client/HolySky). Walk up to him and he speaks; then
 * the light takes you back to where you were. His orders (HolyQuest) come in the same way, in the sleep after you touched
 * his statue in the Pantheon; from the stone he only reminds.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class HolyRealm {
    /** data/mythicweapons/dimension/holy_sea.json. */
    public static final ResourceKey<Level> HOLY_SEA = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(MythicWeapons.MOD_ID, "holy_sea"));
    /** The water's top block is at y -1 (64 layers from -64), its walkable surface 15/16 up. */
    public static final double SURFACE = -1 + 15 / 16.0;
    static final Vec3 GOD_AT = new Vec3(0.5, SURFACE, 0.5);
    private static final Vec3 ARRIVAL = new Vec3(-16.5, SURFACE + 0.05, 0.5);
    private static final float ARRIVAL_YAW = -90f, ARRIVAL_PITCH = -12f;
    /** This close to him he speaks; further than this from him the light brings you back in front of him. */
    private static final double REACH = 7, LOST = 72;
    /** Ticks until the screen is all white (the player is moved behind it), and until the player can be moved again. */
    private static final int WHITE = 30, SETTLE = 40;
    /** Where they fell asleep: player NBT. */
    private static final String KEY_BACK = "mythicweapons.holyReturn";
    /** Players in the middle of the light. */
    private static final Set<UUID> MOVING = new HashSet<>();
    /** Who is listening to him, and to which speech (a new number each time: leaving the game ends the old one). */
    private static final Map<UUID, Integer> LISTENING = new HashMap<>();
    private static int speeches;

    // ---------- the water ----------

    /** Bright sky blue, opaque like the blood (tools/gen-holy.mjs). */
    private static final ResourceLocation WATER_TEXTURE = new ResourceLocation(MythicWeapons.MOD_ID, "block/holy_water");

    public static final RegistryObject<FluidType> WATER_TYPE = ModFluids.FLUID_TYPES.register("holy_water", () -> new FluidType(FluidType.Properties.create()
            .descriptionId("block.mythicweapons.holy_water").canSwim(true).canDrown(false).canExtinguish(true).supportsBoating(true).fallDistanceModifier(0f)) {
        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return WATER_TEXTURE; }
                @Override public ResourceLocation getFlowingTexture() { return WATER_TEXTURE; }

                @Override
                public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance,
                                               float darkenWorldAmount, Vector3f fluidFogColor) {
                    return new Vector3f(0.45f, 0.8f, 1f);
                }
            });
        }
    });
    public static final RegistryObject<FlowingFluid> WATER = ModFluids.FLUIDS.register("holy_water", () -> new ForgeFlowingFluid.Source(props()));
    public static final RegistryObject<FlowingFluid> FLOWING_WATER = ModFluids.FLUIDS.register("flowing_holy_water", () -> new ForgeFlowingFluid.Flowing(props()));
    public static final RegistryObject<LiquidBlock> WATER_BLOCK = ModBlocks.BLOCKS.register("holy_water",
            () -> new LiquidBlock(WATER, BlockBehaviour.Properties.copy(Blocks.WATER)) {
                /** You walk on it, as on the blood (ModFluids). */
                @Override
                public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
                    return state.getValue(LEVEL) == 0 && context.isAbove(ModFluids.SURFACE_SHAPE, pos, true) ? ModFluids.SURFACE_SHAPE : Shapes.empty();
                }
            });

    private static ForgeFlowingFluid.Properties props() {
        return new ForgeFlowingFluid.Properties(WATER_TYPE, WATER, FLOWING_WATER).block(WATER_BLOCK);
    }

    /** As big as the False God; put there when someone comes, never saved with the world. */
    public static final RegistryObject<EntityType<HolyEntity>> THE_HOLY = ModEntities.ENTITIES.register("the_holy",
            () -> EntityType.Builder.<HolyEntity>of(HolyEntity::new, MobCategory.MISC)
                    .sized(1.8f, 5.4f).clientTrackingRange(16).fireImmune().noSave().noSummon().build("the_holy"));

    /** Loads the class (so all this is in the registers before they are registered). */
    public static void init() {}

    // ---------- there and back ----------

    /** Being moved by the light, or listening to him or to a lesser god. */
    static boolean busy(ServerPlayer p) {
        return MOVING.contains(p.getUUID()) || LISTENING.containsKey(p.getUUID()) || GodScene.busy(p);
    }

    /** From the dream (Prophecy) to his world. */
    static boolean enter(ServerPlayer p) {
        return travel(p, pl -> arrive(pl, pl.getServer().getLevel(HOLY_SEA)));
    }

    /** Through the light onto the sea, remembering the way back; false if that cannot be done now. */
    static boolean travel(ServerPlayer p, Consumer<ServerPlayer> arrive) {
        ServerLevel sea = p.getServer().getLevel(HOLY_SEA);
        if (sea == null || p.level() == sea || MOVING.contains(p.getUUID())) return false;
        CompoundTag back = new CompoundTag();
        back.putString("Level", p.level().dimension().location().toString());
        back.putDouble("X", p.getX());
        back.putDouble("Y", p.getY());
        back.putDouble("Z", p.getZ());
        back.putFloat("Yaw", p.getYRot());
        back.putFloat("Pitch", p.getXRot());
        p.getPersistentData().put(KEY_BACK, back);
        BloodRingEvent.sound(p, SoundEvents.BELL_RESONATE, 1f, 1.3f, Vec3.ZERO);
        throughLight(p, pl -> {
            pl.setForcedPose(null);
            arrive.accept(pl);
            BloodRingEvent.sound(pl, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.4f, Vec3.ZERO);
        });
        return true;
    }

    private static void arrive(ServerPlayer p, ServerLevel sea) {
        p.stopRiding();
        p.teleportTo(sea, ARRIVAL.x, ARRIVAL.y, ARRIVAL.z, ARRIVAL_YAW, ARRIVAL_PITCH);
        p.fallDistance = 0;
    }

    /** Back to where they fell asleep; without that (came by command), to their spawn point. */
    static void leave(ServerPlayer p) {
        CompoundTag back = p.getPersistentData().getCompound(KEY_BACK);
        p.getPersistentData().remove(KEY_BACK);
        ResourceLocation id = ResourceLocation.tryParse(back.getString("Level"));
        ServerLevel level = back.isEmpty() || id == null ? null : p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null) BloodRingEvent.sendHome(p);
        else p.teleportTo(level, back.getDouble("X"), back.getDouble("Y"), back.getDouble("Z"), back.getFloat("Yaw"), back.getFloat("Pitch"));
        p.fallDistance = 0;
        BloodRingEvent.sound(p, SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.4f, Vec3.ZERO);
        MinecraftServer server = p.getServer();
        UUID who = p.getUUID();
        boolean dreamt = Prophecy.wake(p);
        Fx.later(dreamt ? 110 : 50, () -> BloodRingEvent.withPlayer(server, who, HolyQuest::back)); // when the light has faded, or the eyes are open
    }

    /** Close enough: he speaks and they stand and listen, their eyes turned to him (client/HolySky.look); then the light. */
    private static void speak(ServerPlayer p) {
        boolean dream = Prophecy.dreaming(p);
        int[][] lines = dream ? Prophecy.SPEECH : HolyQuest.dream(p);
        int end = length(lines) + 10;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, end, 255, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, end, -10, false, false, false)); // below zero: no jumping
        say(p, lines, pl -> pl.level().dimension() == HOLY_SEA, pl -> {
            if (!dream) HolyQuest.dreamt(pl);
            throughLight(pl, HolyRealm::leave);
        });
    }

    /** Right click on a god's statue (block/StatueBlock): he speaks from the stone. THE HOLY only if there is nothing new; else he comes in their sleep. */
    public static void talk(ServerPlayer p, BlockPos statue, HolyQuest.God god) {
        if (busy(p) || Prophecy.dreaming(p)) return;
        if (god == HolyQuest.God.THE_HOLY && HolyQuest.hasNews(p)) {
            GodScene.call(p, statue, Prophecy.HOLY, SoundEvents.BELL_RESONATE, net.minecraft.core.particles.ParticleTypes.END_ROD);
            return;
        }
        Level level = p.level();
        say(p, HolyQuest.speech(p, god), pl -> pl.level() == level && pl.distanceToSqr(Vec3.atCenterOf(statue)) < 16 * 16, pl -> {
            HolyQuest.heard(pl, god);
            HolyQuest.back(pl);
            if (god == HolyQuest.God.THE_HOLY) Bible.giveAgain(pl);
        });
    }

    private static int length(int[][] lines) {
        int end = 20;
        for (int[] line : lines) end += line[1];
        return end;
    }

    /** His lines one by one, as long as they stay; then what follows. THE HOLY sounds like a bell. */
    static void say(ServerPlayer p, int[][] lines, Predicate<ServerPlayer> stays, Consumer<ServerPlayer> then) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        int speech = ++speeches, end = length(lines), t = 10;
        LISTENING.put(id, speech);
        ModNetwork.sendWhisper(p, 0, end); // no chat while he speaks
        for (int[] line : lines) {
            Fx.later(t, () -> listener(server, id, speech, stays, pl -> {
                ModNetwork.sendWhisper(pl, -13, line[0]);
                LesserGod lesser = LesserGod.speaking(line[0]);
                BloodRingEvent.sound(pl, lesser != null ? lesser.voice : SoundEvents.BELL_RESONATE, lesser == LesserGod.XIUHTECUHTLI ? 0.5f : 1f, lesser != null ? 0.5f : 0.8f, new Vec3(0, 3, 0));
                BloodRingEvent.sound(pl, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, lesser != null ? 0.8f : 0.6f, new Vec3(0, 3, 0));
            }));
            t += line[1];
        }
        Fx.later(end, () -> listener(server, id, speech, stays, pl -> {
            LISTENING.remove(id);
            ModNetwork.sendWhisper(pl, -13, 0);
            then.accept(pl);
        }));
    }

    /** He breaks off. */
    static void hush(ServerPlayer p) {
        if (LISTENING.remove(p.getUUID()) != null) ModNetwork.sendWhisper(p, -13, 0);
    }

    /** Only while they are still there, listening to that same speech; walking away ends it. */
    private static void listener(MinecraftServer server, UUID id, int speech, Predicate<ServerPlayer> stays, Consumer<ServerPlayer> action) {
        if (!Integer.valueOf(speech).equals(LISTENING.get(id))) return;
        BloodRingEvent.withPlayer(server, id, pl -> {
            if (pl.isAlive() && stays.test(pl)) action.accept(pl);
            else {
                LISTENING.remove(id);
                ModNetwork.sendWhisper(pl, -13, 0);
                ModNetwork.sendWhisper(pl, 0, 0);
            }
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LISTENING.remove(event.getEntity().getUUID());
    }

    /** The screen goes white (client/HolyLight), then the move happens behind it. */
    static void throughLight(ServerPlayer p, Consumer<ServerPlayer> move) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        MOVING.add(id);
        ModNetwork.sendWhisper(p, -12, WHITE);
        Fx.later(WHITE + 4, () -> BloodRingEvent.withPlayer(server, id, move.andThen(pl -> ModNetwork.sendWhisper(pl, -12, 0))));
        Fx.later(WHITE + 4 + SETTLE, () -> MOVING.remove(id));
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.dimension() != HOLY_SEA
                || !(event.level instanceof ServerLevel sea) || sea.players().isEmpty()) return;
        if (sea.getGameTime() % 10 == 0 && sea.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(GOD_AT)))
                && sea.players().stream().anyMatch(p -> !GodScene.near(p)) && sea.getEntitiesOfClass(HolyEntity.class, new AABB(GOD_AT, GOD_AT).inflate(8)).isEmpty()) {
            HolyEntity god = THE_HOLY.get().create(sea);
            if (god != null) {
                god.moveTo(GOD_AT.x, GOD_AT.y, GOD_AT.z, 90f, 0f);
                sea.addFreshEntity(god);
            }
        }
        for (ServerPlayer p : java.util.List.copyOf(sea.players())) {
            if (!p.isAlive() || MOVING.contains(p.getUUID()) || LISTENING.containsKey(p.getUUID())) continue;
            if (GodScene.near(p)) {
                GodScene.tick(p);
                continue;
            }
            double dx = p.getX() - GOD_AT.x, dz = p.getZ() - GOD_AT.z, d = dx * dx + dz * dz;
            if (d < REACH * REACH) speak(p);
            else if (d > LOST * LOST) throughLight(p, pl -> arrive(pl, sea)); // the sea has no end: back in front of him
        }
    }

    private HolyRealm() {}
}
