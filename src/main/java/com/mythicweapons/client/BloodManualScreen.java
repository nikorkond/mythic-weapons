package com.mythicweapons.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mythicweapons.BloodAltar;
import com.mythicweapons.ModItems;
import com.mythicweapons.MythicWeapons;
import com.mythicweapons.Purge;
import com.mythicweapons.RitualBlocks;
import com.mythicweapons.block.AltarBlock.Offering;
import com.mythicweapons.item.BloodPotionItem;
import com.mythicweapons.item.BloodVialItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * The Blood Altar Manual, opened: two pages at a time, each a title, pictures (the real blocks and items, so they are
 * always right) and a few short lines. The recipe pages come straight from BloodAltar.recipes. Any item in a picture
 * says what it is under the cursor. Arrows, arrow keys or the wheel turn the pages; it opens where it was closed.
 */
public final class BloodManualScreen extends Screen {
    private static final ResourceLocation BOOK = new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/blood_manual.png");
    private static final ResourceLocation DROP = new ResourceLocation(MythicWeapons.MOD_ID, "textures/gui/blood_drop.png");
    private static final ResourceLocation MOON = new ResourceLocation("textures/environment/moon_phases.png");
    private static final int W = 320, H = 208, PAGE = 132, TOP = 16;
    private static final int INK = 0xFF3A2418, RED = 0xFF8E1420, SOFT = 0xFF8A6C48, NIGHT = 0xFF17070C, FRAME = 0xFF5C1019, SLOT = 0xFFCDB485, SLOT_DARK = 0xFFA98A5C;
    private static final int SPREADS = 6;
    private static int spread;

    private record Spot(int x, int y, int size, ItemStack stack) {}
    private final List<Spot> spots = new ArrayList<>();
    private GuiGraphics g;
    private int left, top;

