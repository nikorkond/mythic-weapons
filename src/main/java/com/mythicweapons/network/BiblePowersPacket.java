package com.mythicweapons.network;

import com.mythicweapons.BiblePowers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * The few upgrades of the Bible (BiblePowers) that the player's own game has to know of.
 *
 * @param runs    can run with an empty stomach
 * @param sees    blindness does nothing
 * @param digging % faster
 */
public record BiblePowersPacket(boolean runs, boolean sees, int digging) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(runs);
        buf.writeBoolean(sees);
        buf.writeVarInt(digging);
    }

    public static BiblePowersPacket decode(FriendlyByteBuf buf) {
        return new BiblePowersPacket(buf.readBoolean(), buf.readBoolean(), buf.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        BiblePowers.clientDigging = digging;
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mythicweapons.client.BibleSenses.receive(this));
        ctx.get().setPacketHandled(true);
    }
}
