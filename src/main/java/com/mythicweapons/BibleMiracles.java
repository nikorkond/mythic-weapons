package com.mythicweapons;

import com.mythicweapons.item.HolyWaterItem;
import com.mythicweapons.item.MythicWeaponItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The three great powers of the Bible that are used: Xiuhtecuhtli's Mask of the Sun, Kairos's Verdict, Alyg's Eclipse.
 * Shift + right click with the Bible, in either hand; one click, one power: the Verdict if they look at an enemy, otherwise
 * the first that is ready. Each waits five minutes of playing afterwards (Bible's NBT Wait: seconds, one for each god).
 */
public final class BibleMiracles {
    private static final int FIRE = 1, SCALES = 3, DARK = 4;
    private static final int WAIT = 300;
    private static final double SIGHT = 12, FIRE_REACH = 6, DARK_REACH = 8;

    private BibleMiracles() {}

    /** False: they have no such power now, so the click just opens the book. */
    static boolean use(ServerPlayer p) {
        List<Integer> mine = new ArrayList<>();
        for (int god : new int[] {SCALES, FIRE, DARK}) if (BiblePowers.has(p, "d" + god)) mine.add(god);
        if (mine.isEmpty()) return false;
        int[] wait = wait(Bible.data(p));
        String why = null;
        for (int god : mine) {
            if (wait[god] > 0) continue;
            String no = god == SCALES ? verdict(p) : god == DARK ? eclipse(p) : fire(p);
            if (no == null) {
                wait[god] = WAIT;
                Bible.data(p).putIntArray("Wait", wait);
                return true;
            }
            if (why == null) why = no;
        }
        if (why != null) say(p, Component.translatable("message.mythicweapons.bible.power." + why));
        else {
            MutableComponent all = Component.empty();
            for (int god : mine) {
                if (!all.getSiblings().isEmpty()) all.append("   ");
                all.append(name(god)).append(String.format(": %d:%02d", wait[god] / 60, wait[god] % 60));
            }
            say(p, all);
        }
        BloodRingEvent.sound(p, SoundEvents.DISPENSER_FAIL, 0.5f, 1.2f, Vec3.ZERO);
        return true;
    }

    private static int[] wait(CompoundTag tag) {
        int[] wait = tag.getIntArray("Wait");
        return wait.length == BibleSkills.GODS.size() ? wait : new int[BibleSkills.GODS.size()];
    }

    /** Every second. */
    static void second(ServerPlayer p) {
        CompoundTag tag = Bible.data(p);
        if (!tag.contains("Wait")) return;
        int[] wait = wait(tag);
        boolean any = false;
        for (int god = 0; god < wait.length; god++) {
            if (wait[god] == 0) continue;
            any |= --wait[god] > 0;
            if (wait[god] > 0 || !BiblePowers.has(p, "d" + god)) continue;
            say(p, Component.translatable("message.mythicweapons.bible.power.ready", name(god)));
            BloodRingEvent.sound(p, SoundEvents.BEACON_POWER_SELECT, 0.6f, 1.6f, Vec3.ZERO);
        }
        if (any) tag.putIntArray("Wait", wait);
        else tag.remove("Wait");
    }

    private static Component name(int god) {
        return Component.translatable("bible.mythicweapons.skill.d" + god);
    }

    private static void say(ServerPlayer p, Component text) {
        p.displayClientMessage(text.copy().withStyle(ChatFormatting.GOLD), true);
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    // ---------- each of them: null = done, or why not (lang message.mythicweapons.bible.power.WHY) ----------

    /** Five seconds of fire around them, wherever they go. */
    private static String fire(ServerPlayer p) {
        sound(p, SoundEvents.FIRECHARGE_USE, 1.4f, 0.6f);
        sound(p, SoundEvents.BLAZE_SHOOT, 1f, 0.7f);
        Fx.shockwave(p.serverLevel(), ParticleTypes.FLAME, p.position().add(0, 0.2, 0), FIRE_REACH, 8);
        for (int i = 0; i < 25; i++) {
            int n = i;
            Fx.later(i * 4, () -> burn(p, n));
        }
        return null;
    }

    private static void burn(ServerPlayer p, int n) {
        if (!p.isAlive() || p.isRemoved()) return;
        ServerLevel level = p.serverLevel();
        for (int i = 0; i < 64; i++) {
            double a = (i + n * 0.4) * Math.PI / 32;
            level.sendParticles(i % 9 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, p.getX() + Math.cos(a) * FIRE_REACH, p.getY() + 0.2, p.getZ() + Math.sin(a) * FIRE_REACH, 0, 0, 1, 0, 0.07);
        }
        if (n % 5 == 0) sound(p, SoundEvents.FIRE_AMBIENT, 1.4f, 0.9f);
        for (LivingEntity e : BiblePowers.foes(p, FIRE_REACH)) {
            if (n % 8 != 0) continue;
            if (HolyWaterItem.sicken(e, 3, 4, false, p)) continue; // the heart's player: no damage from holy things
            e.hurt(p.damageSources().indirectMagic(p, p), 3);
            e.setSecondsOnFire(4);
        }
    }

    /** They lose as much health as the player is missing. */
    private static String verdict(ServerPlayer p) {
        LivingEntity e = MythicWeaponItem.rayTarget(p, SIGHT);
        if (e == null || e instanceof net.minecraft.world.entity.player.Player other && (other.isCreative() || !p.canHarmPlayer(other))) return "look";
        if (BiblePowers.boss(e)) return "boss";
        float missing = p.getMaxHealth() - p.getHealth();
        if (missing < 1) return "healthy";
        ServerLevel level = p.serverLevel();
        Vec3 at = e.position().add(0, e.getBbHeight() * 0.6, 0);
        if (!HolyWaterItem.sicken(e, 6, 4, true, p)) {
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().indirectMagic(p, p), missing);
        }
        Vec3 eyes = p.getEyePosition().add(0, -0.4, 0), way = at.subtract(eyes);
        if (way.length() > 2.5) Fx.line(level, ParticleTypes.WAX_ON, eyes.add(way.normalize().scale(2)), at, 2.5); // not right before their eyes
        for (double side : new double[] {-1, 1}) Fx.line(level, ParticleTypes.END_ROD, e.position().add(side, e.getBbHeight() + 1.2, 0), e.position().add(side, 0.2, 0), 3); // the two pans come down
        Fx.burst(level, ParticleTypes.ENCHANTED_HIT, at, 30, 0.6);
        sound(p, SoundEvents.ANVIL_LAND, 0.7f, 0.6f);
        sound(p, SoundEvents.BELL_BLOCK, 1.4f, 0.5f);
        return null;
    }

    private static String eclipse(ServerPlayer p) {
        List<LivingEntity> foes = BiblePowers.foes(p, DARK_REACH);
        foes.removeIf(BiblePowers::boss);
        if (foes.isEmpty()) return "nobody";
        ServerLevel level = p.serverLevel();
        for (LivingEntity e : foes) {
            BiblePowers.blind(e, 6);
            level.sendParticles(ParticleTypes.SQUID_INK, e.getX(), e.getEyeY(), e.getZ(), 12, 0.25, 0.15, 0.25, 0.02);
        }
        Fx.shockwave(level, ParticleTypes.LARGE_SMOKE, p.position().add(0, 0.6, 0), DARK_REACH, 10);
        Fx.ring(level, ParticleTypes.END_ROD, p.position().add(0, 2.6, 0), 0.8, 20); // the edge of the covered sun
        sound(p, SoundEvents.BEACON_DEACTIVATE, 1.4f, 0.5f);
        sound(p, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 1.2f, 0.8f);
        return null;
    }
}
