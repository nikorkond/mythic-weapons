package com.mythicweapons.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mythicweapons.Bible;
import com.mythicweapons.BibleQuests;
import com.mythicweapons.BibleQuests.Quest;
import com.mythicweapons.BibleSkills;
import com.mythicweapons.BibleSkills.Skill;
import com.mythicweapons.BibleSkills.Status;
import com.mythicweapons.HolyQuest;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.Rank;
import com.mythicweapons.network.BiblePacket;
import com.mythicweapons.network.ModNetwork;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/**
 * The Bible's menu. Three pages: the open book (quests on the left, THE HOLY with the level in the middle, what was bought on
 * the right), the tree of one god (a big map, dragged with the mouse) and, after a click on THE HOLY, what the next level and
 * the next rank need. The design is the user's, from the page "Biblia w grze".
 *
 * <p>Everything is drawn on one canvas of 480 x 270 whose pixels are a whole number of the screen's pixels (whatever the GUI
 * scale is), so all pixels in the menu have the same size. Minecraft's own pictures are drawn from its own files. Names and
 * prices are only in bubbles under the cursor. Each frame begins with empty lists of bubbles and buttons and fills them again.
 */
public final class BibleScreen extends Screen {
    private static final int W = 480, H = 270;

    private static final int INK = 0x33220F, RED = 0xA83A2C, GOLD = 0xF3CB55, DARK_GOLD = 0x7A540F;
    private static final int WHITE = 0xFFFFFF, DIM = 0xB9B0C6, YELLOW = 0xFFE07A, BAD = 0xFF8D7A, GOOD = 0xA5E870;
    /** By god (BibleSkills.GODS): their colour, and what is behind their little statue. */
    private static final int[] COLOR = {0x2F7FC4, 0xC4461F, 0x3F7F3E, 0xA07208, 0x6F4AA0}, BEHIND = {0, 0x5C1712, 0x23592C, 0x50340F, 0x46286F};

    // ---------- pictures ----------

    private static final ResourceLocation BOOK = own("book"), MAP = own("map"), HOLY = own("the_holy"), LITTLE_GODS = own("gods"), INSETS = own("insets"), BAR = own("bar"), ICONS = own("icons");
    private static final ResourceLocation FRAMES = new ResourceLocation("textures/gui/advancements/widgets.png");
    private static final ResourceLocation WALL = block("deepslate_bricks"), QUARTZ = block("quartz_block_side"), PILLAR = block("quartz_pillar");
    private static final ResourceLocation[] NICHE = {null, block("nether_bricks"), block("mossy_stone_bricks"), block("cut_sandstone"), block("obsidian")};
    private static final ResourceLocation[] SMALL = Stream.of("health_boost", "strength", "speed", "resistance", "haste", "luck").map(BibleScreen::effect).toArray(ResourceLocation[]::new);
    private static final int TICK = 8, SCALES = 9;

    private static ResourceLocation own(String name) {
        return new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/bible/" + name + ".png");
    }

    private static ResourceLocation block(String name) {
        return new ResourceLocation("textures/block/" + name + ".png");
    }

    private static ResourceLocation effect(String name) {
        return new ResourceLocation("textures/mob_effect/" + name + ".png");
    }

    /** The powers' icons: a number = a cell of icons.png, a name = one of Minecraft's (or, with "mod:", the mod's) items. */
    private static final Map<String, Object> ICON = new HashMap<>();

    static {
        Object[] all = {"r", 0, "t", 1, "u", "cauldron", "v", "gold_ingot",
                "a1", "fire_charge", "b1", 2, "c1", "potion", "d1", 3, "l1", "spectral_arrow", "s1", "campfire", "m1", "blaze_powder", "n1", "lava_bucket",
                "a2", "bowl", "b2", "bone", "c2", "milk_bucket", "d2", 4, "l2", "bread", "s2", "cake", "m2", "rabbit_foot", "n2", "honey_bottle",
                "a3", 5, "b3", "diamond_sword", "c3", "iron_chestplate", "d3", 6, "l3", "emerald", "s3", "clock_00", "m3", "chain", "n3", "arrow",
                "a4", "goat_horn", "b4", "mod:blindfold", "c4", "rabbit_foot", "d4", 7, "l4", "ink_sac", "s4", "bell", "m4", "fermented_spider_eye", "n4", "phantom_membrane"};
        for (int i = 0; i < all.length; i += 2) ICON.put((String) all[i], all[i + 1]);
    }

    // ---------- what is open ----------

    private enum Page {BOOK, TREE, NEEDS}

    private BiblePacket s;
    private Page page, first;
    /** Whose tree it is. */
    private int god;
    /** Clicked once; the second click buys it. */
    private String selected = "";
    /** The map's corner in the window, dragged with the mouse. */
    private int camX, camY;
    private double dragX, dragY;
    private int dragCamX, dragCamY;
    private boolean dragging, moved;
    /** When XP was collected (0 = not now): the bar grows from this much. */
    private long gained;
    private int gainedFrom;
    /** When the light began to spread from the statue, 0 = it is over. */
    private long reveal;

    private BibleScreen(BiblePacket state) {
        super(Component.translatable("item.mythicweapons.bible"));
        s = state;
        god = state.god();
    }

