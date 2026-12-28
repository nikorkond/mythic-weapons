package com.mythicweapons.network;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Blood Ring event: one whisper for this player only. The client scatters whispered lines over the screen
 * ({@code client/WhisperOverlay}); {@code line} is the main one, {@code lines} how many there are in lang.
 * {@code line} 0 hides the chat for {@code lines} ticks instead (0 ticks shows it again);
 * {@code line} -1 shows the question in the middle for {@code lines} ticks (0 hides it), -2 shows "Wrong choice", -3 breaks the screen (the ring is on),
 * -4 sets how many health points of absorption are the Blood Ring's blood hearts, -5 the blood charges (0-10),
 * -6 whether the Purge (blood moon) is on, -7 the False God's line {@code lines} (0 clears it),
 * -11 a Blood Ring hint (RingHints.key(lines)) scattered over the screen like the whispers,
 * -12 the white light of THE HOLY, all white after {@code lines} ticks, 0 = moved, it may fade (client/HolyLight),
 * -13 his line {@code lines} (0 clears it), -14 a god's quest panel: quest * 1000 + count (client/HolyQuestHud),
 * -15 the prophecy's cutscene {@code lines}: 1 falling asleep, 2 waking up (client/DreamScene).
 */
public record WhisperPacket(int line, int lines) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(line);
        buf.writeVarInt(lines);
    }

    public static WhisperPacket decode(FriendlyByteBuf buf) {
        return new WhisperPacket(buf.readVarInt(), buf.readVarInt());
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (line == 0) com.mythicweapons.client.WhisperOverlay.hideChat(lines);
            else if (line == -1) com.mythicweapons.client.WhisperOverlay.ask(lines);
            else if (line == -2) com.mythicweapons.client.WhisperOverlay.wrongChoice(lines);
            else if (line == -3) com.mythicweapons.client.ShatterOverlay.start();
            else if (line == -4) com.mythicweapons.client.BloodHearts.set(lines);
            else if (line == -5) com.mythicweapons.client.BloodCharges.set(lines);
            else if (line == -6) com.mythicweapons.client.PurgeSky.setActive(lines != 0);
            else if (line == -7) com.mythicweapons.client.GodSpeech.say(lines);
            else if (line == -8) com.mythicweapons.client.CorruptedHeart.set(lines);
            else if (line == -9) com.mythicweapons.client.CorruptedHeart.frenzy(lines);
            else if (line == -10) com.mythicweapons.client.CorruptedHeart.look(lines);
            else if (line == -11) com.mythicweapons.client.WhisperOverlay.hint(com.mythicweapons.RingHints.key(lines));
            else if (line == -12) com.mythicweapons.client.HolyLight.start(lines);
            else if (line == -13) com.mythicweapons.client.GodSpeech.sayHoly(lines);
            else if (line == -14) com.mythicweapons.client.HolyQuestHud.set(lines);
            else if (line == -15) com.mythicweapons.client.DreamScene.start(lines);
            else com.mythicweapons.client.WhisperOverlay.whisper(line, lines);
        });
        ctx.get().setPacketHandled(true);
    }
}
