package com.mythicweapons.network;

import com.mythicweapons.Bible;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** The Bible's menu: buy this upgrade (BibleSkills). The server checks everything again. */
public record BibleBuyPacket(String skill) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(skill, 8);
    }

    public static BibleBuyPacket decode(FriendlyByteBuf buf) {
        return new BibleBuyPacket(buf.readUtf(8));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) Bible.buy(player, skill);
        ctx.get().setPacketHandled(true);
    }
}
