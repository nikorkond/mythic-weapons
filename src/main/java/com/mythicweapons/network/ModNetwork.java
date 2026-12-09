package com.mythicweapons.network;

import com.mythicweapons.MythicWeapons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's network channel. Server -> client only: the player's Power and ability cooldowns for the HUD and weapon screen. */
public final class ModNetwork {
    private static final String VERSION = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MythicWeapons.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static void register() {
        CHANNEL.messageBuilder(PowerSyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerSyncPacket::encode)
                .decoder(PowerSyncPacket::decode)
                .consumerMainThread(PowerSyncPacket::handle)
                .add();
        CHANNEL.messageBuilder(CooldownSyncPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CooldownSyncPacket::encode)
                .decoder(CooldownSyncPacket::decode)
                .consumerMainThread(CooldownSyncPacket::handle)
                .add();
    }

    public static void sendPower(ServerPlayer player, int power, int regenPhase) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PowerSyncPacket(power, regenPhase));
    }

    public static void sendCooldown(ServerPlayer player, String ability, int remaining, int total) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CooldownSyncPacket(ability, remaining, total));
    }

    private ModNetwork() {}
}
