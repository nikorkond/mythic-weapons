package com.mythicweapons.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.item.MythicWeaponItem;
import com.mythicweapons.item.WeaponTheme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import com.mythicweapons.ModBlocks;
import com.mythicweapons.ModItems;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Client only: the weapon screen key, the Power bar, the Power charge clock, cooldowns, tooltip colours. */
public final class ClientEvents {
    public static final KeyMapping WEAPON_INFO = new KeyMapping("key.mythicweapons.weapon_info",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.mythicweapons");

    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(WEAPON_INFO);
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(), "power_bar", PowerHud::render);
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlocks.ALTAR_ENTITY.get(), AltarRenderer::new);
        }

        @SubscribeEvent
        public static void registerDecorations(RegisterItemDecorationsEvent event) {
            for (var item : ModItems.ITEMS.getEntries()) event.register(item.get(), CooldownDecorator.INSTANCE);
        }

        private ModBus() {}
    }

    @Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && !mc.isPaused()) {
                ClientPower.tick();
                ClientCooldowns.tick();
            }
            while (WEAPON_INFO.consumeClick()) {
                if (mc.player != null && mc.screen == null
                        && mc.player.getMainHandItem().getItem() instanceof MythicWeaponItem) {
                    mc.setScreen(new WeaponScreen());
                }
            }
        }

        @SubscribeEvent
        public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientCooldowns.clear();
        }

        /** The Power bar takes the experience bar's place while a mythic weapon is held. */
        @SubscribeEvent
        public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
            if (event.getOverlay().id().equals(VanillaGuiOverlay.EXPERIENCE_BAR.id()) && PowerHud.active()) {
                event.setCanceled(true);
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

        private ForgeBus() {}
    }

    private ClientEvents() {}
}
