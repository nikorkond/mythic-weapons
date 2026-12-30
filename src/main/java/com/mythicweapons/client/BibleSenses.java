package com.mythicweapons.client;

import com.mythicweapons.BiblePowers;
import com.mythicweapons.HolyRealm;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.item.BlindfoldItem;
import com.mythicweapons.network.BiblePowersPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The two upgrades of the Bible that only the player's own game can keep: running while hungry, seeing while blind (BiblePowers). */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID, value = Dist.CLIENT)
public final class BibleSenses {
    /** The game lets nobody run with this much food or less. */
    private static final int TOO_HUNGRY = 6;

    private static boolean runs, sees;
    /** The true food, while the game believes there is more; -1 = it knows the truth. */
    private static int food = -1;

    private BibleSenses() {}

    public static void receive(BiblePowersPacket packet) {
        runs = packet.runs();
        sees = packet.sees();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        runs = sees = false;
        food = -1;
        BiblePowers.clientDigging = 0;
    }

    /** Right after this the game asks whether they may run; it believes in one point more until the end of the tick. */
    @SubscribeEvent
    public static void onMove(MovementInputUpdateEvent event) {
        int now = event.getEntity().getFoodData().getFoodLevel();
        if (!runs || now > TOO_HUNGRY) return;
        food = now;
        event.getEntity().getFoodData().setFoodLevel(TOO_HUNGRY + 1);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || food < 0 || event.player != Minecraft.getInstance().player) return;
        event.player.getFoodData().setFoodLevel(food);
        food = -1;
    }

    /**
     * Blindness goes away only here: on the server it is still there, for Alyg's order counts it. Not the kind without
     * particles, unless it comes from Alyg's cloth: that is a scene of the mod, which has to be dark.
     */
    @SubscribeEvent
    public static void onRender(TickEvent.RenderTickEvent event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (event.phase != TickEvent.Phase.START || !sees || p == null || p.level().dimension() == HolyRealm.HOLY_SEA) return;
        MobEffectInstance blind = p.getEffect(MobEffects.BLINDNESS);
        if (blind != null && (blind.isVisible() || p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof BlindfoldItem)) p.removeEffectNoUpdate(MobEffects.BLINDNESS);
    }
}
