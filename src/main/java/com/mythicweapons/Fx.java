package com.mythicweapons;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Server-side particle helpers (all players nearby see them) and a tiny scheduler for effects that
 * unfold over several ticks (expanding rings, rising spirals).
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class Fx {
    private record Task(int runAt, Runnable action) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static int now;

    /** Runs action after the given number of server ticks (0 = this tick's end). */
    public static void later(int ticks, Runnable action) {
        TASKS.add(new Task(now + Math.max(0, ticks), action));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        now++;
        List<Task> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.runAt() <= now) { due.add(t); it.remove(); }
        }
        due.forEach(t -> t.action().run()); // may schedule more tasks
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TASKS.clear(); // pending effects must not keep a closed world alive
    }

    /** Coloured dust from an ARGB colour. */
    public static DustParticleOptions dust(int argb, float scale) {
        return new DustParticleOptions(new Vector3f(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f,
                (argb & 255) / 255f), scale);
    }

    /** One particle, no spread. */
    public static void dot(ServerLevel level, ParticleOptions p, Vec3 at) {
        level.sendParticles(p, at.x, at.y, at.z, 1, 0, 0, 0, 0);
    }

    /** One particle moving with the given velocity (count 0 = speed is a direction). */
    public static void moving(ServerLevel level, ParticleOptions p, Vec3 at, Vec3 velocity) {
        level.sendParticles(p, at.x, at.y, at.z, 0, velocity.x, velocity.y, velocity.z, 1);
    }

    /** Horizontal ring of n particles. */
    public static void ring(ServerLevel level, ParticleOptions p, Vec3 center, double radius, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Mth.TWO_PI / n;
            dot(level, p, center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
    }

    /** Burst of n particles flying outward from a point. */
    public static void burst(ServerLevel level, ParticleOptions p, Vec3 at, int n, double speed) {
        level.sendParticles(p, at.x, at.y, at.z, n, 0.15, 0.15, 0.15, speed);
    }

    /** Straight line of particles, about density per block. */
    public static void line(ServerLevel level, ParticleOptions p, Vec3 from, Vec3 to, double density) {
        int steps = Math.max(1, (int) (from.distanceTo(to) * density));
        for (int i = 0; i <= steps; i++) dot(level, p, from.lerp(to, i / (double) steps));
    }

    /** Two particle strands winding around the line from -> to. */
    public static void helix(ServerLevel level, ParticleOptions a, ParticleOptions b, Vec3 from, Vec3 to, double radius) {
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 1e-3) return;
        Vec3 f = dir.scale(1 / len);
        Vec3 side = Math.abs(f.y) > 0.9 ? new Vec3(1, 0, 0) : f.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(f).normalize();
        int steps = (int) (len * 6);
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps, ang = t * len * 2.2;
            Vec3 c = from.add(dir.scale(t));
            Vec3 o = side.scale(Math.cos(ang) * radius).add(up.scale(Math.sin(ang) * radius));
            dot(level, a, c.add(o));
            dot(level, b, c.subtract(o));
        }
    }

    /** Spiral rising from base over the given ticks, `strands` arms of particle p. */
    public static void risingSpiral(ServerLevel level, ParticleOptions p, Vec3 base, double radius, double height,
                                    int ticks, int strands) {
        for (int tick = 0; tick < ticks; tick++) {
            final int k = tick;
            later(tick, () -> {
                double t = k / (double) ticks;
                for (int s = 0; s < strands; s++) {
                    double a = t * Mth.TWO_PI * 2 + s * Mth.TWO_PI / strands;
                    double r = radius * (1 - t * 0.6);
                    dot(level, p, base.add(Math.cos(a) * r, t * height, Math.sin(a) * r));
                }
            });
        }
    }

    /** Ring growing from 0 to maxRadius over the given ticks. */
    public static void shockwave(ServerLevel level, ParticleOptions p, Vec3 center, double maxRadius, int ticks) {
        for (int tick = 1; tick <= ticks; tick++) {
            final double r = maxRadius * tick / ticks;
            later(tick - 1, () -> ring(level, p, center, r, (int) (8 + r * 7)));
        }
    }

    private Fx() {}
}
