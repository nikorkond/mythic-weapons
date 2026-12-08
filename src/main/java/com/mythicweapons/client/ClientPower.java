package com.mythicweapons.client;

import com.mythicweapons.Power;
import net.minecraft.util.Mth;

/**
 * The local player's Power as last sent by the server, plus where the server's regeneration cycle was
 * at that moment, so the HUD can show the next point charging up without a packet every tick.
 */
public final class ClientPower {
    private static int power = Power.MAX;
    private static int phaseAtSync;
    private static int ticksSinceSync;
    private static int gainedAt = -100; // clock value of the last gained point
    private static int clock;

    /** Called from the sync packet, on the client main thread. */
    public static void update(int newPower, int regenPhase) {
        if (newPower > power) gainedAt = clock;
        power = Mth.clamp(newPower, 0, Power.MAX);
        phaseAtSync = regenPhase;
        ticksSinceSync = 0;
    }

    /** One client tick while the game runs (not paused). */
    public static void tick() {
        ticksSinceSync++;
        clock++;
    }

    public static int get() {
        return power;
    }

    /** 0..1: how far the next Power point has charged (1 when Power is full). */
    public static float charge(float partialTick) {
        if (power >= Power.MAX) return 1f;
        float t = (phaseAtSync + ticksSinceSync + partialTick) % Power.REGEN_TICKS;
        return t / Power.REGEN_TICKS;
    }

    /** 1 right after a point was gained, fading to 0 over half a second. */
    public static float gainFlash(float partialTick) {
        float age = clock - gainedAt + partialTick;
        return age >= 10 ? 0f : 1f - age / 10f;
    }

    private ClientPower() {}
}