    private BloodManualScreen() {
        super(Component.translatable("item.mythicweapons.blood_altar_manual"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new BloodManualScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- turning the pages -------------------------------------------------------------------------------------

    private boolean turn(int by) {
        int to = Math.max(0, Math.min(SPREADS - 1, spread + by));
        if (to == spread) return false;
        spread = to;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
        return true;
    }

    /** -1 / +1: the arrow under the cursor, 0: none. */
    private int arrowAt(double mx, double my) {
        if (my < top + H - 32 || my > top + H - 14) return 0;
        if (spread > 0 && mx >= left + 14 && mx <= left + 38) return -1;
        if (spread < SPREADS - 1 && mx >= left + W - 38 && mx <= left + W - 14) return 1;
        return 0;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int by = arrowAt(mx, my);
        return by != 0 ? turn(by) : super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        return delta != 0 && turn(delta > 0 ? -1 : 1);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 263 || key == 266) { turn(-1); return true; } // left, page up
        if (key == 262 || key == 267) { turn(1); return true; } // right, page down
        if (minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }

    // ---- drawing -----------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mx, int my, float partial) {
        renderBackground(graphics);
        g = graphics;
        left = (width - W) / 2;
        top = (height - H) / 2;
        spots.clear();
        g.blit(BOOK, left, top, 0, 0, W, H, 512, 256);
        page(spread * 2 + 1, left + 17);
        page(spread * 2 + 2, left + W - 17 - PAGE);
        int over = arrowAt(mx, my), y = top + H - 27;
        if (spread > 0) text(Component.literal("◀"), left + 21, y, over < 0 ? 0xFFE0323A : RED);
        if (spread < SPREADS - 1) text(Component.literal("▶"), left + W - 21 - font.width("▶"), y, over > 0 ? 0xFFE0323A : RED);
        centred(Component.literal("" + (spread * 2 + 1)), left + 17 + PAGE / 2, y, SOFT);
        centred(Component.literal("" + (spread * 2 + 2)), left + W - 17 - PAGE / 2, y, SOFT);
        super.render(graphics, mx, my, partial);
        for (Spot s : spots) {
            if (mx < s.x || my < s.y || mx >= s.x + s.size || my >= s.y + s.size) continue;
            // the compass is only a picture here: just its name, not the nights left
            if (s.stack.is(ModItems.BLOOD_COMPASS.get())) g.renderTooltip(font, s.stack.getHoverName(), mx, my);
            else g.renderTooltip(font, s.stack, mx, my);
            break;
        }
    }

    private void page(int n, int x) {
        int y = top + TOP;
        centred(Component.translatable("manual.mythicweapons." + n + ".title").withStyle(s -> s.withBold(true)), x + PAGE / 2, y, RED);
        g.fill(x + 16, y + 11, x + PAGE - 16, y + 12, SLOT);
        y += 16;
        switch (n) {
            case 1 -> about(x, y);
            case 2 -> parts(x, y);
            case 3 -> build(x, y);
            case 4 -> wake(x, y);
            case 5 -> brew(x, y);
            case 6 -> recipes(x, y, 1);
            case 7 -> candle(x, y);
            case 8 -> recipes(x, y, 2);
            case 9 -> prey(x, y);
            case 10 -> uses(x, y);
            case 11 -> vial(x, y);
            default -> beware(x, y);
        }
    }

    // ---- the pages ---------------------------------------------------------------------------------------------

    private void about(int x, int y) {
        night(x, y, 84);
        altar(x + PAGE / 2, y + 56, 17, true, 0);
        para("1.text", x, y + 90);
    }

    private void parts(int x, int y) {
        y = row(x, y, new ItemStack(RitualBlocks.SACRIFICIAL_BONE_ITEM.get(), 8), "2.bone");
        y = row(x, y, new ItemStack(RitualBlocks.BLOOD_HEART_ITEM.get()), "2.heart");
        y = row(x, y, new ItemStack(Items.PLAYER_HEAD), "2.head");
        row(x, y, new ItemStack(ModItems.BLOOD_COMPASS.get()), "2.moon");
    }

    private void build(int x, int y) {
        night(x, y, 76);
        float bob = (float) Math.sin(net.minecraft.Util.getMillis() / 500.0) * 0.12f;
        altar(x + 88, y + 54, 14, true, 0.75f + bob);
        // seen from above
        for (int i = 0; i < 9; i++) {
            slot(x + 5 + i % 3 * 14, y + 17 + i / 3 * 14, 14, new ItemStack(i == 4 ? RitualBlocks.BLOOD_HEART_ITEM.get() : RitualBlocks.SACRIFICIAL_BONE_ITEM.get()));
        }
        y = para("3.text", x, y + 82);
        para("3.head", x, y + 3);
    }

    private void wake(int x, int y) {
        night(x, y, 70);
        RenderSystem.setShaderColor(1f, 0.16f, 0.18f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        g.blit(MOON, x + 87, y + 3, 40, 40, 10, 10, 12, 12, 128, 64);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        altar(x + 46, y + 48, 13, true, 0);
        item(new ItemStack(Items.ZOMBIE_HEAD), x + 88, y + 46, 12);
        item(new ItemStack(Items.SKELETON_SKULL), x + 101, y + 46, 12);
        item(new ItemStack(Items.CREEPER_HEAD), x + 114, y + 46, 12);
        front(() -> centred(Component.literal("0/" + Purge.TRIAL_KILLS), x + 107, y + 59, 0xFFFF6A5E));
        int at = para("4.text", x, y + 75, Purge.TRIAL_KILLS);
        para("4.who", x, at + 3);
    }

    private void brew(int x, int y) {
        night(x, y, 84);
        altar(x + PAGE / 2, y + 65, 11, true, 0);
        // the sign over the altar, as it looks in the world
        BloodAltar.Recipe r = BloodAltar.recipes(1).get(0);
        Component name = r.result().getHoverName();
        front(() -> {
            float s = Math.min(1f, (PAGE - 44f) / font.width(name));
            int w = Math.round(font.width(name) * s), from = x + (PAGE - w - 14) / 2;
            text(Component.literal("◀"), x + 5, y + 6, 0xFFE0323A);
            text(Component.literal("▶"), x + PAGE - 5 - font.width("▶"), y + 6, 0xFFE0323A);
            scaled(name, from + 14, y + 6 + (1 - s) * 4, s, 0xFFFFFFFF);
            item(r.result(), from, y + 4, 12);
            int i = 0, all = r.ingredients().size() * 26;
            for (Offering o : r.ingredients()) {
                int ix = x + (PAGE - all) / 2 + 26 * i++;
                item(new ItemStack(o.item().get()), ix, y + 19, 11);
                scaled(Component.literal("" + o.count()), ix + 12, y + 22, 0.8f, 0xFF6CF27A);
            }
        });
        int at = step(x, y + 90, "1", "5.arrow");
        at = step(x, at, "2", "5.name");
        para("5.text", x, at + 1);
    }

    /** What goes into every potion of this tier, then what each one needs on top. */
    private void recipes(int x, int y, int tier) {
        List<BloodAltar.Recipe> all = BloodAltar.recipes(tier).stream().filter(r -> r.tier() == tier).toList();
        int base = 3; // blood, wart, flesh come first in every recipe
        List<Offering> common = new ArrayList<>(all.get(0).ingredients().subList(0, base));
        if (tier == 2) common.add(all.get(0).ingredients().get(4)); // glowstone
        scaled(Component.translatable("manual.mythicweapons.always"), x, y + 3, 0.8f, SOFT);
        int cx = x + PAGE - common.size() * 25 + 2;
        for (Offering o : common) {
            item(new ItemStack(o.item().get()), cx, y, 12);
            scaled(Component.literal("" + o.count()), cx + 13, y + 4, 0.8f, INK);
            cx += 25;
        }
        y += 14;
        int step = tier == 1 ? 11 : 14;
        for (BloodAltar.Recipe r : all) {
            List<Offering> own = r.ingredients().subList(base, r.ingredients().size()).stream().filter(o -> o.item().get() != Items.GLOWSTONE_DUST).toList();
            boolean strong = tier == 1 && r.ingredients().stream().anyMatch(o -> o.item().get() == Items.GLOWSTONE_DUST);
            if (strong) continue; // the "+" at the end of its plain one's row
            int size = tier == 1 ? 11 : 13;
            int ix = x;
            for (Offering o : own) {
                item(new ItemStack(o.item().get()), ix, y, size);
                scaled(Component.literal("" + o.count()), ix + size + 1, y + (size - 6) / 2f, 0.8f, INK);
                ix += 23;
            }
            int to = x + 25 + (own.size() - 1) * 23; // the arrow after the ingredients
            text(Component.literal("→"), to, y + (size - 8) / 2, SOFT);
            item(r.result(), to + 10, y, size);
            Component name = shortName(r.result());
            float s = Math.min(1f, (x + PAGE - 9f - to - 12 - size) / font.width(name));
            scaled(name, to + 12 + size, y + (size - 7 * s) / 2, s, INK);
            boolean hasStrong = tier == 1 && all.stream().anyMatch(o -> o != r && BloodPotionItem.copies(o.result()).getEffects().size() > 0
                    && o.ingredients().stream().anyMatch(i -> i.item().get() == Items.GLOWSTONE_DUST)
                    && o.ingredients().stream().anyMatch(i -> i.item().get() == own.get(0).item().get()));
            if (hasStrong) text(Component.literal("+"), x + PAGE - 6, y + 2, RED);
            y += step;
        }
        if (tier == 1) {
            text(Component.literal("+").withStyle(s -> s.withBold(true)), x, y + 4, RED);
            Component more = Component.translatable("manual.mythicweapons.strong");
            text(more, x + 9, y + 4, INK);
            item(new ItemStack(ModItems.BLOOD_OF_PREY.get()), x + PAGE - 49, y + 1, 12);
            scaled(Component.literal("+2"), x + PAGE - 37, y + 5, 0.8f, INK);
            item(new ItemStack(Items.GLOWSTONE_DUST), x + PAGE - 26, y + 1, 12);
            scaled(Component.literal("16"), x + PAGE - 13, y + 5, 0.8f, INK);
        } else para("8.text", x, y + 5);
    }

    /** What the potion does, in one or two words. */
    private static Component shortName(ItemStack potion) {
        var copied = BloodPotionItem.copies(potion);
        if (copied == Potions.TURTLE_MASTER) return Component.translatable("manual.mythicweapons.turtle");
        var e = PotionUtils.getCustomEffects(potion).get(0);
        var name = (e.getEffect() == net.minecraft.world.effect.MobEffects.HEAL ? Component.translatable("manual.mythicweapons.healing") : e.getEffect().getDisplayName()).copy();
        return e.getAmplifier() > 0 ? name.append(" ").append(Component.translatable("potion.potency." + e.getAmplifier())) : name;
    }

    private void candle(int x, int y) {
        Item b = RitualBlocks.SACRIFICIAL_BONE_ITEM.get(), h = RitualBlocks.BLOOD_HEART_ITEM.get();
        craft(x + 16, y, new Item[] {b, h, b, h, ModItems.BLOOD_OF_PREY.get(), h, b, h, b}, ModItems.BLOOD_CANDLE.get());
        y = step(x, y + 60, "1", "7.click");
        y = step(x, y, "2", "7.kill", BloodAltar.UPGRADE_KILLS);
        y = step(x, y, "3", "7.done");
        para("7.text", x, y + 2);
    }

    private void prey(int x, int y) {
        night(x, y, 42);
        for (int i = 0; i < 10; i++) g.blit(DROP, x + 26 + i * 8, y + 6, 0, 0, 9, 9, 18, 9);
        item(new ItemStack(Items.GLASS_BOTTLE), x + 32, y + 20, 16);
        text(Component.literal("→"), x + 62, y + 25, 0xFFFFFFFF);
        item(new ItemStack(ModItems.BLOOD_OF_PREY.get()), x + 82, y + 20, 16);
        y = para("9.text", x, y + 47);
        y = para("9.cost", x, y + 3);
        centred(Component.translatable("manual.mythicweapons.9.drink"), x + PAGE / 2, y + 5, RED);
        y = para("9.ring", x, y + 16);
        y = para("9.heart", x, y + 1);
        para("9.other", x, y + 1);
    }

    private void uses(int x, int y) {
        Item p = ModItems.BLOOD_OF_PREY.get();
        craft(x + 16, y, new Item[] {null, p, null, p, Items.COMPASS, p, null, p, null}, ModItems.BLOOD_COMPASS.get());
        y = para("10.compass", x, y + 57);
        // the brewing stand: blood, wart, an apple three times
        y += 4;
        ItemStack[] chain = {new ItemStack(p), new ItemStack(Items.NETHER_WART), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(ModItems.FURY_POTION.get())};
        int cx = x + 2;
        item(new ItemStack(Items.BREWING_STAND), cx, y, 16);
        cx += 22;
        for (int i = 0; i < chain.length; i++) {
            item(chain[i], cx, y, 16);
            cx += 17;
            if (i < 3) text(Component.literal(i < 2 ? "+" : "→"), cx + 2, y + 5, SOFT);
            cx += 11;
        }
        y = para("10.fury", x, y + 19);
        para("10.more", x, y + 2);
    }

    private void vial(int x, int y) {
        night(x, y, 58);
        item(BloodVialItem.filled(), x + PAGE / 2 - 24, y + 5, 48);
        y = para("11.text", x, y + 64, BloodVialItem.MAX_USES);
        para("11.get", x, y + 3);
    }

    private void beware(int x, int y) {
        y = para("12.text", x, y) + 5;
        y = row(x, y, new ItemStack(Items.CLOCK), "12.dawn");
        y = row(x, y, new ItemStack(RitualBlocks.SACRIFICIAL_BONE_ITEM.get()), "12.broken");
        y = row(x, y, new ItemStack(Items.IRON_SWORD), "12.killed");
        y = row(x, y, new ItemStack(Items.OAK_DOOR), "12.left");
        para("12.after", x, y);
    }

    // ---- pieces ------------------------------------------------------------------------------------------------

    private void text(Component t, int x, int y, int color) {
        g.drawString(font, t, x, y, color, false);
    }

    private void centred(Component t, int x, int y, int color) {
        text(t, x - font.width(t) / 2, y, color);
    }

    private void scaled(Component t, float x, float y, float s, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, t, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Over the blocks of a picture. */
    private void front(Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 220);
        draw.run();
        g.pose().popPose();
    }

    private int wrapped(Component t, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(t, w)) {
            g.drawString(font, line, x, y, color, false);
            y += 9;
        }
        return y;
    }

    /** Lines of the page's text; returns where they end. */
    private int para(String key, int x, int y, Object... args) {
        return wrapped(Component.translatable("manual.mythicweapons." + key, args), x, y, PAGE, INK);
    }

    /** An item in a slot and what to know about it next to it. */
    private int row(int x, int y, ItemStack stack, String key) {
        slot(x, y, 20, stack);
        int end = wrapped(Component.translatable("manual.mythicweapons." + key), x + 25, y + 1, PAGE - 25, INK);
        return Math.max(end, y + 20) + 5;
    }

    /** A line with a red mark before it. */
    private int step(int x, int y, String mark, String key, Object... args) {
        text(Component.literal(mark).withStyle(s -> s.withBold(true)), x, y, RED);
        int in = 5 + font.width(Component.literal(mark).withStyle(s -> s.withBold(true)));
        return wrapped(Component.translatable("manual.mythicweapons." + key, args), x + in, y, PAGE - in, INK) + 2;
    }

    /** The dark frame behind a picture, across the page. */
    private void night(int x, int y, int h) {
        g.fill(x, y, x + PAGE, y + h, FRAME);
        g.fill(x + 1, y + 1, x + PAGE - 1, y + h - 1, NIGHT);
    }

    private void slot(int x, int y, int size, ItemStack stack) {
        g.fill(x, y, x + size, y + size, SLOT_DARK);
        g.fill(x + 1, y + 1, x + size, y + size, SLOT);
        if (!stack.isEmpty()) item(stack, x + (size - (size > 16 ? 16 : size - 2)) / 2, y + (size - (size > 16 ? 16 : size - 2)) / 2, size > 16 ? 16 : size - 2);
    }

    /** An item of this size (its count too, if more than one and full size); the cursor over it says what it is. */
    private void item(ItemStack stack, int x, int y, int size) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(size / 16f, size / 16f, 1);
        g.renderItem(stack, 0, 0);
        if (stack.getCount() > 1 && size >= 16) g.renderItemDecorations(font, stack, 0, 0);
        pose.popPose();
        spots.add(new Spot(x, y, size, stack));
    }

    /** A crafting grid (null = empty) and what comes out. */
    private void craft(int x, int y, Item[] grid, Item result) {
        for (int i = 0; i < 9; i++) slot(x + i % 3 * 18, y + i / 3 * 18, 18, grid[i] == null ? ItemStack.EMPTY : new ItemStack(grid[i]));
        text(Component.literal("→"), x + 61, y + 23, SOFT);
        slot(x + 76, y + 15, 24, new ItemStack(result));
    }

    /**
     * The altar itself from the real blocks, seen from a corner; (cx, cy): the heart's middle on the screen, scale:
     * a block's size. The head floats lift blocks above its place.
     */
    private void altar(int cx, int cy, float scale, boolean head, float lift) {
        g.flush();
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 120);
        pose.mulPoseMatrix(new Matrix4f().scaling(1f, -1f, 1f));
        pose.scale(scale, scale, scale);
        pose.mulPose(new Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0f));
        Lighting.setupFor3DItems();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            block((dx == 0 && dz == 0 ? RitualBlocks.BLOOD_HEART : RitualBlocks.SACRIFICIAL_BONE).get().defaultBlockState(), dx, 0, dz);
        }
        if (head) {
            // the block itself draws nothing here (its block entity would): the item's own model, standing on the heart
            pose.pushPose();
            pose.translate(0, 1 + lift, 0);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
            minecraft.getItemRenderer().renderStatic(new ItemStack(Items.PLAYER_HEAD), net.minecraft.world.item.ItemDisplayContext.NONE,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, g.bufferSource(), minecraft.level, 0);
            pose.popPose();
        }
        g.flush();
        pose.popPose();
    }

    private void block(BlockState state, float x, float y, float z) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x - 0.5f, y - 0.5f, z - 0.5f);
        minecraft.getBlockRenderer().renderSingleBlock(state, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                net.minecraftforge.client.model.data.ModelData.EMPTY, null);
        pose.popPose();
    }
}
