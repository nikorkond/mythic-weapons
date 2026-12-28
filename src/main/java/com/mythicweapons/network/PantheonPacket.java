package com.mythicweapons.network;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** After the prophecy: where the Pantheon is, on this player's screen for so many ticks (client/PantheonHud). */
public record PantheonPacket(BlockPos at, int ticks) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(at);
        buf.writeVarInt(ticks);
    }

    public static PantheonPacket decode(FriendlyByteBuf buf) {
        return new PantheonPacket(buf.readBlockPos(), buf.readVarInt());
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        com.mythicweapons.client.PantheonHud.show(at, ticks);
        ctx.get().setPacketHandled(true);
    }
}
