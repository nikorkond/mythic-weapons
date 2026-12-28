package com.mythicweapons.client;

import com.mythicweapons.HolyQuest;
import com.mythicweapons.ModItems;
import com.mythicweapons.PantheonBlocks;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The quest panels (HolyQuest, packet -14) on the left of the screen, one under another for each god who has given an
 * order: its name, what to do, how far along, and a bar. White stone and gold. A panel slides in when there is a quest;
 * a key hides them (default O).
 */
public final class HolyQuestHud {
    public static final KeyMapping KEY = new KeyMapping("key.mythicweapons.quest", com.mojang.blaze3d.platform.InputConstants.KEY_O, "key.categories.mythicweapons");

    private static final int EDGE = 0xFF8A5A1C, GOLD = 0xFFFFD77A, PAPER = 0xF0FFF7E2, INK = 0xFF5B3A12, SOFT = 0xFF9A7440;
    private static final int SLIDE_MS = 450, FLASH_MS = 500, HEIGHT = 47;

    private static final class Panel {
        int quest, count;
        long shownAt, changedAt;
    }

    /** One for each god: THE HOLY's (orders 1-9), Kairos's (11-19), Xiuhtecuhtli's (21-29), Nestis's (31-39), Alyg's (41-49). */
    private static final Panel[] PANELS = Stream.generate(Panel::new).limit(HolyQuest.God.values().length).toArray(Panel[]::new);
    private static boolean hidden;

    public static void set(int code) {
        int q = code / 1000, n = code % 1000;
        if (q / 10 >= PANELS.length) return;
        Panel panel = PANELS[q / 10];
        if (q % 10 == 0) q = 0; // no order from him
        long now = Util.getMillis();
        if (q != panel.quest) {
            panel.shownAt = now;
            if (q != 0) hidden = false;
        } else if (n != panel.count) panel.changedAt = now;
        panel.quest = q;
        panel.count = n;
    }

    public static void clear() {
        for (Panel p : PANELS) {
            p.quest = 0;
            p.shownAt = p.changedAt = 0;
        }
    }

    public static void tick() {
        while (KEY.consumeClick()) {
            hidden = !hidden;
            if (!hidden) for (Panel p : PANELS) p.shownAt = Util.getMillis();
        }
    }

    public static void render(GuiGraphics g, int width, int height) {
        if (DreamScene.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (hidden || mc.options.renderDebug) return;
        int all = 0;
        for (Panel p : PANELS) if (p.quest != 0) all += HEIGHT + 5;
        int y = Math.max(4, Math.min((int) (height * 0.3f), height - 24 - all)); // higher up if there are many
        for (Panel p : PANELS) {
            if (p.quest == 0) continue;
            render(g, mc.font, p, y);
            y += HEIGHT + 5;
        }
    }

    private static void render(GuiGraphics g, Font font, Panel panel, int y) {
        int quest = panel.quest, count = panel.count, goal = HolyQuest.goal(quest);
        long now = Util.getMillis();
        boolean done = count >= goal;
        Component title = Component.translatable("quest.mythicweapons.holy." + quest).withStyle(s -> s.withBold(true));
        Component task = Component.translatable("quest.mythicweapons.holy." + quest + (done ? ".return" : ".task"));
        String progress = quest == HolyQuest.VIGIL ? count + "%" : count + "/" + goal;
        int w = Math.max(132, Math.max(font.width(title) + 16, 28 + font.width(task) + (done ? 0 : 10 + font.width(progress)) + 6)), h = HEIGHT;
        float in = Mth.clamp((now - panel.shownAt) / (float) SLIDE_MS, 0, 1);
        in = 1 - (1 - in) * (1 - in) * (1 - in);
        int x = Math.round(6 - (1 - in) * (w + 10));

        // stone frame with cut corners
        g.fill(x + 1, y, x + w - 1, y + h, EDGE);
        g.fill(x, y + 1, x + w, y + h - 1, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, GOLD);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PAPER);
        g.drawString(font, title, x + (w - font.width(title)) / 2, y + 6, INK, false);
        g.fill(x + 8, y + 16, x + w - 8, y + 17, GOLD);

        g.renderItem(new ItemStack(done ? Items.SUNFLOWER : switch (quest) {
            case HolyQuest.BONES -> Items.SKELETON_SKULL;
            case HolyQuest.VIGIL -> Items.CLOCK;
            case HolyQuest.CROWN -> Items.WITHER_SKELETON_SKULL;
            case HolyQuest.DEBTS -> PantheonBlocks.KAIROS.get();
            case HolyQuest.BURNING -> PantheonBlocks.XIUHTECUHTLI.get();
            case HolyQuest.FASTING -> PantheonBlocks.NESTIS.get();
            case HolyQuest.DARKNESS -> ModItems.BLINDFOLD.get();
            default -> Items.ZOMBIE_HEAD;
        }), x + 6, y + 18);
        g.drawString(font, task, x + 26, y + 23, INK, false);
        if (!done) g.drawString(font, progress, x + w - 8 - font.width(progress), y + 23, SOFT, false);

        // the bar, flashing white when a kill counts
        int bx = x + 8, by = y + 37, bw = w - 16;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + 5, EDGE);
        g.fill(bx, by, bx + bw, by + 4, 0xFFD9C9A4);
        int full = bw * count / goal;
        g.fill(bx, by, bx + full, by + 4, done ? 0xFF6BB84A : 0xFFF2A93C);
        g.fill(bx, by, bx + full, by + 1, done ? 0xFFA5E08A : 0xFFFFDE8A);
        float flash = 1 - Mth.clamp((now - panel.changedAt) / (float) FLASH_MS, 0, 1);
        if (flash > 0.02f) g.fill(bx, by, bx + full, by + 4, (int) (flash * 230) << 24 | 0xFFFFFF);
    }

    private HolyQuestHud() {}
}
