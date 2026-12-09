package com.mythicweapons.client;

import com.mythicweapons.item.MythicWeaponItem;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** The local player's ability cooldowns as sent by the server, counted down on the client. */
public final class ClientCooldowns {
    private record Entry(int end, int total) {}

    private static final Map<String, Entry> COOLDOWNS = new HashMap<>();
    private static int clock;

    /** Called from the sync packet, on the client main thread. */
    public static void update(String ability, int remaining, int total) {
        COOLDOWNS.put(ability, new Entry(clock + remaining, Math.max(1, total)));
    }

    public static void clear() {
        COOLDOWNS.clear();
    }

    /** One client tick while the game runs (not paused). A soft chime when a held weapon's ability is ready. */
    public static void tick() {
        clock++;
        var it = COOLDOWNS.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (e.getValue().end() > clock) continue;
            it.remove();
            if (heldHasAbility(e.getKey())) {
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 0.6f));
            }
        }
    }

    /** Ticks left (0 = ready). */
    public static int remaining(String ability) {
        Entry e = COOLDOWNS.get(ability);
        return e == null ? 0 : Math.max(0, e.end() - clock);
    }

    /** 1 right after the ability was used, down to 0 when it's ready. */
    public static float fraction(String ability, float partialTick) {
        Entry e = COOLDOWNS.get(ability);
        if (e == null) return 0f;
        float left = e.end() - clock - partialTick;
        return left <= 0 ? 0f : Math.min(1f, left / e.total());
    }

    private static boolean heldHasAbility(String ability) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof MythicWeaponItem weapon)) return false;
        for (MythicWeaponItem.Ability a : weapon.getAbilities()) if (a.key().equals(ability)) return true;
        return false;
    }

    private ClientCooldowns() {}
}
