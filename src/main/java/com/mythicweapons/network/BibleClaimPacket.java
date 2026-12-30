package com.mythicweapons.network;

import com.mythicweapons.Bible;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** The Bible's menu: the XP of this finished quest (its place among the seven). The server checks everything again. */
public record BibleClaimPacket(int quest) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(quest);
    }

    public static BibleClaimPacket decode(FriendlyByteBuf buf) {
        return new BibleClaimPacket(buf.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) Bible.claim(player, quest);
        ctx.get().setPacketHandled(true);
    }
}