    /** From the server: open it, or show what has changed. */
    public static void receive(BiblePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        BibleScreen screen = mc.screen instanceof BibleScreen open ? open : null;
        if (packet.page() == BiblePacket.REFRESH) {
            if (screen == null) return;
            if (packet.have().size() > screen.s.have().size()) {
                screen.play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f);
                screen.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f);
            }
            if (packet.xp() != screen.s.xp() || packet.level() != screen.s.level()) {
                screen.gained = Util.getMillis();
                screen.gainedFrom = packet.level() > screen.s.level() ? 0 : screen.s.xp();
                screen.play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f);
            }
            screen.s = packet;
            return;
        }
        screen = new BibleScreen(packet);
        screen.first = packet.page() == BiblePacket.TREE ? Page.TREE : Page.BOOK;
        screen.go(screen.first);
        if (screen.first == Page.TREE && screen.god > 0) screen.reveal = Util.getMillis();
        mc.setScreen(screen);
    }

    private void go(Page to) {
        page = to;
        selected = "";
        reveal = 0;
        if (to == Page.TREE) look(60, god > 0 ? 445 : 999);
        play(SoundEvents.BOOK_PAGE_TURN, 1f);
    }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------- the canvas ----------

    private GuiGraphics g;
    private PoseStack pose;
    /** Where the canvas is on the screen and how many of the screen's pixels one of its pixels has. */
    private int left, top;
    private float zoom;
    /** Moved by this much (the map), and only visible inside clip. */
    private int offX, offY;
    private Area clip;
    /** Ticks of the pictures that move: 24 = one breath of the star. */
    private int beat;
    private float time;

    private record Area(int x, int y, int w, int h) {
        boolean has(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Line(String text, int color) {}

    private record Bubble(Area area, Supplier<List<Line>> lines) {}

    private record Button(Area area, Runnable click, boolean lights) {}

    private final List<Bubble> bubbles = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();

    /** Many small rectangles go to the screen at once, before anything else is drawn over them. */
    private final BufferBuilder quads = new BufferBuilder(1 << 16);
    private float alpha = 1;

    private void rect(int x, int y, int w, int h, int rgb) {
        if (w <= 0 || h <= 0) return;
        if (!quads.building()) quads.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = pose.last().pose();
        int c = (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
        quads.vertex(m, x, y + h, 0).color(c).endVertex();
        quads.vertex(m, x + w, y + h, 0).color(c).endVertex();
        quads.vertex(m, x + w, y, 0).color(c).endVertex();
        quads.vertex(m, x, y, 0).color(c).endVertex();
    }

    private void drawQuads() {
        if (!quads.building()) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(quads.end());
    }

    private void ring(int x, int y, int w, int h, int rgb) {
        rect(x, y, w, 1, rgb);
        rect(x, y + h - 1, w, 1, rgb);
        rect(x, y + 1, 1, h - 2, rgb);
        rect(x + w - 1, y + 1, 1, h - 2, rgb);
    }

    /** A piece of a picture; tint darkens it. A piece bigger than the picture repeats it (walls). */
    private void picture(ResourceLocation file, int x, int y, int u, int v, int w, int h, int fileW, int fileH, int tint) {
        drawQuads();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, alpha);
        g.blit(file, x, y, u, v, w, h, fileW, fileH);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private void picture(ResourceLocation file, int x, int y, int w, int h) {
        picture(file, x, y, 0, 0, w, h, w, h, WHITE);
    }

    /** A cell of icons.png, its 16 x 16 in the middle of 18 x 18. */
    private void icon(int cell, int x, int y, int tint) {
        picture(ICONS, x, y, cell * 18, 0, 18, 18, 180, 18, tint);
    }

    /** The flat picture of an item, 16 x 16. */
    private void item(String name, int x, int y, int tint) {
        if (name.equals("potion")) { // fire resistance: the bottle's liquid has no colour of its own
            picture(new ResourceLocation("textures/item/potion_overlay.png"), x, y, 0, 0, 16, 16, 16, 16, multiply(0xFF9900, tint));
        }
        ResourceLocation file = name.startsWith("mod:") ? new ResourceLocation(MythicWeapons.MOD_ID, "textures/item/" + name.substring(4) + ".png")
                : new ResourceLocation("textures/item/" + name + ".png");
        picture(file, x, y, 0, 0, 16, 16, 16, 16, tint);
    }

    /** As in the inventory (heads have no flat picture), its middle at x, y. */
    private void head(ItemStack stack, int x, int y) {
        drawQuads();
        pose.pushPose();
        pose.translate(x, y, -100);
        pose.scale(1.25f, 1.25f, 1);
        g.renderItem(stack, -8, -8);
        pose.popPose();
    }

    private static int multiply(int a, int b) {
        return (a >> 16 & 255) * (b >> 16 & 255) / 255 << 16 | (a >> 8 & 255) * (b >> 8 & 255) / 255 << 8 | (a & 255) * (b & 255) / 255;
    }

    private static int mix(int a, int b, double t) {
        int c = 0;
        for (int i = 0; i < 24; i += 8) c |= (int) Math.round((a >> i & 255) * t + (b >> i & 255) * (1 - t)) << i;
        return c;
    }

    // ---------- words ----------

    private static String tr(String key, Object... args) {
        return I18n.get("bible.mythicweapons." + key, args);
    }

    private static String godName(int who) {
        return I18n.get("entity.mythicweapons." + BibleSkills.GODS.get(who));
    }

    private int width(String text, boolean bold) {
        return font.width(bold ? Component.literal(text).withStyle(st -> st.withBold(true)) : Component.literal(text)) - 1;
    }

    /** align: 0 from x on, 1 in the middle, 2 up to x. */
    private void text(String text, double x, int y, int rgb, int align, boolean bold) {
        drawQuads();
        int w = width(text, bold), at = (int) Math.round(align == 1 ? x - w / 2.0 : align == 2 ? x - w : x);
        g.drawString(font, Component.literal(text).withStyle(st -> st.withBold(bold)), at, y, 0xFF000000 | rgb, false);
    }

    private void shadowed(String text, int x, int y, int rgb, boolean bold) {
        text(text, x + 1, y + 1, 0x17120A, 1, bold);
        text(text, x, y, rgb, 1, bold);
    }

    private List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (width(longer, false) > max && !line.isEmpty()) {
                lines.add(line);
                line = word;
            } else line = longer;
        }
        lines.add(line);
        return lines;
    }

    // ---------- what the mouse finds ----------

    /** The part of this area that can be seen, null = none. */
    private Area seen(int x, int y, int w, int h) {
        x += offX;
        y += offY;
        if (clip == null) return new Area(x, y, w, h);
        int l = Math.max(x, clip.x), t = Math.max(y, clip.y), r = Math.min(x + w, clip.x + clip.w), b = Math.min(y + h, clip.y + clip.h);
        return r - l > 2 && b - t > 2 ? new Area(l, t, r - l, b - t) : null;
    }

    private void bubble(int x, int y, int w, int h, Supplier<List<Line>> lines) {
        Area area = seen(x, y, w, h);
        if (area != null) bubbles.add(new Bubble(area, lines));
    }

    private void clickable(int x, int y, int w, int h, boolean lights, Runnable click) {
        Area area = seen(x, y, w, h);
        if (area != null) buttons.add(new Button(area, click, lights));
    }

    private void button(int x, int y, int w, int h, String label, Runnable click) {
        rect(x - 1, y - 1, w + 2, h + 2, 0x4D140D);
        rect(x, y, w, h, RED);
        rect(x, y, w, 1, 0xC86A58);
        rect(x, y + h - 1, w, 1, 0x7C251A);
        clickable(x, y, w, h, true, click);
        text(label, x + w / 2.0, y + (h - 7) / 2, WHITE, 1, false);
    }

    private Button buttonAt(double x, double y) {
        for (int i = buttons.size() - 1; i >= 0; i--) if (buttons.get(i).area.has(x, y)) return buttons.get(i);
        return null;
    }

    private double canvasX(double guiX) {
        return (guiX * minecraft.getWindow().getGuiScale() - left) / zoom;
    }

    private double canvasY(double guiY) {
        return (guiY * minecraft.getWindow().getGuiScale() - top) / zoom;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        moved = false;
        dragging = page == Page.TREE && VIEW.has(canvasX(mx), canvasY(my));
        dragX = mx;
        dragY = my;
        dragCamX = camX;
        dragCamY = camY;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mx, my, button, dx, dy);
        double x = canvasX(mx) - canvasX(dragX), y = canvasY(my) - canvasY(dragY);
        if (!moved && Math.hypot(x, y) < 3) return true;
        moved = true; // then it is not a click any more
        look(dragCamX - x, dragCamY - y);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button != 0) return super.mouseReleased(mx, my, button);
        dragging = false;
        if (moved) return true;
        Button hit = buttonAt(canvasX(mx), canvasY(my));
        if (hit != null) hit.click.run();
        else selected = "";
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        if (page == Page.TREE) look(camX - (hasShiftDown() ? by * 30 : 0), camY - (hasShiftDown() ? 0 : by * 30));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 256 && page != first && page != Page.BOOK) {
            go(Page.BOOK);
            return true;
        }
        if (page == Page.TREE && key >= 262 && key <= 265) { // the arrow keys
            look(camX + (key == 262 ? 40 : key == 263 ? -40 : 0), camY + (key == 264 ? 40 : key == 265 ? -40 : 0));
            return true;
        }
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ---------- one frame ----------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        g = graphics;
        pose = g.pose();
        Window window = minecraft.getWindow();
        double gui = window.getGuiScale();
        float fit = Math.min(window.getWidth() / (float) W, window.getHeight() / (float) H);
        zoom = fit >= 1 ? (float) Math.floor(fit) : fit;
        left = Math.round((window.getWidth() - W * zoom) / 2);
        top = Math.round((window.getHeight() - H * zoom) / 2);
        long now = Util.getMillis();
        beat = (int) (now / 110 % 24);
        time = now % 11000000 / 110f;
        bubbles.clear();
        buttons.clear();
        alpha = 1;

        pose.pushPose();
        pose.translate(left / gui, top / gui, 0);
        pose.scale((float) (zoom / gui), (float) (zoom / gui), 1);
        switch (page) {
            case BOOK -> book();
            case TREE -> tree();
            case NEEDS -> needs();
        }
        double x = canvasX(mouseX), y = canvasY(mouseY);
        pose.translate(0, 0, 400); // over the heads too
        if (!moved || !dragging) {
            Button over = buttonAt(x, y);
            if (over != null && over.lights) {
                alpha = 0.2f;
                rect(over.area.x, over.area.y, over.area.w, over.area.h, WHITE);
                alpha = 1;
            }
            under((int) x, (int) y);
        }
        drawQuads();
        pose.popPose();
    }

    /** The bubble under the cursor. */
    private void under(int x, int y) {
        long since = Util.getMillis() - gained;
        if (page == Page.BOOK && since < 2200) {
            experience(143, 150, gainedFrom + (s.xp() - gainedFrom) * Math.min(1, since / 600.0), false);
            return;
        }
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            if (!bubbles.get(i).area.has(x, y)) continue;
            List<Line> lines = bubbles.get(i).lines.get();
            int w = lines.stream().mapToInt(l -> width(l.text, false)).max().orElse(0) + 12, h = lines.size() * 11 + 7;
            Area at = frame(x + 7, y + 10, w, h);
            for (int n = 0; n < lines.size(); n++) text(lines.get(n).text, at.x + 6, at.y + 5 + n * 11, lines.get(n).color, 0, false);
            return;
        }
        if (page == Page.BOOK && HOLY_AREA.has(x, y)) experience(x + 7, y + 10, s.xp(), true);
    }

    /** The bubble's box, moved so that it fits. */
    private Area frame(int x, int y, int w, int h) {
        x = Math.max(4, x + w > 474 ? Math.min(x - w - 16, 474 - w) : x);
        y = Math.max(4, Math.min(265 - h, y));
        int[] colors = {0x23160C, 0xF2C51D, 0x5A3F0A, 0x1A1220};
        for (int i = 0; i < 4; i++) rect(x - 3 + i, y - 3 + i, w + 6 - 2 * i, h + 6 - 2 * i, colors[i]);
        return new Area(x, y, w, h);
    }

    /** Under the cursor on THE HOLY: like the bar at the bottom of the game, the level over the middle of it. */
    private void experience(int x, int y, double xp, boolean hint) {
        Area at = frame(x, y, 194, hint ? 45 : 33);
        text(rankName(Math.max(1, s.rank())), at.x + 6, at.y + 6, WHITE, 0, false);
        text(Math.round(xp) + " / " + Bible.XP_PER_LEVEL + " XP", at.x + 188, at.y + 6, YELLOW, 2, false);
        bar(at.x + 6, at.y + 21, 182, xp / Bible.XP_PER_LEVEL);
        String level = String.valueOf(s.level());
        for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) text(level, at.x + 97 + o[0], at.y + 14 + o[1], 0, 1, false);
        text(level, at.x + 97, at.y + 14, 0xFFD84A, 1, false);
        if (hint) text(tr("needs.click"), at.x + 97, at.y + 32, GOOD, 1, false);
    }

    // ---------- pieces used on more than one page ----------

    private static String rankName(int rank) {
        return I18n.get("rank.mythicweapons." + Rank.values()[rank].id());
    }

    private String points(int n) {
        return tr("points", n);
    }

    /** Minecraft's XP bar in gold; a short one has fewer notches but the same end. */
    private void bar(int x, int y, int w, double full) {
        int n = Math.max(0, Math.min(w, (int) Math.floor(w * full + 1e-6)));
        for (int row = 0; row < 2; row++) {
            int part = row == 0 ? w : n, body = Math.min(part, w - 1);
            if (body > 0) picture(BAR, x, y, 0, row * 5, body, 5, 182, 10, WHITE);
            if (part == w) picture(BAR, x + w - 1, y, 181, row * 5, 1, 5, 182, 10, WHITE);
        }
    }

    private void slot(int x, int y, int size, int fill) {
        rect(x, y, size, size, fill);
        rect(x, y, size, 1, 0x8D7444);
        rect(x, y, 1, size, 0x8D7444);
        rect(x, y + size - 1, size, 1, 0xFFF3D2);
        rect(x + size - 1, y, 1, size, 0xFFF3D2);
    }

    private void badge(int x, int y) {
        int points = BibleSkills.points(s.level(), s.have());
        String label = String.valueOf(points);
        int w = width(label, false) + 10, l = x - w / 2;
        rect(l - 1, y - 1, w + 2, 15, DARK_GOLD);
        rect(l, y, w, 13, 0xFFF0AE);
        rect(l + 1, y + 1, w - 2, 11, GOLD);
        text(label, l + 5, y + 3, 0x3A2503, 0, false);
        bubble(l - 3, y - 3, w + 6, 19, () -> List.of(new Line(tr("points.left", points), WHITE)));
    }

    /** The place of a lesser god's order in HolyQuest.TRIALS. */
    private static int trial(int god) {
        return god + 2;
    }

    /** His order is done: he can be chosen. */
    private boolean obeyed(int god) {
        return s.progress()[trial(god)] >= HolyQuest.goal(HolyQuest.TRIALS[trial(god)]);
    }

    private static String order(int god) {
        return tr("order", I18n.get("quest.mythicweapons.holy." + HolyQuest.TRIALS[trial(god)]));
    }

    private List<Line> who(int god) {
        List<Line> lines = new ArrayList<>(List.of(new Line(godName(god), WHITE), new Line(tr("god." + god), DIM)));
        if (god == 0) lines.set(1, new Line(tr("always"), GOOD));
        else if (s.with(god)) lines.add(new Line(tr("with"), GOOD));
        else {
            lines.add(new Line(tr("without"), BAD));
            lines.add(obeyed(god) ? new Line(tr("choose"), YELLOW) : new Line(order(god), YELLOW));
        }
        return lines;
    }

    /** A god's little statue: in gold on their colour when they are with you, faded when not. */
    private void littleGod(int god, int x, int y) {
        boolean with = s.with(god);
        if (with) {
            rect(x - 14, y - 2, 28, 34, DARK_GOLD);
            rect(x - 13, y - 1, 26, 32, GOLD);
        } else rect(x - 13, y - 1, 26, 32, 0x8F7F5E);
        rect(x - 12, y, 24, 30, with ? BEHIND[god] : 0xA89A7A);
        alpha = with ? 1 : 0.55f;
        picture(LITTLE_GODS, x - 12, y, god * 24 - 24, 0, 24, 30, 96, 30, WHITE);
        alpha = 1;
        bubble(x - 14, y - 2, 28, 34, () -> who(god));
    }

    /** A shining star with four points and the level in it; the light breathes, sparks flash. */
    private void star(int cx, int cy, int number) {
        String label = String.valueOf(number);
        int even = width(label, true) % 2 == 0 ? 1 : 0; // an even label needs an even star, then its middle is exact
        double breath = (Math.sin(time / 24 * 2 * Math.PI) + 1) / 2;
        double[][] glow = {{19 + 2 * breath, 0.16 + 0.1 * breath, 0xFFB400}, {15 + 2 * breath, 0.22 + 0.14 * breath, 0xFFC81E}, {11 + 2 * breath, 0.5 + 0.2 * breath, 0xFFF3A0}};
        for (double[] l : glow) {
            alpha = (float) l[1];
            int r = (int) Math.round(l[0]);
            for (int y = -r; y <= r; y++) {
                int half = (int) Math.sqrt(r * r - y * y);
                rect(cx - half, cy + y, 2 * half + 1 + even, 1, (int) l[2]);
            }
        }
        alpha = 1;
        for (int y = -19; y <= 19; y++) for (int i = -19; i <= 19 + even; i++) {
            int x = even == 1 && i > 0 ? i - 1 : i;
            if (!inStar(x, y, 19)) continue;
            boolean edge = !inStar(Math.abs(x) + 1, y, 19) || !inStar(x, Math.abs(y) + 1, 19);
            boolean lit = Math.abs(y) > Math.abs(x) ? i < 0 || i == 0 && (even == 1 || y < 0) : y < 0 || y == 0 && i <= 0;
            rect(cx + i, cy + y, 1, 1, edge ? 0xA86A06 : Math.abs(x) + Math.abs(y) < 8 + 2 * breath ? 0xFFF6C4 : lit ? 0xFFF0A0 : 0xFFC72E);
        }
        for (int[] spark : new int[][] {{-14, -10, 2}, {13, -12, 10}, {14, 9, 18}, {-13, 11, 14}}) {
            int k = (beat - spark[2] + 24) % 24;
            if (k > 5) continue;
            int z = k == 0 || k == 5 ? 0 : k == 1 || k == 4 ? 1 : 2;
            rect(cx + spark[0] - z, cy + spark[1], 2 * z + 1, 1, 0xFFFBE0);
            rect(cx + spark[0], cy + spark[1] - z, 1, 2 * z + 1, 0xFFFBE0);
        }
        text(label, cx + (even + 1) / 2.0, cy - 3, 0x3A2503, 1, true);
    }

    private static boolean inStar(int x, int y, int r) {
        return Math.pow(Math.abs(x), 0.68) + Math.pow(Math.abs(y), 0.68) <= Math.pow(r, 0.68);
    }

    // ---------- the lines between the upgrades: first all dark edges, then what is inside, so that they join without seams ----------

    /** How a line looks: bought, can be, never; the same for the thick line of "one or the other". */
    private enum Wire {OFF, BAR_OFF, NO, BAR, BAR_ON, ON}

    private record Path(Wire wire, int[] points) {}

    private final List<Path> paths = new ArrayList<>();

    private void line(Wire wire, int... points) {
        paths.add(new Path(wire, points));
    }

    /** {width, colour, width inside, colour inside}, 0 = nothing inside; map: on a dark wall, else on paper. */
    private static int[] style(Wire wire, boolean map) {
        return switch (wire) {
            case ON -> map ? new int[] {7, 0x1C1003, 3, GOLD} : new int[] {5, 0x5F3D08, 3, GOLD};
            case BAR_ON -> new int[] {7, map ? 0x1C1003 : 0x23160C, 3, GOLD};
            case BAR -> map ? new int[] {7, 0x0B0D14, 3, 0xF1EAD8} : new int[] {5, 0x23160C, 0, 0};
            case NO -> map ? new int[] {5, 0x0B0D14, 3, 0x7D776A} : new int[] {3, 0x5F3D08, 1, 0xD2B577};
            case BAR_OFF -> map ? new int[] {5, 0x0B0D14, 3, 0x4B4A50} : new int[] {5, 0x8F887A, 0, 0};
            case OFF -> new int[] {3, map ? 0x34343A : 0xC9B88F, 0, 0};
        };
    }

    private void drawLines(boolean map, boolean flow) {
        paths.sort(Comparator.comparing(p -> p.wire));
        for (Path p : paths) walk(p, style(p.wire, map)[0], style(p.wire, map)[1]);
        for (Path p : paths) walk(p, style(p.wire, map)[2], style(p.wire, map)[3]);
        if (flow) for (Path p : paths) if (p.wire == Wire.ON || p.wire == Wire.BAR_ON) light(p);
        paths.clear();
    }

    private void walk(Path p, int size, int rgb) {
        if (size == 0) return;
        for (int i = 2; i < p.points.length; i += 2) {
            int x = Math.min(p.points[i - 2], p.points[i]), y = Math.min(p.points[i - 1], p.points[i + 1]);
            int w = Math.abs(p.points[i - 2] - p.points[i]), h = Math.abs(p.points[i - 1] - p.points[i + 1]);
            if (p.wire != Wire.OFF) rect(x - size / 2, y - size / 2, w + size, h + size, rgb);
            else for (int k = 0; k <= Math.max(w, h); k += 7) rect(x + (w > 0 ? k : 0) - size / 2, y + (h > 0 ? k : 0) - size / 2, size + (w > 0 ? 3 : 0), size + (h > 0 ? 3 : 0), rgb);
        }
    }

    /** Light that runs along what was bought. */
    private void light(Path p) {
        int d = 0;
        for (int i = 2; i < p.points.length; i += 2) {
            int x = p.points[i - 2], y = p.points[i - 1], dx = p.points[i] - x, dy = p.points[i + 1] - y, n = Math.max(Math.abs(dx), Math.abs(dy));
            for (int j = 0; j < n; j++, d++) {
                int f = Math.floorMod(d - beat * 2, 48);
                if (f < 7) rect(x + Integer.signum(dx) * j - 1, y + Integer.signum(dy) * j - 1, 3, 3, f < 2 || f > 4 ? 0xFFF0A0 : WHITE);
            }
        }
    }

    // ---------- an upgrade ----------

    /** In a frame of Minecraft's advancements: square = a power, spiky = the strongest one, round = a small upgrade. */
    private void upgrade(Skill skill, int x, int y, boolean live) {
        Status status = BibleSkills.status(skill, s.have(), BibleSkills.points(s.level(), s.have()));
        int frame = skill.letter() == 'd' ? 26 : skill.small() >= 0 ? 52 : 0;
        if (live && status == Status.CAN) {
            double p = (Math.sin(time / 24 * 2 * Math.PI) + 1) / 2;
            int glow = mix(skill.god() == 0 ? 0xFFD75A : COLOR[skill.god()], 0xFFF3C0, 0.45);
            double[][] rings = {{4, 0.14 + 0.12 * p}, {3, 0.2 + 0.2 * p}, {2, 0.4 + 0.3 * p}};
            for (double[] r : rings) {
                int e = (int) r[0];
                alpha = (float) r[1];
                rect(x - 11 - e, y - 13 - e, 22 + 2 * e, 26 + 2 * e, glow);
                rect(x - 13 - e, y - 11 - e, 26 + 2 * e, 22 + 2 * e, glow);
            }
            alpha = 1;
        }
        boolean bright = status == Status.HAVE || status == Status.CAN;
        picture(FRAMES, x - 13, y - 13, frame, status == Status.HAVE ? 128 : 154, 26, 26, 256, 256, bright ? WHITE : status == Status.CLOSED ? 0x66666C : 0x97979D);
        if (status == Status.HAVE) picture(INSETS, x - 13, y - 13, frame, skill.god() * 26, 26, 26, 78, 130, WHITE);
        int tint = status == Status.CLOSED ? 0x77777C : WHITE;
        alpha = bright ? 1 : status == Status.CLOSED ? 0.5f : 0.7f;
        if (skill.small() >= 0) picture(SMALL[skill.small()], x - 9, y - 9, 0, 0, 18, 18, 18, 18, tint);
        else if (ICON.get(skill.id()) instanceof Integer cell) icon(cell, x - 9, y - 9, tint);
        else item((String) ICON.get(skill.id()), x - 8, y - 8, tint);
        alpha = 1;
        bubble(x - 13, y - 13, 26, 26, () -> about(skill, status, live));
        if (!live) return;
        if (selected.equals(skill.id())) {
            int[] colors = {0x0B0D14, 0x7FD0FF, 0x7FD0FF, 0x0B0D14};
            for (int i = 0; i < 4; i++) ring(x - 15 - i, y - 15 - i, 30 + 2 * i, 30 + 2 * i, colors[i]);
        }
        clickable(x - 13, y - 13, 26, 26, true, () -> {
            boolean again = selected.equals(skill.id());
            selected = status == Status.CAN && !again ? skill.id() : "";
            if (status == Status.CAN && again) ModNetwork.sendBibleBuy(skill.id());
            else play(SoundEvents.UI_BUTTON_CLICK.value(), status == Status.CAN ? 1.2f : 0.8f);
        });
    }

    private static String name(Skill skill) {
        return tr(skill.small() >= 0 ? "small." + skill.small() : "skill." + skill.id());
    }

    private static String small(int which, int times) {
        return tr("small." + which + ".text", BibleSkills.SMALL[which] * times);
    }

    /** What it is, what it costs or why not, and what a click does. */
    private List<Line> about(Skill skill, Status status, boolean live) {
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(name(skill), WHITE));
        for (String l : wrap(skill.small() >= 0 ? small(skill.small(), 1) : tr("skill." + skill.id() + ".text"), 150)) lines.add(new Line(l, DIM));
        if (status == Status.HAVE) {
            lines.add(s.with(skill.god()) ? new Line(tr("have"), GOOD) : new Line(tr("have.off"), BAD));
            if (!s.with(skill.god())) lines.add(new Line(obeyed(skill.god()) ? tr("have.choose", godName(skill.god())) : order(skill.god()), YELLOW));
        } else if (status == Status.CLOSED) lines.add(new Line(tr("closed", name(BibleSkills.get(BibleSkills.foe(skill)))), BAD));
        else {
            if (status == Status.WAIT) {
                String needs = String.join(" " + tr("or") + " ", skill.needs().stream().map(BibleSkills::get)
                        .map(n -> skill.god() > 0 && n.god() == 0 ? tr("of", name(n), godName(0)) : name(n)).toList());
                for (String l : wrap(tr("first", needs), 190)) lines.add(new Line(l, BAD));
            }
            lines.add(status == Status.POOR ? new Line(tr("poor", skill.cost()), BAD) : new Line(tr("price", points(skill.cost())), YELLOW));
            if (skill.god() > 0 && (skill.letter() == 'b' || skill.letter() == 'c')) lines.add(new Line(tr("closes", name(BibleSkills.get(BibleSkills.foe(skill)))), BAD));
            if (status == Status.CAN && live) lines.add(new Line(tr(selected.equals(skill.id()) ? "click.again" : "click"), GOOD));
        }
        return lines;
    }

    // ---------- the book ----------

    private static final Area HOLY_AREA = new Area(175, 33, 130, 218);

    private void book() {
        picture(BOOK, 0, 0, W, H);
        title(tr("daily"), 31, s.daily());
        for (int i = 0; i < BibleQuests.DAILY; i++) quest(i, 47 + i * 25);
        title(tr("weekly"), 150, s.weekly());
        for (int i = BibleQuests.DAILY; i < BibleQuests.SLOTS; i++) quest(i, 166 + (i - BibleQuests.DAILY) * 25);
        alpha = 0.16f;
        picture(HOLY, 178, 38, 0, 0, 128, 174, 128, 174, 0);
        alpha = 1;
        picture(HOLY, 176, 36, 128, 174);
        star(240, 236, s.level());
        clickable(HOLY_AREA.x, HOLY_AREA.y, HOLY_AREA.w, HOLY_AREA.h, false, () -> go(Page.NEEDS));
        clickable(319, 28, 138, 218, false, () -> go(Page.TREE));
        bought();
        badge(328, 213);
        for (int i = 0; i < 2; i++) {
            int who = i == 0 ? s.first() : s.second();
            if (who > 0) littleGod(who, i == 0 ? 352 : 442, 27);
        }
        List<Integer> free = new ArrayList<>();
        if (s.first() == 0) free.add(352);
        free.addAll(List.of(382, 412));
        if (s.second() == 0) free.add(442);
        int n = 0;
        for (int who = 1; who < 5; who++) if (!s.with(who)) littleGod(who, free.get(n++), 27);
        n = 0;
        for (int e = 0; e < BibleSkills.SMALL.length; e++) {
            int which = e, times = BibleSkills.small(s.working(), e) / BibleSkills.SMALL[e], y = 28 + n * 27;
            if (times == 0) continue;
            n++;
            int value = times * BibleSkills.SMALL[e];
            picture(SMALL[e], 316, y, 18, 18);
            text(e == 2 || e == 4 || e == 5 ? value + "%" : "+" + value, 325.5, y + 18, INK, 1, false);
            bubble(314, y, 22, 27, () -> List.of(new Line(tr("small." + which), WHITE), new Line(small(which, times), DIM)));
        }
        button(320, 231, 136, 14, tr("tree"), () -> go(Page.TREE));
    }

    /** minutes: until new ones. */
    private void title(String title, int y, int minutes) {
        text(title, 22, y, RED, 0, true);
        for (int i = 0; i < 138; i += 6) rect(22 + i, y + 11, 4, 2, 0xC79A5A);
        String left = minutes < 60 ? tr("new.minutes", minutes) : minutes < 48 * 60 ? tr("new.hours", (minutes + 30) / 60) : tr("new.days", (minutes + 720) / 1440);
        bubble(20, y - 3, 142, 16, () -> List.of(new Line(left, WHITE)));
    }

    /** What to do and how far it is; a finished one in gold, a click collects its XP; then only a tick is left. */
    private void quest(int i, int y) {
        Quest q = Quest.values()[s.quests()[i]];
        int have = s.counts()[i];
        boolean claimed = (s.claimed() >> i & 1) != 0, ready = !claimed && have >= q.goal;
        if (ready) {
            rect(19, y - 3, 145, 28, DARK_GOLD);
            rect(20, y - 2, 143, 26, GOLD);
            rect(21, y - 1, 141, 24, 0xFFF9DC);
        }
        slot(22, y, 22, 0xD9C391);
        if (q == Quest.ZOMBIES || q == Quest.SKELETONS) head(new ItemStack(q == Quest.ZOMBIES ? Items.ZOMBIE_HEAD : Items.SKELETON_SKULL), 33, y + 11);
        else item(q.icon, 25, y + 3, WHITE);
        if (claimed) {
            pose.pushPose();
            pose.translate(0, 0, 200);
            alpha = 0.6f;
            rect(23, y + 1, 20, 20, 0xD9C391);
            alpha = 1;
            icon(TICK, 24, y + 2, WHITE);
            pose.popPose();
        }
        bar(49, y + 8, 112, claimed ? 1 : have / (double) q.goal);
        bubble(20, y - 1, 143, 25, () -> {
            List<Line> lines = new ArrayList<>(List.of(new Line(tr(q.key()), WHITE)));
            if (claimed) lines.add(new Line(tr("done"), GOOD));
            else {
                lines.add(new Line(have + " / " + q.goal, DIM));
                if (q == Quest.WATER && !ready && s.rank() < Rank.MONK.ordinal()) lines.add(new Line(tr("quest.rank", rankName(Rank.MONK.ordinal())), BAD));
                lines.add(new Line(tr(ready ? "quest.click" : "quest.xp", BibleSkills.xp(q.xp(), s.working())), YELLOW));
            }
            return lines;
        });
        if (ready) clickable(19, y - 3, 145, 28, true, () -> ModNetwork.sendBibleClaim(i));
    }

    /** The powers they have, THE HOLY's and those of the gods with them, always in the middle of the page. */
    private void bought() {
        record God(int god, List<String> main, List<String> side) {}
        record Put(String id, int x, int y) {}
        int cx = 397;
        List<God> gods = new ArrayList<>();
        for (int who : new int[] {s.first(), s.second()}) if (who > 0 && s.have().contains("a" + who)) gods.add(new God(who, owned("abcmnd", who), owned("ls", who)));
        boolean r = s.have().contains("r"), t = s.have().contains("t");
        int rows = (r ? 1 : 0) + (t ? 1 : 0) + gods.stream().mapToInt(o -> o.main.size()).max().orElse(0), y0 = 144 + (rows - 1) * 14;
        List<Put> put = new ArrayList<>();
        List<String> low = Stream.of("u", "r", "v").filter(s.have()::contains).toList();
        int lowX = cx - 15 * (low.size() - 1);
        for (int i = 0; i < low.size(); i++) put.add(new Put(low.get(i), lowX + 30 * i, y0));
        if (low.size() > 1) line(Wire.ON, lowX, y0, lowX + 30 * (low.size() - 1), y0);
        int y1 = y0 - 28, y2 = y0 - 56;
        if (t) {
            line(Wire.ON, cx, y0, cx, y1);
            put.add(new Put("t", cx, y1));
        }
        int columns = gods.stream().mapToInt(o -> o.side.isEmpty() ? 1 : 2).sum(), step = gods.size() == 2 && columns == 2 ? 60 : 30;
        for (int n = 0; n < gods.size(); n++) {
            God o = gods.get(n);
            int x = cx + (n == 0 ? -1 : 1) * step * (columns - 1) / 2, sideX = n == 0 ? x + 30 : x - 30;
            if (gods.size() == 2) line(Wire.ON, cx, y1, x, y1, x, y2);
            else line(Wire.ON, cx, y1, cx, y2);
            line(Wire.ON, x, y2, x, y2 - 28 * (o.main.size() - 1));
            if (!o.side.isEmpty()) line(Wire.ON, x, y2, sideX, y2, sideX, y2 - 28 * (o.side.size() - 1));
            for (int i = 0; i < o.main.size(); i++) put.add(new Put(o.main.get(i), x, y2 - 28 * i));
            for (int i = 0; i < o.side.size(); i++) put.add(new Put(o.side.get(i), sideX, y2 - 28 * i));
        }
        drawLines(false, false);
        for (Put p : put) upgrade(BibleSkills.get(p.id), p.x, p.y, false);
    }

    private List<String> owned(String letters, int god) {
        return letters.chars().mapToObj(c -> (char) c + "" + god).filter(s.have()::contains).toList();
    }

    // ---------- the tree of one god: a map bigger than its window ----------

    private static final Area VIEW = new Area(20, 28, 440, 218);
    private static final int MAP_W = 560, MID = 280;
    /** A god's niche: half its width, its bottom, the arch at the top, the stone frame around it. */
    private static final int HALF = 170, BOTTOM = 676, ARCH = 100, FRAME = 10;
    /** Where every upgrade is on the map. */
    private static final Map<String, int[]> AT = new HashMap<>();

    static {
        Object[] holy = {"r", 0, 230, "t", 0, 185, "k1", -95, 185, "k2", 95, 185, "u", -95, 140, "v", 95, 140, "k3", -95, 85, "k4", 95, 85, "k5", 0, 140, "k6", 0, 85};
        Object[] other = {"a", 0, 610, "e", 0, 550, "i", -65, 550, "l", -130, 550, "j", 65, 550, "s", 130, 550, "b", -75, 485, "c", 75, 485, "f", -75, 420, "h", 75, 420,
                "q", -140, 420, "w", 140, 420, "m", -75, 355, "n", 75, 355, "o", -75, 290, "p", 75, 290, "d", 0, 215};
        for (int i = 0; i < holy.length; i += 3) AT.put((String) holy[i], new int[] {MID + (int) holy[i + 1], (int) holy[i + 2]});
        for (int god = 1; god < 5; god++) for (int i = 0; i < other.length; i += 3) AT.put(other[i] + "" + god, new int[] {MID + (int) other[i + 1], (int) other[i + 2]});
    }

    private int mapHeight() {
        return god > 0 ? 700 : 340;
    }

    private void look(double x, double y) {
        camX = (int) Math.max(0, Math.min(MAP_W - VIEW.w, Math.round(x)));
        camY = (int) Math.max(0, Math.min(mapHeight() - VIEW.h, Math.round(y)));
    }

    /** From here on the map is drawn: this point of it is in the window's corner. */
    private void openMap(int x, int y) {
        int[] colors = {DARK_GOLD, 0xE0A92F, DARK_GOLD};
        for (int i = 0; i < 3; i++) rect(VIEW.x - 3 + i, VIEW.y - 3 + i, VIEW.w + 6 - 2 * i, VIEW.h + 6 - 2 * i, colors[i]);
        drawQuads();
        int screenH = minecraft.getWindow().getHeight();
        RenderSystem.enableScissor(Math.round(left + VIEW.x * zoom), Math.round(screenH - top - (VIEW.y + VIEW.h) * zoom), Math.round(VIEW.w * zoom), Math.round(VIEW.h * zoom));
        offX = VIEW.x - x;
        offY = VIEW.y - y;
        clip = VIEW;
        pose.pushPose();
        pose.translate(offX, offY, 0);
    }

    private void closeMap() {
        drawQuads();
        pose.popPose();
        RenderSystem.disableScissor();
        offX = offY = 0;
        clip = null;
    }

    private void tree() {
        picture(MAP, 0, 0, W, H);
        openMap(camX, camY);
        boolean with = s.with(god);
        wall(god);
        if (!with) {
            alpha = 0.55f;
            niche(0x0A0B10);
            alpha = 1;
        } else if (god > 0) {
            if (s.have().contains("a" + god)) {
                alpha = (float) (0.1 + 0.05 * Math.sin(time / 24 * 2 * Math.PI));
                niche(COLOR[god]);
                alpha = 1;
            }
            motes();
        } else dust(MID - 60, 328);
        treeLines();
        drawLines(true, with);
        statue(god, MID, god > 0 ? 40 : 262);
        BibleSkills.all().stream().filter(k -> k.god() == god).sorted(Comparator.comparingInt((Skill k) -> -AT.get(k.id())[1]).thenComparingInt(k -> AT.get(k.id())[0]))
                .forEach(k -> upgrade(k, AT.get(k.id())[0], AT.get(k.id())[1], true));
        if (reveal != 0) veil();
        closeMap();
        int my = VIEW.y + VIEW.h / 2, right = VIEW.x + VIEW.w - 9;
        if (camX > 0) arrow(VIEW.x + 8, my, -1, 0);
        if (camX < MAP_W - VIEW.w) arrow(right, my, 1, 0);
        if (camY > 0) arrow(right, VIEW.y + 34, 0, -1);
        if (camY < mapHeight() - VIEW.h) arrow(right, VIEW.y + VIEW.h - 9, 0, 1);
        button(VIEW.x + 6, VIEW.y + 6, 40, 14, tr("back"), () -> go(Page.BOOK));
        if (god > 0) littleGod(god, VIEW.x + 68, VIEW.y + 8);
        badge(VIEW.x + VIEW.w - 16, VIEW.y + 6);
    }

    private void treeLines() {
        if (god == 0) {
            for (String w : new String[] {"r t", "t k1", "t k2", "t k5", "k5 k6", "k1 u", "k2 v", "u k3", "v k4"}) wire(w.split(" ")[0], w.split(" ")[1]);
            return;
        }
        for (String w : new String[] {"ae", "ei", "il", "ej", "js", "bf", "fq", "fm", "mo", "ch", "hw", "hn", "np"}) wire(w.charAt(0) + "" + god, w.charAt(1) + "" + god);
        // from e to one of the two sides, and from both of them to the top
        boolean b = s.have().contains("b" + god), c = s.have().contains("c" + god), d = s.have().contains("d" + god);
        line(b || c ? Wire.ON : Wire.NO, MID, 550, MID, 485);
        for (int side = -1; side <= 1; side += 2) {
            boolean mine = side < 0 ? b : c, closed = side < 0 ? c : b;
            line(closed ? Wire.BAR_OFF : mine ? Wire.BAR_ON : Wire.BAR, MID, 485, MID + side * 75, 485);
            line(closed ? Wire.OFF : d && s.have().contains((side < 0 ? "o" : "p") + god) ? Wire.ON : Wire.NO, MID + side * 75, 290, MID + side * 75, 215, MID, 215);
        }
    }

    private void wire(String from, String to) {
        String foe = BibleSkills.foe(BibleSkills.get(to));
        int[] a = AT.get(from), b = AT.get(to);
        line(foe != null && s.have().contains(foe) ? Wire.OFF : s.have().contains(to) ? Wire.ON : Wire.NO, a[0], a[1], b[0], b[1]);
    }

    /** Half the width of an arch with this radius at this height, 0 = above it. */
    private static double arch(int y, int grow) {
        double t = (y - ARCH) / (double) (84 + grow);
        return t < -1 ? 0 : (HALF + grow) * Math.sqrt(1 - t * t);
    }

    /** Real bricks of the game, my light and shadow (wallN.png) over them. */
    private void wall(int god) {
        int height = god > 0 ? 700 : 340, x0 = VIEW.x - offX, y0 = VIEW.y - offY, y1 = y0 + VIEW.h;
        tiles(WALL, x0, y0, x0, y0, VIEW.w, VIEW.h);
        if (god > 0) {
            for (int grow = FRAME; grow >= 0; grow -= FRAME) {
                for (int y = Math.max(y0, 16 - grow); y < Math.min(y1, ARCH); y++) {
                    double half = arch(y, grow);
                    int l = (int) Math.ceil(MID - 0.5 - half), r = (int) Math.floor(MID - 0.5 + half);
                    if (r >= l) tiles(grow > 0 ? QUARTZ : NICHE[god], l, y, grow > 0 ? l : l - MID + 8, y, r - l + 1, 1);
                }
            }
            tiles(PILLAR, MID - HALF - FRAME, ARCH, 3, ARCH, FRAME, BOTTOM + 1 - ARCH);
            tiles(PILLAR, MID + HALF, ARCH, 3, ARCH, FRAME, BOTTOM + 1 - ARCH);
            tiles(QUARTZ, MID - HALF - FRAME, BOTTOM + 1, -HALF - FRAME, 1, 2 * (HALF + FRAME), FRAME);
            tiles(NICHE[god], MID - HALF, ARCH, 8 - HALF, ARCH, 2 * HALF, BOTTOM + 1 - ARCH);
        } else for (int[] step : new int[][] {{321, 62}, {327, 86}, {333, 112}}) tiles(QUARTZ, MID - step[1], step[0], MID - step[1], 2, 2 * step[1], 7);
        picture(own("wall" + god), 0, 0, MAP_W, height);
    }

    /** A block's texture again and again. */
    private void tiles(ResourceLocation block, int x, int y, int u, int v, int w, int h) {
        picture(block, x, y, Math.floorMod(u, 16), Math.floorMod(v, 16), w, h, 16, 16, WHITE);
    }

    /** The whole inside of the niche in one colour. */
    private void niche(int rgb) {
        for (int y = Math.max(16, VIEW.y - offY); y < ARCH; y++) {
            int half = (int) arch(y, 0);
            rect(MID - half, y, 2 * half, 1, rgb);
        }
        rect(MID - HALF, ARCH, 2 * HALF, BOTTOM + 1 - ARCH, rgb);
    }

    private void statue(int god, int x, int y) {
        picture(new ResourceLocation(MythicWeapons.MOD_ID, "textures/item/" + BibleSkills.GODS.get(god) + "_statue.png"), x - 32, y, 0, 0, 64, 64, 64, 64, s.with(god) ? WHITE : 0x97979D);
        bubble(x - 28, y, 56, 64, () -> who(god));
    }

    /** Always the same number between 0 and 1 for these two. */
    private static double rnd(double a, double b) {
        double v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }

    /** One pixel in the air, only inside the niche. */
    private void mote(double x, double y, int w, int h, int rgb) {
        int px = (int) x, py = (int) y;
        if (py > BOTTOM || Math.abs(px - MID) > (py < ARCH ? arch(py, 0) - 2 : HALF - 2)) return;
        rect(px, py, w, h, rgb);
    }

    private void twinkle(double x, double y, int rgb) {
        mote((int) x - 1, y, 3, 1, rgb);
        mote(x, (int) y - 1, 1, 3, rgb);
    }

    /** Sparks of the fire, leaves of the fast, gold dust of the scales, stars in the dark. */
    private void motes() {
        for (int i = 0; i < 46; i++) {
            double a = rnd(i, god), b = rnd(i + 40, god), speed = 0.5 + b * 0.9;
            if (god == 1) {
                double f = (time * speed * 1.8 + a * 620) % 620;
                alpha = (float) Math.min(1, (620 - f) / 310);
                int size = i % 4 == 0 ? 2 : 1;
                mote(MID - 160 + b * 318 + Math.sin((time + i * 9) / 9) * 5, 672 - f, size, size, f < 180 ? 0xFFE07A : f < 380 ? 0xFF9A35 : 0xD8481C);
            } else if (god == 2) {
                double f = (time * speed * 0.8 + a * 630) % 630;
                alpha = 0.8f;
                mote(MID - 158 + b * 314 + Math.sin((time + i * 13) / 11) * 7, 40 + f, ((int) time + i * 5) % 16 < 8 ? 2 : 1, 1, 0xC8F0A0);
            } else if (god == 3) {
                double t = (time + a * 60) % 60, x = MID - 158 + b * 316, y = 70 + rnd(i + 80, god) * 595 - t * 0.25;
                alpha = (float) (t < 30 ? t / 30 : (60 - t) / 30);
                mote(x, y, 1, 1, 0xFFF3B0);
                if (t > 22 && t < 38 && i % 3 == 0) twinkle(x, y, 0xFFE07A);
            } else {
                double t = (time * 0.8 + a * 70) % 70, x = MID - 160 + b * 320, y = 50 + rnd(i + 80, god) * 615;
                alpha = (float) (t < 12 ? t / 12 : t < 24 ? (24 - t) / 12 : 0.25);
                mote(x, y, 1, 1, 0xE6D8FF);
                if (t > 8 && t < 16 && i % 2 == 1) twinkle(x, y, 0xC9B0FF);
            }
        }
        alpha = 1;
    }

    /** Dust in THE HOLY's light, rising from this line. */
    private void dust(int x, int y) {
        for (int i = 0; i < 14; i++) {
            double t = (time * 0.5 + rnd(i, 9) * 80) % 80;
            alpha = (float) (t < 20 ? t / 20 : (80 - t) / 60);
            rect(x + (int) (rnd(i, 7) * 120), y - (int) (t * 1.6), 1, 1, 0xFFF6CF);
        }
        alpha = 1;
    }

    /** After the click on a statue: light spreads from it in a circle, 1.3 s. */
    private void veil() {
        double f = (Util.getMillis() - reveal) / 1300.0;
        if (f >= 1) {
            reveal = 0;
            return;
        }
        double r = Math.max(1, f * f * (3 - 2 * f) * 650);
        double[][] edges = {{0, 0.95, 0xFFFBE0}, {3, 0.7, mix(COLOR[god], 0xFFF3C0, 0.4)}, {7, 0.4, COLOR[god]}};
        for (int y = Math.max(16, VIEW.y - offY); y < Math.min(BOTTOM + 1, VIEW.y - offY + VIEW.h); y++) {
            int dy = y - 74, half = y < ARCH ? (int) arch(y, 0) : HALF, w = r > Math.abs(dy) ? (int) Math.sqrt(r * r - dy * dy) : 0;
            alpha = 0.88f;
            if (w == 0) rect(MID - half, y, 2 * half, 1, 0x04050A);
            else if (w < half) {
                rect(MID - half, y, half - w, 1, 0x04050A);
                rect(MID + w, y, half - w, 1, 0x04050A);
            }
            if (w > 0) for (double[] e : edges) {
                int a = r - e[0] > Math.abs(dy) ? (int) Math.sqrt((r - e[0]) * (r - e[0]) - dy * dy) : 0;
                if (a == 0 || a > half) continue;
                alpha = (float) e[1];
                rect(MID - a, y, 3, 1, (int) e[2]);
                rect(MID + a - 3, y, 3, 1, (int) e[2]);
            }
        }
        alpha = 1;
    }

    /** There is more of the map that way. */
    private void arrow(int x, int y, int dx, int dy) {
        for (int edge = 1; edge >= 0; edge--) for (int i = 0; i < 5; i++) {
            int half = 4 - i;
            rect(x + dx * i - (dx == 0 ? half : 0) - edge, y + dy * i - (dy == 0 ? half : 0) - edge, (dx == 0 ? 2 * half + 1 : 1) + 2 * edge, (dy == 0 ? 2 * half + 1 : 1) + 2 * edge,
                    edge == 1 ? 0x5F3D08 : GOLD);
        }
    }

    // ---------- what the next level and the next rank need ----------

    /** Which of HolyQuest.TRIALS a Monk, a Priest and an Inquisitor need; and whose they are. */
    private static final int[][] TRIALS = {{0, 1, 2}, {3, 4}, {5, 6, 7}};
    private static final int[] TRIAL_GOD = {0, 0, 0, 1, 2, 3, 4, 0};

    private void needs() {
        picture(MAP, 0, 0, W, H);
        openMap(60, 122);
        wall(0);
        closeMap();
        dust(180, 234);
        statue(0, 240, 168);
        int missing = Bible.XP_PER_LEVEL - s.xp(), tier = Math.max(0, s.rank() - 1);
        star(123, 60, s.level());
        star(357, 60, s.level() + 1);
        bar(149, 58, 182, s.xp() / (double) Bible.XP_PER_LEVEL);
        shadowed(s.xp() + " / " + Bible.XP_PER_LEVEL + " XP", 240, 69, YELLOW, false);
        bubble(100, 38, 280, 44, () -> List.of(new Line(tr("needs.level", s.level() + 1), WHITE), new Line(tr("needs.xp", missing), DIM)));
        shadowed(rankName(Math.min(4, tier + 2)), 240, 91, GOLD, true);
        if (tier < 3) {
            int[] trials = TRIALS[tier];
            card(-1, 240 + (int) Math.round(-trials.length / 2.0 * 104), s.level(), Rank.values()[tier + 2].level);
            for (int n = 0; n < trials.length; n++) card(trials[n], 240 + (int) Math.round((n + 1 - trials.length / 2.0) * 104), s.progress()[trials[n]], HolyQuest.goal(HolyQuest.TRIALS[trials[n]]));
        }
        button(VIEW.x + 6, VIEW.y + 6, 40, 14, tr("back"), () -> go(Page.BOOK));
    }

    /** trial: -1 = the level. */
    private void card(int trial, int x, int have, int goal) {
        int y = 106;
        boolean done = have >= goal, percent = trial >= 0 && HolyQuest.TRIALS[trial] == HolyQuest.VIGIL;
        if (done) {
            rect(x - 16, y - 2, 32, 32, DARK_GOLD);
            rect(x - 15, y - 1, 30, 30, GOLD);
        }
        slot(x - 14, y, 28, done ? 0xFFF0AE : 0xD9C391);
        switch (trial) {
            case 0 -> head(new ItemStack(Items.ZOMBIE_HEAD), x, y + 14);
            case 1 -> head(new ItemStack(Items.SKELETON_SKULL), x, y + 14);
            case 2 -> item("clock_32", x - 8, y + 6, WHITE);
            case 3 -> picture(block("campfire_fire"), x - 8, y + 6, 0, 0, 16, 16, 16, 128, WHITE);
            case 4 -> picture(effect("hunger"), x - 9, y + 5, 18, 18);
            case 5 -> icon(SCALES, x - 9, y + 5, WHITE);
            case 6 -> picture(effect("blindness"), x - 9, y + 5, 18, 18);
            case 7 -> item("nether_star", x - 8, y + 6, WHITE);
            default -> {
                for (int j = -9; j <= 9; j++) for (int i = -9; i <= 9; i++) if (inStar(i, j, 9)) {
                    boolean edge = !inStar(Math.abs(i) + 1, j, 9) || !inStar(i, Math.abs(j) + 1, 9);
                    rect(x + i, y + 14 + j, 1, 1, edge ? 0xA86A06 : Math.abs(i) + Math.abs(j) < 4 ? 0xFFF6C4 : 0xFFC72E);
                }
            }
        }
        if (done) {
            pose.pushPose();
            pose.translate(0, 0, 200);
            icon(TICK, x + 4, y + 16, WHITE);
            pose.popPose();
        }
        bar(x - 46, y + 34, 92, have / (double) goal);
        shadowed(percent ? have + "%" : have + " / " + goal, x, y + 42, done ? GOOD : WHITE, false);
        bubble(x - 47, y - 2, 94, 54, () -> {
            List<Line> lines = new ArrayList<>();
            String quest = trial < 0 ? "" : "quest.mythicweapons.holy." + HolyQuest.TRIALS[trial];
            lines.add(new Line(trial < 0 ? tr("needs.rank", rankName(Math.max(0, s.rank() - 1) + 2)) : I18n.get(quest), WHITE));
            if (trial >= 0) lines.add(new Line(godName(TRIAL_GOD[trial]), YELLOW));
            lines.add(new Line(trial < 0 ? tr("needs.rank.level", goal) : I18n.get(quest + ".task"), DIM));
            lines.add(done ? new Line(tr("done"), GOOD) : new Line(tr("missing", percent ? goal - have + "%" : String.valueOf(goal - have)), BAD));
            return lines;
        });
    }
}
