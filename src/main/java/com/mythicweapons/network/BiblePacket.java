package com.mythicweapons.network;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Everything the Bible's menu shows (client/BibleScreen).
 *
 * @param page     what to open; REFRESH: only if it is open already
 * @param god      whose tree was opened last (BibleSkills.GODS)
 * @param first    the gods who are with the player, 0 = nobody
 * @param have     the ids of what they bought (BibleSkills)
 * @param rank     Rank, as a number
 * @param progress how far each order of the gods is (HolyQuest.progress)
 * @param quests   the seven quests of now (BibleQuests.Quest, as numbers); counts: how far each is; claimed: one bit for each
 * @param daily    minutes until new daily quests; weekly: until new weekly ones
 */
public record BiblePacket(int page, int god, int level, int xp, int first, int second, Set<String> have, int rank, int[] progress,
                          int[] quests, int[] counts, int claimed, int daily, int weekly) {
    public static final int REFRESH = 0, MENU = 1, TREE = 2;

    public void encode(FriendlyByteBuf buf) {
        for (int n : new int[] {page, god, level, xp, first, second, rank}) buf.writeVarInt(n);
        buf.writeCollection(have, FriendlyByteBuf::writeUtf);
        buf.writeVarIntArray(progress);
        buf.writeVarIntArray(quests);
        buf.writeVarIntArray(counts);
        for (int n : new int[] {claimed, daily, weekly}) buf.writeVarInt(n);
    }

    public static BiblePacket decode(FriendlyByteBuf buf) {
        int page = buf.readVarInt(), god = buf.readVarInt(), level = buf.readVarInt(), xp = buf.readVarInt(), first = buf.readVarInt(), second = buf.readVarInt(), rank = buf.readVarInt();
        return new BiblePacket(page, god, level, xp, first, second, buf.readCollection(LinkedHashSet::new, FriendlyByteBuf::readUtf), rank, buf.readVarIntArray(),
                buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    /** This god's powers work now. */
    public boolean with(int who) {
        return who == 0 || who == first || who == second;
    }

    /** What they bought and what works now. */
    public Set<String> working() {
        Set<String> working = new LinkedHashSet<>(have);
        working.removeIf(id -> !with(com.mythicweapons.BibleSkills.get(id).god()));
        return working;
    }

    /** Runs on the client only (PLAY_TO_CLIENT). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.mythicweapons.client.BibleScreen.receive(this));
        ctx.get().setPacketHandled(true);
    }
}
