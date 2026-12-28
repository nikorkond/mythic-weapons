package com.mythicweapons.network;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** The Golden Cross's scene (CrossScene) starts or stops: who (victim 0: a dummy), where the vessel stands, where the inquisitor looks. */
public record CrossScenePacket(int attacker, int victim, boolean stop, Vec3 at, float yaw) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(attacker);
        buf.writeVarInt(victim);
        buf.writeBoolean(stop);
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat(yaw);
    }

    public static CrossScenePacket decode(FriendlyByteBuf buf) {
        return new CrossScenePacket(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat());
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mythicweapons.client.CrossSceneView.on(this));
        ctx.get().setPacketHandled(true);
    }
}
