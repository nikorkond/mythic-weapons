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
    private static final String VERSION = "8";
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
        CHANNEL.messageBuilder(CrossScenePacket.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CrossScenePacket::encode)
                .decoder(CrossScenePacket::decode)
                .consumerMainThread(CrossScenePacket::handle)
                .add();
        CHANNEL.messageBuilder(RankPacket.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RankPacket::encode)
                .decoder(RankPacket::decode)
                .consumerMainThread(RankPacket::handle)
                .add();
        CHANNEL.messageBuilder(BiblePacket.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BiblePacket::encode)
                .decoder(BiblePacket::decode)
                .consumerMainThread(BiblePacket::handle)
                .add();
        CHANNEL.messageBuilder(BibleBuyPacket.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BibleBuyPacket::encode)
                .decoder(BibleBuyPacket::decode)
                .consumerMainThread(BibleBuyPacket::handle)
                .add();
        CHANNEL.messageBuilder(BibleClaimPacket.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BibleClaimPacket::encode)
                .decoder(BibleClaimPacket::decode)
                .consumerMainThread(BibleClaimPacket::handle)
                .add();
        CHANNEL.messageBuilder(BiblePowersPacket.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BiblePowersPacket::encode)
                .decoder(BiblePowersPacket::decode)
                .consumerMainThread(BiblePowersPacket::handle)
                .add();
    }

    /** The Bible's upgrades that the player's own game has to know of. */
    public static void sendBiblePowers(ServerPlayer player, BiblePowersPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** The Bible's menu: open it, or what it shows has changed. */
    public static void sendBible(ServerPlayer player, BiblePacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** The Bible's menu: buy this upgrade. */
    public static void sendBibleBuy(String skill) {
        CHANNEL.sendToServer(new BibleBuyPacket(skill));
    }

    /** The Bible's menu: collect this finished quest. */
    public static void sendBibleClaim(int quest) {
        CHANNEL.sendToServer(new BibleClaimPacket(quest));
    }

    /** The Inquisitors' ranks: to this player, or to everyone (null). */
    public static void sendRanks(@javax.annotation.Nullable ServerPlayer player, RankPacket packet) {
        CHANNEL.send(player == null ? PacketDistributor.ALL.noArg() : PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** The Golden Cross's scene: to the two in it and whoever sees them. */
    public static void sendCrossScene(ServerPlayer attacker, @javax.annotation.Nullable ServerPlayer victim, CrossScenePacket packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> attacker), packet);
        if (victim != null) CHANNEL.send(PacketDistributor.PLAYER.with(() -> victim), packet); // twice does no harm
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
