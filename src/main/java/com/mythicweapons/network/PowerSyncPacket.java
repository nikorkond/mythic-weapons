package com.mythicweapons.network;

import com.mythicweapons.client.ClientPower;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/**
 * Tells the client how much Power its player has, and how many ticks into the current regeneration
 * cycle (Power.REGEN_TICKS) the server is, so the client can animate the next point charging.
 */
public record PowerSyncPacket(int power, int regenPhase) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(power);
        buf.writeVarInt(regenPhase);
    }

    public static PowerSyncPacket decode(FriendlyByteBuf buf) {
        return new PowerSyncPacket(buf.readVarInt(), buf.readVarInt());
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientPower.update(power, regenPhase);
        ctx.get().setPacketHandled(true);
    }
}
