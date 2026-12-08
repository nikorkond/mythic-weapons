package com.mythicweapons.network;

import com.mythicweapons.MythicWeapons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's network channel. Server -> client only: the player's Power for the HUD and weapon screen. */
public final class ModNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MythicWeapons.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static void register() {
        CHANNEL.messageBuilder(PowerSyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerSyncPacket::encode)
                .decoder(PowerSyncPacket::decode)
                .consumerMainThread(PowerSyncPacket::handle)
                .add();
    }

    public static void sendPower(ServerPlayer player, int power, int regenPhase) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PowerSyncPacket(power, regenPhase));
    }

    private ModNetwork() {}
}
