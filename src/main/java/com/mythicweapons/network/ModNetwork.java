package com.mythicweapons.network;

import com.mythicweapons.MythicWeapons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's network channel: the player's Power, cooldowns and Blood Ring state to the client; the Blood Ring ability to the server. */
public final class ModNetwork {
    private static final String VERSION = "6";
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
        CHANNEL.messageBuilder(WhisperPacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WhisperPacket::encode)
                .decoder(WhisperPacket::decode)
                .consumerMainThread(WhisperPacket::handle)
                .add();
        CHANNEL.messageBuilder(BloodAbilityPacket.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BloodAbilityPacket::encode)
                .decoder(BloodAbilityPacket::decode)
                .consumerMainThread(BloodAbilityPacket::handle)
                .add();
        CHANNEL.messageBuilder(AltarClickPacket.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AltarClickPacket::encode)
                .decoder(AltarClickPacket::decode)
                .consumerMainThread(AltarClickPacket::handle)
                .add();
        CHANNEL.messageBuilder(PantheonPacket.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PantheonPacket::encode)
                .decoder(PantheonPacket::decode)
                .consumerMainThread(PantheonPacket::handle)
                .add();
    }

    /** After the prophecy: the Pantheon's coordinates on this player's screen. */
    public static void sendPantheon(ServerPlayer player, net.minecraft.core.BlockPos at, int ticks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PantheonPacket(at, ticks));
    }

    /** A blood altar's sign clicked: -1 / +1 an arrow, 0 the potion. */
    public static void sendAltarClick(net.minecraft.core.BlockPos heart, int action) {
        CHANNEL.sendToServer(new AltarClickPacket(heart, action));
    }

    /** Blood Ring: the empty-hand right click, to the server. */
    public static void sendBloodAbility() {
        CHANNEL.sendToServer(new BloodAbilityPacket());
    }

    public static void sendPower(ServerPlayer player, int power, int regenPhase) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PowerSyncPacket(power, regenPhase));
    }

    public static void sendCooldown(ServerPlayer player, String ability, int remaining, int total) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CooldownSyncPacket(ability, remaining, total));
    }

    /** Blood Ring event: one whisper on this player's screen only. */
    public static void sendWhisper(ServerPlayer player, int line, int lines) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WhisperPacket(line, lines));
    }

    private ModNetwork() {}
}
