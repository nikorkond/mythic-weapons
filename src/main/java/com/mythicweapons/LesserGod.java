package com.mythicweapons;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * The lesser gods who already speak: where each of them is met (GodScene) and what they say (lang
 * holy.mythicweapons.line.N, {line, ticks}). Their orders: HolyQuest.
 */
public enum LesserGod {
    /** Scales. Gold in the high pan, nothing in the low one (the user's structure). */
    KAIROS("kairos", HolyQuest.God.KAIROS, "weight_god", false, 7, 31,
            new int[][] {{31, 85}},
            new int[][] {{32, 95}, {33, 100}, {34, 105}, {35, 85}, {36, 110}, {37, 100}, {38, 95}, {39, 105}, {40, 85}, {41, 85}},
            new int[][] {{42, 95}}, new int[][] {{43, 85}, {44, 95}, {45, 95}}, new int[][] {{46, 95}},
            ParticleTypes.WAX_ON, SoundEvents.CHAIN_PLACE, SoundEvents.ILLUSIONER_MIRROR_MOVE),
    /** Fire. A stepped pyramid with a great fire (tools/gen-fire-shrine.mjs); seen with the sun behind you, not behind the fire. */
    XIUHTECUHTLI("xiuhtecuhtli", HolyQuest.God.XIUHTECUHTLI, "fire_god", true, 7, 51,
            new int[][] {{51, 85}},
            new int[][] {{52, 90}, {53, 105}, {54, 100}, {55, 90}, {56, 110}, {57, 95}, {58, 110}, {59, 85}, {60, 85}},
            new int[][] {{61, 95}}, new int[][] {{62, 80}, {63, 95}, {64, 95}}, new int[][] {{65, 95}},
            ParticleTypes.FLAME, SoundEvents.FIRECHARGE_USE, SoundEvents.BLAZE_SHOOT);

    /** His statue is the block id + "_statue"; his skin textures/entity/id.png. */
    public final String id;
    final HolyQuest.God quest;
    final ResourceLocation structure;
    /** You stand east of the structure and look west (else the other way round). */
    final boolean fromEast;
    /** How high over the water you look at first. */
    final double viewY;
    /** His first line; everything up to the next god's first is his. */
    private final int first;
    /** With his back to you; standing before you; from the statue: the order is not done, is done, there is none. */
    final int[][] greeting, tale, notDone, done, nothing;
    final ParticleOptions sparks;
    final SoundEvent voice, move;

    LesserGod(String id, HolyQuest.God quest, String structure, boolean fromEast, double viewY, int first, int[][] greeting, int[][] tale,
              int[][] notDone, int[][] done, int[][] nothing, ParticleOptions sparks, SoundEvent voice, SoundEvent move) {
        this.id = id;
        this.quest = quest;
        this.structure = new ResourceLocation(MythicWeapons.MOD_ID, structure);
        this.fromEast = fromEast;
        this.viewY = viewY;
        this.first = first;
        this.greeting = greeting;
        this.tale = tale;
        this.notDone = notDone;
        this.done = done;
        this.nothing = nothing;
        this.sparks = sparks;
        this.voice = voice;
        this.move = move;
    }

    /** The one with this statue, null if that god is still silent (or is THE HOLY). */
    public static LesserGod byId(String id) {
        for (LesserGod g : values()) if (g.id.equals(id)) return g;
        return null;
    }

    static LesserGod byQuest(HolyQuest.God quest) {
        for (LesserGod g : values()) if (g.quest == quest) return g;
        return null;
    }

    /** Whose line it is, null = THE HOLY's. */
    static LesserGod speaking(int line) {
        LesserGod found = null;
        for (LesserGod g : values()) if (line >= g.first) found = g;
        return found;
    }
}
