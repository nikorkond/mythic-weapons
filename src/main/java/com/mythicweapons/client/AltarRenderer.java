package com.mythicweapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mythicweapons.block.AltarBlock;
import com.mythicweapons.block.AltarBlockEntity;
import com.mythicweapons.item.WeaponTheme;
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
import org.joml.Matrix4f;

/**
 * A sign floating above the altar, always facing the camera: the weapon it creates, then one row per offering
 * item with its icon, name and a counter (what you have / what's needed): green when you have enough, red
 * when you don't. Shown within SHOW_DISTANCE blocks.
 */
public class AltarRenderer implements BlockEntityRenderer<AltarBlockEntity> {
    private static final int ENOUGH = 0xFF6CF27A, MISSING = 0xFFFF6A5E, NAME = 0xFFFFFFFF, BACKGROUND = 0x70000000;
    private static final double SHOW_DISTANCE = 12;
    /** Font pixels -> blocks. */
    private static final float SCALE = 0.0125f;
    private static final int ROW = 12, ICON = 10;

    private final ItemRenderer items;
    private final Font font;

    public AltarRenderer(BlockEntityRendererProvider.Context ctx) {
        this.items = ctx.getItemRenderer();
        this.font = ctx.getFont();
    }

    @Override
    public void render(AltarBlockEntity altar, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (!(altar.getBlockState().getBlock() instanceof AltarBlock block) || altar.getLevel() == null) return;
        Player player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(altar.getBlockPos().getCenter()) > SHOW_DISTANCE * SHOW_DISTANCE) return;
        WeaponTheme theme = WeaponTheme.of(block.getWeaponId());
        boolean creative = player.getAbilities().instabuild;

        // rows: text after the icon
        Component title = Component.translatable("tooltip.mythicweapons.altar.creates", block.getResult().getDescription())
                .withStyle(s -> s.withColor(theme.title()));
        List<Component> rows = new ArrayList<>();
        for (AltarBlock.Offering o : block.getOfferings()) {
            MutableComponent row = o.item().get().getDescription().copy().withStyle(s -> s.withColor(NAME));
            if (creative) {
                row.append(Component.literal("  ×" + o.count()).withStyle(s -> s.withColor(NAME)));
            } else {
                int have = player.getInventory().countItem(o.item().get());
                int color = have >= o.count() ? ENOUGH : MISSING;
                row.append(Component.literal("  " + Math.min(have, o.count()) + "/" + o.count()).withStyle(s -> s.withColor(color)));
            }
            rows.add(row);
        }
        int width = font.width(title);
        for (Component r : rows) width = Math.max(width, ICON + 2 + font.width(r));
        int height = ROW * (rows.size() + 1);

        float time = altar.getLevel().getGameTime() + partialTick;
        pose.pushPose();
        pose.translate(0.5, 1.25 + height * SCALE + Math.sin(time * 0.06) * 0.03, 0.5);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-SCALE, -SCALE, SCALE); // font space: x right, y down, the camera at -z
        Matrix4f m = pose.last().pose();

        int left = -width / 2;
        font.drawInBatch(title, -font.width(title) / 2f, 0, 0xFFFFFFFF, false, m, buffers, Font.DisplayMode.NORMAL,
                BACKGROUND, LightTexture.FULL_BRIGHT);
        for (int i = 0; i < rows.size(); i++) {
            int y = ROW * (i + 1);
            font.drawInBatch(rows.get(i), left + ICON + 2, y + 1, 0xFFFFFFFF, false, m, buffers,
                    Font.DisplayMode.NORMAL, BACKGROUND, LightTexture.FULL_BRIGHT);
            // the item's inventory icon, ICON font pixels wide
            pose.pushPose();
            pose.translate(left + ICON / 2f, y + ICON / 2f, -1);
            pose.scale(ICON, -ICON, -ICON); // GUI item space (y up, viewer at +z) inside font space
            items.renderStatic(new ItemStack(block.getOfferings().get(i).item().get()), ItemDisplayContext.GUI,
                    LightTexture.FULL_BRIGHT, overlay, pose, buffers, altar.getLevel(), 0);
            pose.popPose();
        }
        pose.popPose();
    }
}
