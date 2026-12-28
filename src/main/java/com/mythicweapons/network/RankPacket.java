package com.mythicweapons.network;

import com.mythicweapons.Rank;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** The Inquisitors' ranks (Rank, as numbers) of these players: they are written over their heads. */
public record RankPacket(Map<UUID, Integer> ranks) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeMap(ranks, FriendlyByteBuf::writeUUID, FriendlyByteBuf::writeVarInt);
    }

    public static RankPacket decode(FriendlyByteBuf buf) {
        return new RankPacket(buf.readMap(FriendlyByteBuf::readUUID, FriendlyByteBuf::readVarInt));
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            Rank.learn(ranks, level == null ? java.util.List.of() : level.players());
        });
        ctx.get().setPacketHandled(true);
    }
}
