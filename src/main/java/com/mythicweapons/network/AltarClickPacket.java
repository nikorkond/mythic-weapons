package com.mythicweapons.network;

import com.mythicweapons.BloodAltar;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** A click on the sign over a blood altar (client/BloodAltarRenderer): -1 / +1 the arrows, 0 the potion (make it). */
public record AltarClickPacket(BlockPos heart, int action) {
    public static void encode(AltarClickPacket p, FriendlyByteBuf buf) {
        buf.writeBlockPos(p.heart);
        buf.writeByte(p.action);
    }

    public static AltarClickPacket decode(FriendlyByteBuf buf) {
        return new AltarClickPacket(buf.readBlockPos(), buf.readByte());
    }

    public static void handle(AltarClickPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) BloodAltar.signClicked(player, p.heart, Integer.signum(p.action));
        ctx.get().setPacketHandled(true);
    }
}
