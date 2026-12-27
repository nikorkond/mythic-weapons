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
            event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(
                    com.mythicweapons.ModItems.BLOOD_RING.get(),
                    new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood_tier"),
                    (stack, level, entity, seed) -> com.mythicweapons.item.BloodRingItem.tier(stack)));
        }

        /** Blood Sea: midnight, full moon, red fog and blood rain (client/BloodSeaSky). */
        @SubscribeEvent
        public static void registerSkies(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(new net.minecraft.resources.ResourceLocation(MythicWeapons.MOD_ID, "blood_sea"), new BloodSeaSky());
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
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlocks.ALTAR_ENTITY.get(), AltarRenderer::new);
            event.registerEntityRenderer(com.mythicweapons.ModEntities.FALSE_GOD.get(), FalseGodRenderer::new);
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
            }
        }

        @SubscribeEvent
        public static void onMovementInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
            BloodSeaSky.onlyForward(event.getInput());
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            BloodSeaSky.tick(mc);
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
            BloodHearts.clear();
            BloodCharges.clear();
            PurgeSky.clear();
            GodSpeech.clear();
            CorruptedHeart.clear();
        }

        /** The Power bar takes the experience bar's place while a mythic weapon is held. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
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
