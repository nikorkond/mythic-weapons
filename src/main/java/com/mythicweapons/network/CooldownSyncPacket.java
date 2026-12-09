package com.mythicweapons.network;

import com.mythicweapons.client.ClientCooldowns;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** An ability's cooldown: ticks left and its full length (for the overlay's fill). */
public record CooldownSyncPacket(String ability, int remaining, int total) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(ability, 64);
        buf.writeVarInt(remaining);
        buf.writeVarInt(total);
    }

    public static CooldownSyncPacket decode(FriendlyByteBuf buf) {
        return new CooldownSyncPacket(buf.readUtf(64), buf.readVarInt(), buf.readVarInt());
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientCooldowns.update(ability, remaining, total);
        ctx.get().setPacketHandled(true);
    }
}
