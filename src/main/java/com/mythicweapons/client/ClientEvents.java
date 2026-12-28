package com.mythicweapons.client;

import com.mythicweapons.EnderChestGuard;
import com.mythicweapons.MythicWeapons;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.client.event.ScreenEvent;
import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.WeaponTheme;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import com.mythicweapons.ModBlocks;
import com.mythicweapons.ModItems;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client only: the Power bar, the Power charge clock, cooldowns, tooltip colours. */
public final class ClientEvents {
    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        /** "mythicweapons:blood_tier" for the ring's model: tier II (after the Purge) shows the ring with its stone. */
        @SubscribeEvent
        public static void clientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                net.minecraft.client.renderer.item.ItemProperties.register(
                        com.mythicweapons.ModItems.BLOOD_RING.get(),
                        new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood_tier"),
                        (stack, level, entity, seed) -> com.mythicweapons.item.BloodRingItem.tier(stack));
                // the Compass of the Blood Moon: the vanilla needle, pointing to the spawn
                net.minecraft.client.renderer.item.ItemProperties.register(
                        com.mythicweapons.ModItems.BLOOD_COMPASS.get(), new net.minecraft.resources.ResourceLocation("angle"),
                        new net.minecraft.client.renderer.item.CompassItemPropertyFunction(
                                (level, stack, entity) -> net.minecraft.world.item.CompassItem.getSpawnPosition(level)));
            });
        }

        /** Blood Sea: midnight, full moon, red fog and blood rain (client/BloodSeaSky). */
        @SubscribeEvent
        public static void registerSkies(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood_sea"), new BloodSeaSky());
            event.register(new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "holy_sea"), new HolySky());
            // the overworld as vanilla, plus the Purge's blood moon
            event.register(net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, new PurgeSky());
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(), "power_bar", PowerHud::render);
            event.registerAbove(VanillaGuiOverlay.FOOD_LEVEL.id(), "blood_charges", (gui, g, partialTick, width, height) -> BloodCharges.render(gui, g, width, height));
        event.registerBelowAll("purge_tint", (gui, g, partialTick, width, height) -> PurgeSky.renderTint(g, width, height));
        event.registerAboveAll("blood_whispers", WhisperOverlay::render);
        event.registerAboveAll("vessel_screen", (gui, g, pt, w, h) -> CorruptedHeart.renderScreen(g, w, h));
        event.registerAboveAll("false_god_speech", GodSpeech::render);
        event.registerAboveAll("blood_shatter", (gui, g, partialTick, width, height) -> ShatterOverlay.render(g, width, height));
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "holy_quest", (gui, g, partialTick, width, height) -> HolyQuestHud.render(g, width, height));
        event.registerAboveAll("pantheon", (gui, g, partialTick, width, height) -> PantheonHud.render(g, partialTick, width, height));
        event.registerAboveAll("dream", (gui, g, partialTick, width, height) -> DreamScene.render(g, partialTick, width, height));
        event.registerAboveAll("cross_scene", (gui, g, partialTick, width, height) -> CrossSceneView.render(g, partialTick, width, height));
        event.registerAboveAll("holy_light", (gui, g, partialTick, width, height) -> HolyLight.render(g, width, height));
        }

        @SubscribeEvent
        public static void registerKeys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
            event.register(HolyQuestHud.KEY);
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlocks.ALTAR_ENTITY.get(), AltarRenderer::new);
            event.registerBlockEntityRenderer(com.mythicweapons.RitualBlocks.BLOOD_HEART_ENTITY.get(), BloodAltarRenderer::new);
            event.registerBlockEntityRenderer(com.mythicweapons.PantheonBlocks.STATUE_ENTITY.get(), StatueRenderer::new);
            event.registerBlockEntityRenderer(com.mythicweapons.PantheonBlocks.CAULDRON_ENTITY.get(), HolyCauldronRenderer::new);
            event.registerEntityRenderer(com.mythicweapons.ModEntities.FALSE_GOD.get(), FalseGodRenderer::new);
            event.registerEntityRenderer(com.mythicweapons.HolyRealm.THE_HOLY.get(), HolyRenderer::new);
            event.registerEntityRenderer(com.mythicweapons.GodScene.LESSER_GOD.get(), LesserGodRenderer::new);
        }

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            CrossSceneRenderer.create(event.getContext());
        }

        /** Blood potions take their potion's colour, like vanilla ones (layer 0: the liquid). */
        @SubscribeEvent
        public static void registerItemColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
            event.register((stack, layer) -> layer == 0 ? net.minecraft.world.item.alchemy.PotionUtils.getColor(
                            net.minecraft.world.item.alchemy.PotionUtils.getCustomEffects(stack)) : -1, // of its own effects: it has no vanilla potion
                    ModItems.BLOOD_POTION.get());
        }

        /** The water in a holy cauldron: its own colour for each size. */
        @SubscribeEvent
        public static void registerBlockColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
            event.register((state, level, pos, tint) -> {
                var water = state.getValue(com.mythicweapons.block.HolyCauldronBlock.WATER);
                return water == com.mythicweapons.block.HolyCauldronBlock.Water.PLAIN && level != null && pos != null
                        ? net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos) : water.color;
            }, com.mythicweapons.PantheonBlocks.CAULDRON.get());
        }

        @SubscribeEvent
        public static void registerDecorations(RegisterItemDecorationsEvent event) {
            for (var item : ModItems.ITEMS.getEntries()) event.register(item.get(), CooldownDecorator.INSTANCE);
        }

        private ModBus() {}
    }

    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, value = Dist.CLIENT)
    public static final class ForgeBus {
        /** Blood hearts over the gold ones the Blood Ring gives. */
        @SubscribeEvent
        public static void onOverlayPost(RenderGuiOverlayEvent.Post event) {
            if (event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id())) {
                BloodHearts.render(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
                CorruptedHeart.render(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
            }
        }

        /** Blood Ring: right click into the air with an empty hand uses its ability (on the server). */
        @SubscribeEvent
        public static void onRightClickEmpty(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickEmpty event) {
            if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !event.getEntity().getMainHandItem().isEmpty()) return;
            if (!com.mythicweapons.BloodRingEvent.hasBlood(event.getEntity())) return;
            com.mythicweapons.network.ModNetwork.sendBloodAbility();
            event.getEntity().swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }

        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                BloodSeaSky.lookAtRing(Minecraft.getInstance(), event.renderTickTime);
                CorruptedHeart.steer(Minecraft.getInstance(), event.renderTickTime);
                HolySky.look(Minecraft.getInstance(), event.renderTickTime);
                CrossSceneView.frame(Minecraft.getInstance(), event.renderTickTime);
            }
        }

        /** THE HOLY's sea: the fog's colour and the sun's path on the water. */
        @SubscribeEvent
        public static void onFogColor(net.minecraftforge.client.event.ViewportEvent.ComputeFogColor event) {
            HolySky.fogColor(event);
            CrossSceneView.fogColor(event);
        }

        @SubscribeEvent
        public static void onFog(net.minecraftforge.client.event.ViewportEvent.RenderFog event) {
            HolySky.fog(event);
            CrossSceneView.fog(event);
        }

        @SubscribeEvent
        public static void onRenderStage(net.minecraftforge.client.event.RenderLevelStageEvent event) {
            HolySky.renderPath(event);
            CrossSceneFx.renderStage(event);
        }

        @SubscribeEvent
        public static void onMovementInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
            BloodSeaSky.onlyForward(event.getInput());
            DreamScene.still(event.getInput());
            HolySky.still(event.getInput());
        }

        /** The prophecy's cutscene: lying down, no hand, no clicking. */
        @SubscribeEvent
        public static void onCamera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
            DreamScene.camera(event);
            CrossSceneView.angles(event);
        }

        @SubscribeEvent
        public static void onFov(net.minecraftforge.client.event.ViewportEvent.ComputeFov event) {
            CrossSceneView.fov(event);
        }

        /** The Golden Cross's scene: both players in their own poses. */
        @SubscribeEvent
        public static void onRenderPlayer(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
            CrossSceneRenderer.onRender(event);
        }

        @SubscribeEvent
        public static void onHand(net.minecraftforge.client.event.RenderHandEvent event) {
            if (DreamScene.active() || CrossSceneView.watching()) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onClick(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
            if (!DreamScene.active()) return;
            event.setCanceled(true);
            event.setSwingHand(false);
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            BloodSeaSky.tick(mc);
            HolyQuestHud.tick();
            DreamScene.tick(mc);
            PantheonHud.tick(mc);
            CrossSceneView.tick(mc);
            if (mc.player != null && !mc.isPaused()) {
                ClientPower.tick();
                ClientCooldowns.tick();
            }
        }

        @SubscribeEvent
        public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientCooldowns.clear();
            WhisperOverlay.clear();
            ShatterOverlay.clear();
            HolyLight.clear();
            HolyQuestHud.clear();
            com.mythicweapons.Rank.clearClient();
            DreamScene.clear();
            CrossSceneView.clear();
            PantheonHud.clear();
            BloodHearts.clear();
            BloodCharges.clear();
            PurgeSky.clear();
            GodSpeech.clear();
            CorruptedHeart.clear();
        }

        /** The Power bar takes the experience bar's place while a mythic weapon is held. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
            if (CrossSceneView.watching() && !event.getOverlay().id().getPath().equals("cross_scene")) {
                event.setCanceled(true);
                return;
            }
            if (DreamScene.active() && event.getOverlay().id().getNamespace().equals("minecraft")) {
                event.setCanceled(true); // a cutscene: no hotbar, hearts, crosshair
                return;
            }
            if (event.getOverlay().id().equals(VanillaGuiOverlay.EXPERIENCE_BAR.id()) && PowerHud.active()) {
                event.setCanceled(true);
            }
            if (event.getOverlay().id().equals(VanillaGuiOverlay.CHAT_PANEL.id()) && WhisperOverlay.chatHidden()) {
                event.setCanceled(true); // Blood Ring event: no chat
            }
        }

        /** Mythic weapon tooltips get the weapon's background and border colours. */
        @SubscribeEvent
        public static void onTooltipColor(RenderTooltipEvent.Color event) {
            if (!(event.getItemStack().getItem() instanceof MythicWeaponItem weapon)) return;
            WeaponTheme t = WeaponTheme.of(weapon.getWeaponId());
            event.setBackground(t.tooltipBg());
            event.setBorderStart(t.borderTop());
            event.setBorderEnd(t.borderBottom());
        }

        /** Same ender chest rule as the server (EnderChestGuard), so a refused weapon does not flicker into the slot. */
        @SubscribeEvent
        public static void onScreenInit(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof ContainerScreen screen
                    && screen.getTitle().getContents() instanceof TranslatableContents title
                    && title.getKey().equals("container.enderchest")) {
                EnderChestGuard.protect(screen.getMenu());
            }
        }

        private ForgeBus() {}
    }

    private ClientEvents() {}
}
