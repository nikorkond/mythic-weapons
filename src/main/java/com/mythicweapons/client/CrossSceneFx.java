package com.mythicweapons.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.mythicweapons.CrossScene;
import com.mythicweapons.Fx;
import com.mythicweapons.ModItems;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What flies and shines around the two in the Golden Cross's scene, for everyone who sees them: the cross's trail, the star
 * of each blow, rays of the lifted cross, the great cross of light at the end, the ground that breaks and its pieces.
 * All of it depends only on the scene's time.
 */
final class CrossSceneFx {
    private static final int GOLD = 0xFFC64A, PALE = 0xFFF3CF, BLOOD = 0xFF1A22;

    // ---- particles, once a tick -------------------------------------------------------------------------------------

    static void tick(CrossSceneView.Scene s, ClientLevel level) {
        int t = s.t;
        CrossSceneRig[] rigs = s.rigs(t);
        Vec3 face = s.world(rigs[1].face);
        Random rnd = new Random(t * 31L);
        if (isHit(t)) {
            boolean soft = t == CrossScene.SLAM;
            if (!soft) {
                spray(level, Fx.dust(0xFF8A0A12, 0.5f), face, 6, 0.12, rnd);
            }
        }
        if (t == CrossScene.FALLEN || t == CrossScene.SLAM) dust(s, level, s.world(rigs[1].heart), 26, 0.22, rnd);
        if (t == CrossScene.LANDS) dust(s, level, s.point(0, 0, 0.5), 18, 0.16, rnd);
        if (t == CrossScene.FINAL + 3) {
            spray(level, new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(ModItems.goldenCross())), face, 45, 0.42, rnd);
            spray(level, ParticleTypes.ELECTRIC_SPARK, face, 60, 1.1, rnd);
            spray(level, Fx.dust(0xFF8A0A12, 1.2f), face, 18, 0.3, rnd);
            dust(s, level, face, 60, 0.45, rnd);
            for (int i = 0; i < 40; i++) {
                double a = i * Mth.TWO_PI / 40;
                level.addParticle(ParticleTypes.CLOUD, face.x + Math.cos(a), s.at.y + 0.1, face.z + Math.sin(a), Math.cos(a) * 0.45, 0.02, Math.sin(a) * 0.45);
            }
        }
        if (t > CrossScene.FINAL + 6 && t < CrossScene.FINAL + 30 && t % 2 == 0) { // embers
            Vec3 at = face.add(rnd.nextGaussian() * 1.4, 0, rnd.nextGaussian() * 1.4);
            level.addParticle(ParticleTypes.SMALL_FLAME, at.x, s.at.y + 0.1, at.z, 0, 0.04 + rnd.nextDouble() * 0.05, 0);
        }
    }

    private static boolean isHit(int t) {
        for (int hit : CrossScene.HITS) if (hit == t) return true;
        return false;
    }

    private static void spray(ClientLevel level, ParticleOptions p, Vec3 at, int n, double speed, Random rnd) {
        for (int i = 0; i < n; i++)
            level.addParticle(p, at.x + rnd.nextGaussian() * 0.06, at.y + rnd.nextGaussian() * 0.05, at.z + rnd.nextGaussian() * 0.06,
                    rnd.nextGaussian() * speed * 0.6, Math.abs(rnd.nextGaussian()) * speed * 0.6, rnd.nextGaussian() * speed * 0.6);
    }

    private static void dust(CrossSceneView.Scene s, ClientLevel level, Vec3 at, int n, double speed, Random rnd) {
        BlockState ground = ground(s, level);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI, v = speed * (0.4 + rnd.nextDouble() * 0.6);
            if (ground != null) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x + Math.cos(a) * 0.3, s.at.y + 0.1, at.z + Math.sin(a) * 0.3, Math.cos(a) * v * 4, 0.2, Math.sin(a) * v * 4);
        }
    }

    private static BlockState ground(CrossSceneView.Scene s, ClientLevel level) {
        BlockState b = level.getBlockState(BlockPos.containing(s.at.add(0, -0.2, 0)));
        return b.isAir() || b.getRenderShape() != RenderShape.MODEL ? null : b;
    }

    // ---- solid: broken ground ---------------------------------------------------------------------------------------

    static void renderStage(RenderLevelStageEvent event) {
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES, light = event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER; // after the clouds
        if (!solid && !light) return;
        for (CrossSceneView.Scene s : CrossSceneView.scenes()) {
            float time = CrossSceneView.time(s, event.getPartialTick());
            if (time > CrossScene.END) continue;
            PoseStack stack = light ? new PoseStack() : event.getPoseStack(); // after the clouds the game has the camera's turn applied already
            Vec3 cam = event.getCamera().getPosition();
            stack.pushPose();
            stack.translate(s.at.x - cam.x, s.at.y - cam.y, s.at.z - cam.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - s.yaw)); // now the scene's own space: right, up, back
            if (solid) rubble(s, stack, time);
            else lights(s, stack, event.getCamera(), time);
            stack.popPose();
        }
    }

    private static void rubble(CrossSceneView.Scene s, PoseStack stack, float time) {
        Minecraft mc = Minecraft.getInstance();
        BlockState ground = ground(s, mc.level);
        if (ground == null) return;
        int packed = LevelRenderer.getLightColor(mc.level, BlockPos.containing(s.at.add(0, 0.5, 0)));
        var buffers = mc.renderBuffers().bufferSource();
        Random rnd = new Random(5);
        // small pieces: when the back meets the ground, when it is thrown on it again
        pieces(mc, stack, buffers, ground, packed, time - CrossScene.FALLEN, 9, 0.5f, 1.05f, 0.1f, 0.11f, rnd);
        pieces(mc, stack, buffers, ground, packed, time - CrossScene.SLAM, 14, 0.7f, 1.15f, 0.13f, 0.13f, rnd);
        float t = time - CrossScene.FINAL - 3;
        pieces(mc, stack, buffers, ground, packed, t, 46, 1.0f, (float) CrossScene.FACE, 0.3f, 0.24f, rnd);
        // the crater: blocks pushed up around them
        if (t > 0) for (int ring = 0; ring < 2; ring++) {
            int n = ring == 0 ? 11 : 15;
            for (int i = 0; i < n; i++) {
                double a = (i + rnd.nextDouble() * 0.6) * Mth.TWO_PI / n, r = 1.75 + ring * 1.05 + rnd.nextDouble() * 0.3;
                float size = 0.42f + rnd.nextFloat() * 0.35f - ring * 0.12f, tilt = 28 + rnd.nextFloat() * 26, turn = rnd.nextFloat() * 40 - 20;
                float up = Mth.clamp((t - ring * 1.5f) / 2.5f, 0, 1), down = Mth.clamp((CrossScene.END - 4 - time) / 14f, 0, 1);
                up = (1 - (1 - up) * (1 - up)) * down;
                if (up <= 0) continue;
                stack.pushPose();
                stack.translate(Math.cos(a) * r, -size * 0.95f + up * size * 0.85f, -CrossScene.FACE * 0.7 + Math.sin(a) * r);
                stack.mulPose(Axis.YP.rotationDegrees((float) -Math.toDegrees(a) + turn));
                stack.mulPose(Axis.ZP.rotationDegrees(-tilt * up)); // leaning outwards
                stack.scale(size, size, size);
                stack.translate(-0.5, 0, -0.5);
                mc.getBlockRenderer().renderSingleBlock(ground, stack, buffers, packed, OverlayTexture.NO_OVERLAY);
                stack.popPose();
            }
        }
        buffers.endBatch();
    }

    /** n blocks thrown from around (0, 0, forward); they fall, lie a while and shrink. */
    private static void pieces(Minecraft mc, PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers, BlockState ground, int packed,
                               float t, int n, float around, float forward, float speed, float big, Random rnd) {
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI, r = around * (0.35 + rnd.nextDouble() * 0.65);
            float v = speed * (0.35f + rnd.nextFloat() * 0.65f), vy = speed * (0.8f + rnd.nextFloat() * 1.1f), size = big * (0.4f + rnd.nextFloat() * 0.9f), spin = 10 + rnd.nextFloat() * 25, ax = rnd.nextFloat() - 0.5f, az = rnd.nextFloat() - 0.5f;
            if (t <= 0 || t > 40) continue;
            float g = 0.032f, lands = (vy + Mth.sqrt(vy * vy + 2 * g * 0.1f)) / g, fly = Math.min(t, lands);
            float y = Math.max(0, 0.1f + vy * fly - g * fly * fly / 2), left = Mth.clamp((40 - t) / 10f, 0, 1);
            stack.pushPose();
            stack.translate(Math.cos(a) * (r + v * fly), y + size * 0.3f, -forward + Math.sin(a) * (r + v * fly));
            stack.mulPose(new org.joml.Quaternionf().rotateAxis(spin * fly * Mth.DEG_TO_RAD, new Vector3f(ax, 0.4f, az).normalize()));
            stack.scale(size * left, size * left, size * left);
            stack.translate(-0.5, -0.5, -0.5);
            mc.getBlockRenderer().renderSingleBlock(ground, stack, buffers, packed, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
    }

    // ---- light ------------------------------------------------------------------------------------------------------

    private static BufferBuilder out;
    private static Matrix4f mat;
    /** The camera's right and up, in the scene's space. */
    private static final Vector3f RIGHT = new Vector3f(), UP = new Vector3f();

    private static void lights(CrossSceneView.Scene s, PoseStack stack, Camera camera, float time) {
        mat = stack.last().pose();
        var turn = Axis.YP.rotationDegrees(-(180 - s.yaw));
        turn.transform(camera.getLeftVector().mul(-1, RIGHT));
        turn.transform(UP.set(camera.getUpVector()));
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        out = tess.getBuilder();

        // shadows under both
        RenderSystem.defaultBlendFunc();
        out.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (CrossSceneRig rig : s.rigs(time)) shadow(rig);
        tess.end();

        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        out.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        CrossSceneRig[] rigs = s.rigs(time);
        trail(s, time);
        for (int hit : CrossScene.HITS) if (hit != CrossScene.SLAM) star(new Vector3f(s.rigs(hit)[1].face), time - hit, hit == CrossScene.BLOWS[CrossScene.BLOWS.length - 1] || hit < 30 ? 1.25f : 0.8f);
        heart(rigs[1], time);
        raised(rigs[0], time);
        end(s, time);
        tess.end();

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private static void v(Vector3f p, int rgb, float alpha) {
        out.vertex(mat, p.x, p.y, p.z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Mth.clamp(alpha, 0, 1) * 255)).endVertex();
    }

    private static void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, float a1, float b1, float c1, float d1) {
        v(a, rgb, a1); v(b, rgb, b1); v(c, rgb, c1);
        v(a, rgb, a1); v(c, rgb, c1); v(d, rgb, d1);
    }

    /** A point on a plate that faces the camera. */
    private static Vector3f plate(Vector3f at, float x, float y) {
        return new Vector3f(at.x + RIGHT.x * x + UP.x * y, at.y + RIGHT.y * x + UP.y * y, at.z + RIGHT.z * x + UP.z * y);
    }

    private static void glow(Vector3f at, float r, int rgb, float alpha) {
        int n = 20;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            v(at, rgb, alpha);
            v(plate(at, Mth.cos(a) * r, Mth.sin(a) * r), rgb, 0);
            v(plate(at, Mth.cos(b) * r, Mth.sin(b) * r), rgb, 0);
        }
    }

    /** A thin ray on the plate, from r0 to r1. */
    private static void ray(Vector3f at, float angle, float r0, float r1, float half, int rgb, float alpha) {
        float c = Mth.cos(angle), s = Mth.sin(angle);
        v(plate(at, c * r0 - s * half, s * r0 + c * half), rgb, alpha);
        v(plate(at, c * r0 + s * half, s * r0 - c * half), rgb, alpha);
        v(plate(at, c * r1, s * r1), rgb, 0);
    }

    private static void ring(Vector3f at, float r, float thick, int rgb, float alpha, boolean flat) {
        int n = 40;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n, in = Math.max(0, r - thick);
            Vector3f p1 = on(at, a, in, flat), p2 = on(at, a, r, flat), p3 = on(at, b, r, flat), p4 = on(at, b, in, flat);
            quad(p1, p2, p3, p4, rgb, 0, alpha, alpha, 0);
        }
    }

    private static Vector3f on(Vector3f at, float a, float r, boolean flat) {
        return flat ? new Vector3f(at.x + Mth.cos(a) * r, at.y, at.z + Mth.sin(a) * r) : plate(at, Mth.cos(a) * r, Mth.sin(a) * r);
    }

    private static void shadow(CrossSceneRig rig) {
        Vector3f h = rig.bones[CrossSceneRig.PELVIS].getTranslation(new Vector3f()), c = new Vector3f(rig.headAt);
        float high = Math.max(h.y, 0.1f), alpha = 0.4f * Mth.clamp(1.6f - high, 0.25f, 1);
        Vector3f mid = new Vector3f((h.x + c.x) / 2, 0.012f, (h.z + c.z) / 2);
        float rx = 0.42f + Math.abs(h.x - c.x) / 2, rz = 0.42f + Math.abs(h.z - c.z) / 2;
        for (int i = 0; i < 20; i++) {
            float a = i * Mth.TWO_PI / 20, b = (i + 1) * Mth.TWO_PI / 20;
            v(mid, 0, alpha);
            v(new Vector3f(mid.x + Mth.cos(a) * rx, mid.y, mid.z + Mth.sin(a) * rz), 0, 0);
            v(new Vector3f(mid.x + Mth.cos(b) * rx, mid.y, mid.z + Mth.sin(b) * rz), 0, 0);
        }
    }

    /** Where the cross has just been: only as bright as it was fast. */
    private static void trail(CrossSceneView.Scene s, float time) {
        if (time > CrossScene.FINAL + 4) return;
        float step = 0.3f;
        int n = 11;
        CrossSceneRig last = s.rigs(time)[0];
        for (int i = 1; i <= n && time - i * step > 0; i++) {
            CrossSceneRig now = CrossSceneRig.both(time - i * step)[0];
            float fast = last.tip.distance(now.tip) / step, a = Mth.clamp((fast - 0.16f) * 2.2f, 0, 0.75f), k = 1 - (i - 1f) / n, k2 = 1 - (float) i / n;
            if (a > 0) {
                Vector3f m1 = new Vector3f(last.grip).lerp(last.tip, 0.3f), m2 = new Vector3f(now.grip).lerp(now.tip, 0.3f);
                quad(m1, last.tip, now.tip, m2, GOLD, 0, a * k, a * k2, 0);
                Vector3f e1 = new Vector3f(last.grip).lerp(last.tip, 0.86f), e2 = new Vector3f(now.grip).lerp(now.tip, 0.86f);
                quad(e1, last.tip, now.tip, e2, PALE, 0, a * k, a * k2, 0);
            }
            last = now;
        }
    }

    /** A blow: a star with four long points, a few short ones, a ring. */
    private static void star(Vector3f at, float t, float size) {
        if (t < 0 || t > 6) return;
        float k = t / 6, grow = 1 - (1 - k) * (1 - k) * (1 - k), fade = 1 - k * k;
        at.add(new Vector3f(RIGHT).cross(UP).mul(0.12f)); // before the face, not in it
        glow(at, 0.5f * size, PALE, 0.8f * fade * fade);
        for (int i = 0; i < 4; i++) {
            ray(at, i * Mth.HALF_PI + 0.35f, 0, (i % 2 == 0 ? 1.5f : 0.85f) * size * (0.4f + 0.6f * grow), 0.07f * size * (1 - k), PALE, fade);
            ray(at, i * Mth.HALF_PI + 1.13f, 0.1f, 0.6f * size * (0.4f + 0.6f * grow), 0.035f * size * (1 - k), GOLD, fade);
        }
        Random rnd = new Random((long) (at.x * 900 + size * 70)); // sparks
        for (int i = 0; i < 16; i++) {
            Vector3f d = new Vector3f((float) rnd.nextGaussian(), Math.abs((float) rnd.nextGaussian()), (float) rnd.nextGaussian()).normalize();
            float far = size * (0.5f + rnd.nextFloat() * 1.3f), r = far * grow, tail = far * 0.35f * (1 - k);
            Vector3f p = new Vector3f(d).mul(r).add(at).add(0, -0.35f * k * k, 0), q = new Vector3f(d).mul(Math.max(0, r - tail)).add(at).add(0, -0.3f * k * k, 0);
            Vector3f w = new Vector3f(d).cross(new Vector3f(RIGHT).cross(UP)).normalize().mul(0.011f);
            v(new Vector3f(p).add(w), PALE, fade);
            v(new Vector3f(p).sub(w), PALE, fade);
            v(q, GOLD, 0);
        }
        ring(at, 0.95f * size * grow, 0.13f * size, GOLD, 0.6f * (1 - k), false);
    }

    /** The heart of the False God beats in the vessel's chest while the cross is up. */
    private static void heart(CrossSceneRig vessel, float time) {
        float from = time - CrossScene.RAISE, to = CrossScene.FINAL + 8 - time;
        if (from < 0 || to < 0) return;
        float beat = time % 14 / 14, pulse = Math.max(0, 1 - beat * 3) + Math.max(0, 1 - Math.abs(beat - 0.28f) * 9) * 0.6f, a = Mth.clamp(Math.min(from / 8, to / 5), 0, 1);
        glow(vessel.heart, 0.3f + pulse * 0.16f, BLOOD, a * (0.35f + pulse * 0.5f));
    }

    private static void raised(CrossSceneRig a, float time) {
        float k = Mth.clamp((time - CrossScene.RAISE - 6) / 20f, 0, 1), end = CrossScene.FINAL + 3 - time;
        if (k <= 0 || end < 0) return;
        k *= Mth.clamp(end / 3, 0, 1);
        float beat = 1 + 0.08f * Mth.sin(time * 1.3f);
        // light is drawn into it: streaks from all around
        Random from = new Random(3);
        for (int i = 0; i < 46; i++) {
            Vector3f d = new Vector3f((float) from.nextGaussian(), (float) from.nextGaussian(), (float) from.nextGaussian()).normalize();
            float way = (time * (0.035f + from.nextFloat() * 0.03f) + from.nextFloat()) % 1, r = 2.6f * (1 - way * way), len = 0.1f + 0.5f * way, a0 = k * Mth.sin(way * Mth.PI) * 0.9f;
            Vector3f p = new Vector3f(d).mul(r).add(a.middle), q = new Vector3f(d).mul(r + len).add(a.middle);
            Vector3f w = new Vector3f(d).cross(new Vector3f(RIGHT).cross(UP)).normalize().mul(0.012f);
            v(new Vector3f(p).add(w), PALE, a0);
            v(new Vector3f(p).sub(w), PALE, a0);
            v(q, GOLD, 0);
        }
        glow(a.middle, (0.6f + 0.9f * k) * beat, GOLD, 0.55f * k);
        glow(a.middle, 0.42f * beat, PALE, 0.75f * k);
        Random rnd = new Random(9);
        for (int i = 0; i < 18; i++) {
            float angle = i * Mth.TWO_PI / 18 + rnd.nextFloat() * 0.3f + time * (i % 2 == 0 ? 0.013f : -0.009f), len = (0.9f + rnd.nextFloat() * 1.5f) * k * (1 + 0.15f * Mth.sin(time * 0.4f + i));
            ray(a.middle, angle, 0.12f, len, 0.05f + rnd.nextFloat() * 0.05f, i % 3 == 0 ? PALE : GOLD, 0.4f * k);
        }
    }

    /** The great cross of light over them, its print on the ground, the wave. */
    private static void end(CrossSceneView.Scene s, float time) {
        float t = time - CrossScene.FINAL - 3;
        if (t < 0 || t > 42) return;
        Vector3f face = new Vector3f(0, 0.05f, (float) -CrossScene.FACE);
        float in = Mth.clamp(t / 1.5f, 0, 1), fade = Mth.clamp((30 - t) / 22f, 0, 1), thin = 0.35f + 0.65f * fade;
        if (fade > 0) {
            // turned to the camera, standing straight
            Vector3f side = new Vector3f(RIGHT.x, 0, RIGHT.z).normalize();
            for (int layer = 0; layer < 4; layer++) {
                float w = new float[] {0.14f, 0.32f, 0.62f, 1.25f}[layer] * thin, a = new float[] {0.95f, 0.5f, 0.26f, 0.12f}[layer] * fade * in;
                int rgb = layer == 0 ? 0xFFFFFF : layer == 1 ? PALE : GOLD;
                bar(face, side, 0, 0, 0, 5.4f + w, w, rgb, a, 0.85f);
                if (layer < 2) bar(face, side, 0, 0, 5.4f, 60, w * 0.5f, rgb, a * 0.5f, 0.1f); // from the sky
                float arm = 1.75f * Mth.clamp((t - 0.5f) / 2.5f, 0, 1), high = 3.6f;
                beamAcross(face, side, high, arm + w * 0.5f, w, rgb, a);
            }
            glow(new Vector3f(0, 0.4f, face.z), 2.2f * thin, PALE, 0.75f * fade);
        }
        // the print
        float print = in * Mth.clamp((42 - t) / 24f, 0, 1);
        for (int layer = 0; layer < 2; layer++) {
            float w = layer == 0 ? 0.13f : 0.4f, a = (layer == 0 ? 0.9f : 0.35f) * print;
            int rgb = layer == 0 ? PALE : GOLD;
            flat(-w, w, face.z - 1.5f, face.z + 2.6f, w, rgb, a);
            flat(-1.35f, 1.35f, face.z - 0.2f - w, face.z - 0.2f + w, w, rgb, a);
        }
        for (int i = 0; i < 2; i++) {
            float k = Mth.clamp((t - i * 3) / 13f, 0, 1);
            if (k > 0 && k < 1) ring(new Vector3f(face.x, 0.06f + i * 0.05f, face.z), 8.5f * (1 - (1 - k) * (1 - k)), 1.3f * (1 - k) + 0.2f, i == 0 ? PALE : GOLD, 0.8f * (1 - k), true);
        }
    }

    /** A standing bar with soft edges. */
    private static void bar(Vector3f at, Vector3f side, float x, float unused, float y0, float y1, float w, int rgb, float a, float top) {
        Vector3f l0 = shift(at, side, x - w, y0), m0 = shift(at, side, x, y0), r0 = shift(at, side, x + w, y0), l1 = shift(at, side, x - w, y1), m1 = shift(at, side, x, y1), r1 = shift(at, side, x + w, y1);
        quad(l0, m0, m1, l1, rgb, 0, a, a * top, 0);
        quad(m0, r0, r1, m1, rgb, a, 0, 0, a * top);
    }

    private static void beamAcross(Vector3f at, Vector3f side, float y, float arm, float w, int rgb, float a) {
        for (int s = -1; s <= 1; s += 2) for (int v = -1; v <= 1; v += 2)
            quad(shift(at, side, 0, y), shift(at, side, s * arm, y), shift(at, side, s * arm * 0.96f, y + v * w), shift(at, side, 0, y + v * w), rgb, a, a * 0.8f, 0, 0);
    }

    private static Vector3f shift(Vector3f at, Vector3f side, float x, float y) {
        return new Vector3f(at.x + side.x * x, at.y + y, at.z + side.z * x);
    }

    private static void flat(float x0, float x1, float z0, float z1, float soft, int rgb, float a) {
        float y = 0.03f;
        boolean wide = x1 - x0 > z1 - z0;
        float mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        if (wide) {
            quad(new Vector3f(x0, y, z0), new Vector3f(x1, y, z0), new Vector3f(x1 - soft, y, mz), new Vector3f(x0 + soft, y, mz), rgb, 0, 0, a, a);
            quad(new Vector3f(x0, y, z1), new Vector3f(x1, y, z1), new Vector3f(x1 - soft, y, mz), new Vector3f(x0 + soft, y, mz), rgb, 0, 0, a, a);
        } else {
            quad(new Vector3f(x0, y, z0), new Vector3f(x0, y, z1), new Vector3f(mx, y, z1 - soft), new Vector3f(mx, y, z0 + soft), rgb, 0, 0, a, a);
            quad(new Vector3f(x1, y, z0), new Vector3f(x1, y, z1), new Vector3f(mx, y, z1 - soft), new Vector3f(mx, y, z0 + soft), rgb, 0, 0, a, a);
        }
    }

    private CrossSceneFx() {}
}
