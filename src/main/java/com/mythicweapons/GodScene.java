package com.mythicweapons;

import com.mythicweapons.network.ModNetwork;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

/**
 * Meeting a lesser god (LesserGod). After the first click on his statue your next sleep (Prophecy) takes you onto THE HOLY's sea, far from THE HOLY,
 * where the god's own structure stands. He stands before it, his back to you, and looks at it. He vanishes, stands before
 * you, tells of himself and gives his order (HolyQuest); then the light takes you back. Later his statue speaks where it
 * stands, like THE HOLY's.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class GodScene {
    /** Every visitor has a structure of their own, so two can talk at once: along z, far from THE HOLY at 0 0; the gods along x. */
    private static final int FROM = 1000, FIRST = 2000, APART = 512;
    /** In blocks from the structure's near side, straight before its middle: where he stands, and where you do (all of it in view). */
    private static final double HIS = 2.5, YOURS = 15.5;
    /** Alyg waits further out, and you begin in the dark, far to one side: blocks, as above; this close you have found him; this far you are lost. */
    private static final double ALYG_HIS = 8, ALYG_YOURS = 29, FOUND = 4.5, LOST = 60;
    /** How far from you he stands when he has come down. */
    private static final double BEFORE_YOU = 4.5;
    /** Ticks: until the light has faded and he speaks; until Alyg's bell rings; from vanishing to standing before you; then to his words. */
    private static final int LOOK = 95, DARK = 30, GONE = 16, STARE = 45;

    /** Twice a player, less than THE HOLY; put there for the talk, never saved with the world. */
    public static final RegistryObject<EntityType<LesserGodEntity>> LESSER_GOD = ModEntities.ENTITIES.register("lesser_god",
            () -> EntityType.Builder.<LesserGodEntity>of(LesserGodEntity::new, MobCategory.MISC)
                    .sized(1.2f, 4f).clientTrackingRange(16).fireImmune().noSave().noSummon().build("lesser_god"));

    /** One talk on the sea. */
    private static final class Scene {
        final LesserGod who;
        final int slot;
        LesserGodEntity god;
        /** Alyg: where they began, how far he was when he last said warmer or colder, ticks to the next bell. */
        Vec3 began;
        double mark;
        int bell;
        /** His first words are over (only then warmer and colder); they stand before him. */
        boolean guided, found;

        Scene(LesserGod who, int slot) {
            this.who = who;
            this.slot = slot;
        }
    }

    private static final Map<UUID, Scene> SCENES = new HashMap<>();

    /** Loads the class (so they are in the register before it is registered). */
    public static void init() {}

    /** Standing before a god's structure: there you cannot walk away (client/HolySky.still). */
    public static boolean near(Player p) {
        return p.level().dimension() == HolyRealm.HOLY_SEA && p.getZ() > FROM;
    }

    static boolean busy(ServerPlayer p) {
        return SCENES.containsKey(p.getUUID());
    }

    /** Right click on his statue: the first time he promises to come in a dream, later he speaks from the stone. */
    public static void talk(ServerPlayer p, BlockPos statue, LesserGod who) {
        if (HolyQuest.isNew(p, who.quest)) {
            if (Rank.earned(p).atLeast(who.needs())) call(p, statue, who.id, who.voice, who.sparks);
            else p.displayClientMessage(Component.translatable("message.mythicweapons.rank.too_low", Component.translatable("entity.mythicweapons." + who.id), who.needs().title()), true);
        }
        else HolyRealm.talk(p, statue, who.quest);
    }

    /** The statue hears; he himself comes in their sleep (Prophecy). */
    static void call(ServerPlayer p, BlockPos statue, String god, net.minecraft.sounds.SoundEvent voice, net.minecraft.core.particles.ParticleOptions sparks) {
        if (HolyRealm.busy(p) || Prophecy.dreaming(p)) return;
        Prophecy.invite(p, god);
        p.displayClientMessage(Component.translatable("message.mythicweapons.god.in_dream", Component.translatable("entity.mythicweapons." + god))
                .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        BloodRingEvent.sound(p, voice, 0.7f, 0.5f, Vec3.ZERO);
        BloodRingEvent.sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.6f, Vec3.ZERO);
        Vec3 at = Vec3.atCenterOf(statue);
        p.serverLevel().sendParticles(p, sparks, false, at.x, at.y + 1, at.z, 25, 0.6, 1, 0.6, 0.02);
    }

    /** To him; false if they are in the middle of something else. */
    static boolean start(ServerPlayer p, LesserGod who) {
        if (!p.isAlive() || HolyRealm.busy(p) || Prophecy.dreaming(p) || p.level().dimension() == HolyRealm.HOLY_SEA) return false;
        return HolyRealm.travel(p, pl -> begin(pl, who));
    }

    // ---------- the scene ----------

    private static void begin(ServerPlayer p, LesserGod who) {
        ServerLevel sea = p.getServer().getLevel(HolyRealm.HOLY_SEA);
        int slot = 0;
        while (taken(slot)) slot++;
        Scene scene = new Scene(who, slot);
        BlockPos corner = new BlockPos(cornerX(who), 0, FIRST + slot * APART);
        Vec3i size = build(sea, corner, who);
        double side = corner.getX() + (who.fromEast ? size.getX() : 0), z = corner.getZ() + size.getZ() / 2.0;
        int out = who.fromEast ? 1 : -1;
        boolean dark = who == LesserGod.ALYG;
        double aside = dark ? (sea.random.nextBoolean() ? 1 : -1) * (5 + sea.random.nextInt(8)) : 0;
        Vec3 at = new Vec3(side + out * (dark ? ALYG_YOURS : YOURS), HolyRealm.SURFACE + 0.05, z + aside), his = new Vec3(side + out * (dark ? ALYG_HIS : HIS), HolyRealm.SURFACE, z);
        Vec3 view = new Vec3(corner.getX() + size.getX() / 2.0, who.viewY, z).subtract(at.add(0, p.getEyeHeight(), 0));
        p.stopRiding();
        p.teleportTo(sea, at.x, at.y, at.z, dark ? sea.random.nextFloat() * 360 : (float) (Mth.atan2(view.z, view.x) * Mth.RAD_TO_DEG) - 90f,
                dark ? 0 : (float) -(Mth.atan2(view.y, view.horizontalDistance()) * Mth.RAD_TO_DEG));
        if (dark) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 500, 0, false, false, false));
        scene.began = at;
        scene.mark = at.distanceTo(his);
        p.fallDistance = 0;
        SCENES.put(p.getUUID(), scene);
        scene.god = put(sea, his, who, true);
        ModNetwork.sendWhisper(p, 0, LOOK + 20); // no chat
        then(p, scene, LOOK - 40, pl -> BloodRingEvent.sound(pl, who.voice, 0.6f, 0.5f, new Vec3(0, 2, 0)));
        then(p, scene, LOOK, pl -> {
            if (!scene.found) HolyRealm.say(pl, who.greeting, GodScene::near, listener -> {
                if (dark) scene.guided = true;
                else comeDown(listener, scene);
            });
        });
        if (dark) then(p, scene, DARK, pl -> walk(pl, scene)); // they may set off before he has spoken
    }

    /** Alyg's dark: a bell rings where he is, the closer the faster; they walk to it, and then they see. */
    private static void walk(ServerPlayer p, Scene scene) {
        if (scene.god == null) return;
        Vec3 way = scene.god.position().subtract(p.position()).multiply(1, 0, 1);
        double far = way.length();
        if (far < FOUND) {
            p.removeEffect(MobEffects.BLINDNESS);
            scene.god.be(scene.who, false);
            scene.found = true;
            HolyRealm.hush(p); // the rest of his first words
            flash(p.serverLevel(), scene.god.position().add(0, 2, 0), scene.who);
            Fx.shockwave(p.serverLevel(), ParticleTypes.END_ROD, scene.god.position().add(0, 0.15, 0), 4, 8);
            BloodRingEvent.sound(p, scene.who.move, 1f, 1.1f, Vec3.ZERO);
            BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 1f, 0.5f, way);
            then(p, scene, STARE, pl -> tale(pl, scene.who));
            return;
        }
        if (far > LOST) p.teleportTo(p.serverLevel(), scene.began.x, scene.began.y, scene.began.z, p.getYRot(), p.getXRot());
        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0, false, false, false));
        if (Math.abs(far - scene.mark) > 6) {
            if (scene.guided) ModNetwork.sendWhisper(p, -13, far < scene.mark ? LesserGod.WARMER : LesserGod.COLDER);
            scene.mark = far;
        }
        scene.bell -= 2;
        if (scene.bell <= 0) {
            scene.bell = (int) (8 + far);
            BloodRingEvent.sound(p, SoundEvents.BELL_BLOCK, 1f, 0.9f, way.normalize().scale(Math.min(far, 3 + far * 0.3)));
        }
        then(p, scene, 2, pl -> walk(pl, scene));
    }

    private static int cornerX(LesserGod who) {
        return who.ordinal() * 1024;
    }

    private static boolean taken(int slot) {
        return SCENES.values().stream().anyMatch(s -> s.slot == slot);
    }

    private static LesserGodEntity put(ServerLevel sea, Vec3 at, LesserGod who, boolean watching) {
        LesserGodEntity god = LESSER_GOD.get().create(sea);
        if (god == null) return null;
        god.be(who, watching);
        god.moveTo(at.x, at.y, at.z, who.fromEast ? 90f : -90f, 0f); // to the structure
        sea.addFreshEntity(god);
        return god;
    }

    /** He is gone from his structure, and stands before them. */
    private static void comeDown(ServerPlayer p, Scene scene) {
        ServerLevel sea = p.serverLevel();
        LesserGod who = scene.who;
        Vec3 from = scene.god == null ? p.position().add(20, 0, 0) : scene.god.position();
        if (scene.god != null) scene.god.discard();
        flash(sea, from.add(0, 2, 0), who);
        BloodRingEvent.sound(p, who.move, 1f, 0.7f, Vec3.ZERO);
        then(p, scene, GONE, pl -> {
            Vec3 way = from.subtract(pl.position()).multiply(1, 0, 1).normalize().scale(BEFORE_YOU);
            Vec3 at = new Vec3(pl.getX() + way.x, HolyRealm.SURFACE, pl.getZ() + way.z);
            scene.god = put(sea, at, who, false);
            flash(sea, at.add(0, 2, 0), who);
            Fx.shockwave(sea, who == LesserGod.XIUHTECUHTLI ? ParticleTypes.FLAME : ParticleTypes.END_ROD, at.add(0, 0.15, 0), 4, 8);
            BloodRingEvent.sound(pl, who.move, 1f, 1.1f, Vec3.ZERO);
            BloodRingEvent.sound(pl, SoundEvents.BELL_BLOCK, 1f, 0.5f, way);
        });
        then(p, scene, GONE + STARE, pl -> tale(pl, who));
    }

    /** Who he is and what he wants; then back. */
    private static void tale(ServerPlayer p, LesserGod who) {
        HolyRealm.say(p, who.tale, GodScene::near, listener -> {
            HolyQuest.heard(listener, who.quest);
            HolyRealm.throughLight(listener, back -> {
                end(back.getUUID());
                HolyRealm.leave(back);
            });
        });
    }

    private static void flash(ServerLevel sea, Vec3 at, LesserGod who) {
        sea.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 50, 0.5, 1, 0.5, 0.08);
        sea.sendParticles(who.sparks, at.x, at.y, at.z, 60, 0.7, 1.2, 0.7, who == LesserGod.KAIROS ? 0.5 : 0.06);
    }

    /** Later in the same talk, if it is still going on. */
    private static void then(ServerPlayer p, Scene scene, int ticks, Consumer<ServerPlayer> action) {
        MinecraftServer server = p.getServer();
        UUID id = p.getUUID();
        Fx.later(ticks, () -> {
            if (SCENES.get(id) == scene) BloodRingEvent.withPlayer(server, id, action);
        });
    }

    private static void end(UUID id) {
        Scene scene = SCENES.remove(id);
        if (scene != null && scene.god != null) scene.god.discard();
    }

    /** They stand here but nothing is going on (left the game in the middle): the talk begins again, or they go back. */
    static void tick(ServerPlayer p) {
        if (SCENES.containsKey(p.getUUID())) return;
        LesserGod who = LesserGod.values()[Mth.clamp((int) Math.round(p.getX() / 1024), 0, LesserGod.values().length - 1)];
        HolyRealm.throughLight(p, HolyQuest.isNew(p, who.quest) ? pl -> begin(pl, who) : HolyRealm::leave);
    }

    /** Died or was taken away in the middle. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SCENES.isEmpty()) return;
        for (UUID id : List.copyOf(SCENES.keySet())) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || !near(p)) end(id);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        end(event.getEntity().getUUID());
    }

    // ---------- the structure ----------

    /**
     * Puts the structure on the water (again each time, so a newly saved one replaces the old) and its foot into the
     * water. A redstone block is only a mark and is left out. Returns its size.
     */
    private static Vec3i build(ServerLevel sea, BlockPos corner, LesserGod who) {
        StructureTemplate made = sea.getStructureManager().getOrCreate(who.structure);
        StructurePlaceSettings as = new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(true);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        made.placeInWorld(sea, corner, corner, as, sea.random, flags);
        var size = made.getSize();
        for (int x = 0; x < size.getX(); x++) for (int z = 0; z < size.getZ(); z++) {
            BlockState foot = sea.getBlockState(corner.offset(x, 0, z));
            sea.setBlock(corner.offset(x, -1, z), foot.isAir() ? HolyRealm.WATER_BLOCK.get().defaultBlockState() : foot, flags);
        }
        for (var mark : made.filterBlocks(corner, as, Blocks.REDSTONE_BLOCK)) sea.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), flags);
        return size;
    }

    private GodScene() {}
}
