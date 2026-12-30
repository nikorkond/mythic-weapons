package com.mythicweapons;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The upgrades of the Bible, the same for the server (Bible) and the menu (client/BibleScreen): what comes after what and
 * what it costs. Names and descriptions: lang bible.mythicweapons.skill.ID; small ones (more health, more strength...) share
 * theirs: bible.mythicweapons.small.N.
 *
 * <p>An id is a letter and the number of the god (THE HOLY's have no god in them). THE HOLY: r, t, then k1 u k3 | k5 k6 |
 * k2 v k4. Every other god, from the bottom: a, e; to the sides i l and j s; then either b f m o (and q) or c h n p (and w);
 * d at the top.
 */
public final class BibleSkills {
    /** THE HOLY, Xiuhtecuhtli, Nestis, Kairos, Alyg: the number of a god everywhere in the Bible. */
    public static final List<String> GODS = List.of("the_holy", "xiuhtecuhtli", "nestis", "kairos", "alyg");

    /** How much one small upgrade gives: hearts, damage, % of speed, armour, % of digging speed, % of quest XP. */
    public static final int[] SMALL = {1, 1, 5, 2, 5, 10};
    static final int HEALTH = 0, STRENGTH = 1, SPEED = 2, ARMOR = 3, DIGGING = 4, LUCK = 5;

    /** small: which small upgrade it is, -1 = a power. needs: any one of these must be there first. */
    public record Skill(String id, int god, int cost, int small, List<String> needs) {
        public char letter() {
            return id.charAt(0);
        }
    }

    public enum Status {HAVE, CAN, POOR, WAIT, CLOSED}

    private static final String LEFT = "bfmoq", RIGHT = "chnpw";
    private static final Map<String, Skill> ALL = new LinkedHashMap<>();

    static {
        power("r", 0, 1);
        power("t", 0, 1, "r");
        small("k1", 0, HEALTH, "t");
        small("k2", 0, ARMOR, "t");
        small("k5", 0, LUCK, "t");
        small("k6", 0, HEALTH, "k5");
        power("u", 0, 1, "k1");
        power("v", 0, 1, "k2");
        small("k3", 0, STRENGTH, "u");
        small("k4", 0, SPEED, "v");
        //            e         i         j         f         q         o         h         w         p
        god(1, "k1", STRENGTH, DIGGING, HEALTH, SPEED, ARMOR, LUCK, HEALTH, ARMOR, SPEED);
        god(2, "k1", HEALTH, ARMOR, DIGGING, STRENGTH, LUCK, HEALTH, ARMOR, SPEED, HEALTH);
        god(3, "k2", ARMOR, SPEED, LUCK, STRENGTH, HEALTH, ARMOR, HEALTH, DIGGING, STRENGTH);
        god(4, "k2", SPEED, LUCK, ARMOR, ARMOR, DIGGING, SPEED, SPEED, HEALTH, STRENGTH);
    }

    private BibleSkills() {}

    private static void power(String id, int god, int cost, String... needs) {
        ALL.put(id, new Skill(id, god, cost, -1, List.of(needs)));
    }

    private static void small(String id, int god, int which, String... needs) {
        ALL.put(id, new Skill(id, god, 1, which, List.of(needs)));
    }

    private static void god(int g, String first, int e, int i, int j, int f, int q, int o, int h, int w, int p) {
        power("a" + g, g, 1, first);
        small("e" + g, g, e, "a" + g);
        small("i" + g, g, i, "e" + g);
        power("l" + g, g, 1, "i" + g);
        small("j" + g, g, j, "e" + g);
        power("s" + g, g, 1, "j" + g);
        power("b" + g, g, 1, "e" + g);
        small("f" + g, g, f, "b" + g);
        small("q" + g, g, q, "f" + g);
        power("m" + g, g, 2, "f" + g);
        small("o" + g, g, o, "m" + g);
        power("c" + g, g, 1, "e" + g);
        small("h" + g, g, h, "c" + g);
        small("w" + g, g, w, "h" + g);
        power("n" + g, g, 2, "h" + g);
        small("p" + g, g, p, "n" + g);
        power("d" + g, g, 3, "o" + g, "p" + g);
    }

    public static Collection<Skill> all() {
        return ALL.values();
    }

    /** null if there is no such upgrade. */
    public static Skill get(String id) {
        return ALL.get(id);
    }

    /** The first power of the other side of the same god's tree: with it, this one can never be bought. null = none. */
    public static String foe(Skill skill) {
        if (skill.god == 0) return null;
        return LEFT.indexOf(skill.letter()) >= 0 ? "c" + skill.god : RIGHT.indexOf(skill.letter()) >= 0 ? "b" + skill.god : null;
    }

    /** What all small ones of this kind among these give together. */
    public static int small(Set<String> working, int which) {
        return (int) working.stream().filter(id -> get(id).small == which).count() * SMALL[which];
    }

    /** The XP of a quest with their luck. */
    public static int xp(int xp, Set<String> working) {
        return xp + xp * small(working, LUCK) / 100;
    }

    public static Status status(Skill skill, Set<String> have, int points) {
        if (have.contains(skill.id)) return Status.HAVE;
        String foe = foe(skill);
        if (foe != null && have.contains(foe)) return Status.CLOSED;
        if (!skill.needs.isEmpty() && skill.needs.stream().noneMatch(have::contains)) return Status.WAIT;
        return points >= skill.cost ? Status.CAN : Status.POOR;
    }

    /** Two points for every level, less what was bought. */
    public static int points(int level, Set<String> have) {
        return level * 2 - spent(have);
    }

    static int spent(Set<String> have) {
        return have.stream().mapToInt(id -> get(id).cost).sum();
    }
}
