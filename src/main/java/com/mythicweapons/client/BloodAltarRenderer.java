package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mythicweapons.block.AltarBlock;
import com.mythicweapons.BloodAltar;
import com.mythicweapons.block.BloodHeartBlockEntity;
import com.mythicweapons.item.BloodPotionItem;
import com.mythicweapons.item.BloodRingItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import org.joml.Matrix4f;

/**
 * The sign over a working blood altar (above the head on it), like the altars' (AltarRenderer): arrows and the chosen potion with its icon,
 * its number among the recipes, one row per ingredient with have/needed, and how to use it.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.mythicweapons.MythicWeapons.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public class BloodAltarRenderer implements BlockEntityRenderer<BloodHeartBlockEntity> {
    private static final int ENOUGH = 0xFF6CF27A, MISSING = 0xFFFF6A5E, NAME = 0xFFFFFFFF, HINT = 0xFFA08080, BACKGROUND = 0x70000000;
    private static final double SHOW_DISTANCE = 12;
    private static final float SCALE = 0.0125f;
    private static final int ROW = 12, ICON = 10;

    private final ItemRenderer items;
    private final Font font;

    public BloodAltarRenderer(BlockEntityRendererProvider.Context ctx) {
        this.items = ctx.getItemRenderer();
        this.font = ctx.getFont();
    }

    @Override
    public void render(BloodHeartBlockEntity table, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Player player = Minecraft.getInstance().player;
        if (player == null || table.getLevel() == null || !table.active() || !BloodAltar.whole(table.getLevel(), table.getBlockPos())
                || player.distanceToSqr(table.getBlockPos().getCenter()) > SHOW_DISTANCE * SHOW_DISTANCE) return;
        List<BloodAltar.Recipe> all = BloodAltar.recipes(table.tier());
        int index = table.recipe();
        BloodAltar.Recipe recipe = all.get(index);
        ItemStack result = recipe.result();
        boolean creative = player.getAbilities().instabuild;

        Component name = result.getHoverName();
        // the recipe's number and what it does (long and strong ones share the plain one's name)
        MutableComponent page = Component.literal((table.tier() == 2 ? "II  ·  " : "") + (index + 1) + "/" + all.size()).withStyle(s -> s.withColor(HINT));
        for (var effect : PotionUtils.getCustomEffects(result)) {
            MutableComponent e = effect.getEffect().getDisplayName().copy();
            if (effect.getAmplifier() > 0) e.append(" ").append(Component.translatable("potion.potency." + effect.getAmplifier()));
            if (effect.getDuration() > 20) e.append(" (").append(net.minecraft.world.effect.MobEffectUtil.formatDuration(effect, 1f)).append(")");
            page.append(Component.literal("  ·  ").withStyle(s -> s.withColor(HINT))).append(e.withStyle(s -> s.withColor(0xFFE0C0C0)));
        }
        List<Component> rows = new ArrayList<>();
        for (AltarBlock.Offering o : recipe.ingredients()) {
            MutableComponent row = o.item().get().getDescription().copy().withStyle(s -> s.withColor(NAME));
            if (creative) row.append(Component.literal("  ×" + o.count()).withStyle(s -> s.withColor(NAME)));
            else {
                int have = player.getInventory().countItem(o.item().get());
                int color = have >= o.count() ? ENOUGH : MISSING;
                row.append(Component.literal("  " + Math.min(have, o.count()) + "/" + o.count()).withStyle(s -> s.withColor(color)));
            }
            rows.add(row);
        }
        Component hint = Component.translatable("tooltip.mythicweapons.blood_table.hint").withStyle(s -> s.withColor(HINT));

        // the title: ◀ [icon] name ▶, the arrows clickable (onClick)
        int wl = font.width(LEFT), wr = font.width(RIGHT), wn = font.width(name);
        int titleWidth = wl + GAP + ICON + 2 + wn + GAP + wr;
        int width = Math.max(Math.max(titleWidth, font.width(hint)), font.width(page));
        for (Component r : rows) width = Math.max(width, ICON + 2 + font.width(r));
        int lines = rows.size() + 3; // title, page, rows, hint
        int height = ROW * lines;

        float time = table.getLevel().getGameTime() + partialTick;
        double lift = 2.1 + height * SCALE + Math.sin(time * 0.06) * 0.03;
        int tx = -titleWidth / 2;
        Board board = new Board(table.getBlockPos(), table.getBlockPos().getCenter().add(0, lift - 0.5, 0), tx, titleWidth, wl, wr,
                table.getLevel().getGameTime());
        BOARDS.put(table.getBlockPos(), board);
        Integer hover = board.under(Minecraft.getInstance().gameRenderer.getMainCamera());
        pose.pushPose();
        pose.translate(0.5, lift, 0.5);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-SCALE, -SCALE, SCALE);
        Matrix4f m = pose.last().pose();
        int left = -width / 2;

        // the potion: icon and name between the arrows; what the cursor is on lights up
        draw(LEFT.copy().withStyle(s -> s.withColor(Integer.valueOf(-1).equals(hover) ? 0xFFFFFFFF : BloodRingItem.BLOOD_RED)), tx, 1, m, buffers);
        icon(result, tx + wl + GAP + ICON / 2f, ICON / 2f, pose, buffers, table, overlay);
        draw(Integer.valueOf(0).equals(hover) ? name.copy().withStyle(s -> s.withUnderlined(true)) : name, tx + wl + GAP + ICON + 2, 1, m, buffers);
        draw(RIGHT.copy().withStyle(s -> s.withColor(Integer.valueOf(1).equals(hover) ? 0xFFFFFFFF : BloodRingItem.BLOOD_RED)), tx + titleWidth - wr, 1, m, buffers);
        draw(page, -font.width(page) / 2f, ROW + 1, m, buffers);
        for (int i = 0; i < rows.size(); i++) {
            int y = ROW * (i + 2);
            draw(rows.get(i), left + ICON + 2, y + 1, m, buffers);
            icon(new ItemStack(recipe.ingredients().get(i).item().get()), left + ICON / 2f, y + ICON / 2f, pose, buffers, table, overlay);
        }
        draw(hint, -font.width(hint) / 2f, ROW * (rows.size() + 2) + 1, m, buffers);
        pose.popPose();
    }

    private static final Component LEFT = Component.literal("◀").withStyle(s -> s.withBold(true)),
            RIGHT = Component.literal("▶").withStyle(s -> s.withBold(true));
    private static final int GAP = 6;
    /** Clicks this far outside an arrow (font pixels) still count. */
    private static final int SLACK = 4;
    /** How far the sign can be clicked from (blocks). */
    private static final double REACH = 7;

    /** Where a sign was last drawn (world), and its title's layout in font pixels: for the clicks. */
    private record Board(net.minecraft.core.BlockPos heart, net.minecraft.world.phys.Vec3 origin, int tx, int titleWidth, int wl, int wr, long drawnAt) {
        /** What the camera looks at on this sign: -1 / +1 an arrow, 0 the potion's name, null nothing; within REACH. */
        Integer under(net.minecraft.client.Camera camera) {
            int[] hit = at(camera);
            return hit == null || hit[0] == Integer.MIN_VALUE ? null : hit[0];
        }

        /** {what, distance} or null. */
        int[] at(net.minecraft.client.Camera camera) {
            org.joml.Vector3f look = camera.getLookVector(), up = camera.getUpVector(), leftV = camera.getLeftVector();
            net.minecraft.world.phys.Vec3 eye = camera.getPosition(), rel = origin.subtract(eye);
            double t = rel.x * look.x() + rel.y * look.y() + rel.z * look.z();
            if (t <= 0.2 || t > REACH) return null;
            net.minecraft.world.phys.Vec3 off = eye.add(look.x() * t, look.y() * t, look.z() * t).subtract(origin);
            double fx = -(off.x * leftV.x() + off.y * leftV.y() + off.z * leftV.z()) / SCALE;
            double fy = -(off.x * up.x() + off.y * up.y() + off.z * up.z()) / SCALE;
            int what = Integer.MIN_VALUE;
            if (fy >= -SLACK && fy <= ROW + 1) {
                if (fx >= tx - SLACK && fx <= tx + wl + SLACK) what = -1;
                else if (fx >= tx + titleWidth - wr - SLACK && fx <= tx + titleWidth + SLACK) what = 1;
                else if (fx > tx + wl && fx < tx + titleWidth - wr) what = 0;
            }
            return new int[] {what, (int) (t * 100)};
        }
    }

    private static final java.util.Map<net.minecraft.core.BlockPos, Board> BOARDS = new java.util.HashMap<>();

    /** A click (use or attack) while looking at a sign's arrow or potion: to the server, and not to the world. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onClick(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null || (!event.isUseItem() && !event.isAttack())) return;
        long now = mc.level.getGameTime();
        BOARDS.values().removeIf(b -> now - b.drawnAt() > 40);
        Board best = null;
        int bestWhat = 0, bestDist = Integer.MAX_VALUE;
        for (Board b : BOARDS.values()) {
            if (now - b.drawnAt() > 2) continue;
            int[] hit = b.at(mc.gameRenderer.getMainCamera());
            if (hit == null || hit[0] == Integer.MIN_VALUE || hit[1] >= bestDist) continue;
            best = b;
            bestWhat = hit[0];
            bestDist = hit[1];
        }
        if (best == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isUseItem() || bestWhat != 0) com.mythicweapons.network.ModNetwork.sendAltarClick(best.heart(), bestWhat);
    }

    private void draw(Component text, float x, float y, Matrix4f m, MultiBufferSource buffers) {
        font.drawInBatch(text, x, y, 0xFFFFFFFF, false, m, buffers, Font.DisplayMode.NORMAL, BACKGROUND, LightTexture.FULL_BRIGHT);
    }

    private void icon(ItemStack stack, float x, float y, PoseStack pose, MultiBufferSource buffers, BloodHeartBlockEntity table, int overlay) {
        pose.pushPose();
        pose.translate(x, y, -1);
        pose.scale(ICON, -ICON, -ICON);
        items.renderStatic(stack, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, overlay, pose, buffers, table.getLevel(), 0);
        pose.popPose();
    }
}
