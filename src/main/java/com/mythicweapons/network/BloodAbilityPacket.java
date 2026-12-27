package com.mythicweapons.network;

import com.mythicweapons.BloodRingPower;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** Client -> server: the Blood Ring wearer right-clicked the air with an empty hand: Blood Rage, with Shift Blood Chains. */
public record BloodAbilityPacket() {
    public void encode(FriendlyByteBuf buf) {}

    public static BloodAbilityPacket decode(FriendlyByteBuf buf) {
        return new BloodAbilityPacket();
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) ctx.get().enqueueWork(() -> {
            if (player.isShiftKeyDown()) com.mythicweapons.BloodChains.useOnLook(player); // Shift: Blood Chains
            else BloodRingPower.useAbility(player); // Blood Rage
        });
        ctx.get().setPacketHandled(true);
    }
}