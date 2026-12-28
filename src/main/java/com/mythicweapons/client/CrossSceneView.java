package com.mythicweapons.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mythicweapons.CrossScene;
import com.mythicweapons.network.CrossScenePacket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;

/**
 * The Golden Cross's scene (CrossScene) on this client. Everyone near sees the two move (CrossSceneRig, CrossSceneRenderer, CrossSceneFx); the two
 * themselves watch it as a film: cuts, close-ups, a camera that shakes, darkness around, no hands on the keys.
 */
public final class CrossSceneView {
    static final class Scene {
        final int attacker, victim;
        final Vec3 at;
        final float yaw;
        int t;
        RemotePlayer dummy;

        Scene(CrossScenePacket p, int victim) {
            this.attacker = p.attacker();
            this.victim = victim;
            this.at = p.at();
            this.yaw = p.yaw();
        }

        private float rigTime = -1;
        private CrossSceneRig[] rigs;

        /** The inquisitor's and the vessel's bodies at that time. */
        CrossSceneRig[] rigs(float time) {
            if (rigs == null || rigTime != time) {
                rigs = CrossSceneRig.both(time);
                rigTime = time;
            }
            return rigs;
        }

        /** From the bodies' space (right, up, back) into the world. */
        Vec3 world(org.joml.Vector3f p) {
            return point(p.x, p.y, -p.z);
        }

        /** A point of the scene: right, up, forward (from where the vessel stood, the way the inquisitor looks). */
        Vec3 point(double right, double up, double forward) {
            double a = Math.toRadians(yaw), sin = Math.sin(a), cos = Math.cos(a);
            return at.add(-cos * right - sin * forward, up, -sin * right + cos * forward);
        }
    }

    private static final int DUMMY_ID = -77120;

    /** What a shot looks at. */
    private enum At { POINT, FACE, INQUISITOR, CROSS, BOTH }

    /** From tick from to to (then a cut): the camera goes from one place to another (right, up, forward) and always looks at at, with an offset; its field of view. */
    private record Shot(int from, int to, float[] a, float[] b, At at, float[] off, float fov, float fov2) {}

    private static Shot shot(int from, int to, float r, float u, float f, float r2, float u2, float f2, At at, float or, float ou, float of, float fov, float fov2) {
        return new Shot(from, to, new float[] {r, u, f}, new float[] {r2, u2, f2}, at, new float[] {or, ou, of}, fov, fov2);
    }

    private static final int EYES_FROM = 138, EYES_TO = CrossScene.FINAL;
    private static final Shot[] SHOTS = {
            shot(0, 13, 2.5f, 1.15f, -1.0f, 1.75f, 1.35f, -0.75f, At.BOTH, 0, 0, 0, 60, 50),                  // the collar
            shot(13, 21, -1.45f, 1.42f, -0.2f, -1.25f, 1.4f, -0.25f, At.FACE, 0, 0, -0.18f, 56, 46),       // from the other side: across the face
            shot(21, 31, 1.7f, 0.6f, -0.1f, 1.85f, 0.5f, 0.05f, At.BOTH, 0, 0, 0, 64, 60),                    // from below: under the jaw
            shot(31, 49, 3.5f, 0.8f, 0.1f, 2.7f, 0.55f, 0.8f, At.BOTH, 0, 0.18f, 0, 70, 60),                      // the fall and the leap
            shot(49, 62, 0.75f, 0.3f, 2.15f, 0.62f, 0.27f, 1.95f, At.INQUISITOR, 0, -0.25f, 0, 62, 54),       // from beside the head
            shot(62, 73, 0.85f, 1.25f, 2.0f, 0.68f, 1.05f, 1.9f, At.FACE, 0, 0.08f, -0.1f, 52, 46),           // from above: the face
            shot(73, 84, -1.6f, 0.45f, 1.35f, -1.35f, 0.4f, 1.3f, At.BOTH, 0, -0.02f, 0.1f, 56, 50),          // the side: faster
            shot(84, 96, 0.34f, 0.32f, 1.95f, 0.26f, 0.3f, 1.8f, At.INQUISITOR, 0, -0.12f, 0, 56, 46),        // their fury
            shot(96, 107, 2.3f, 0.7f, 1.6f, 1.9f, 0.62f, 1.5f, At.BOTH, 0, 0, 0, 56, 54),                     // out of breath
            shot(107, 121, 1.7f, 0.75f, 1.3f, 1.45f, 0.78f, 1.15f, At.BOTH, 0, 0.12f, 0.05f, 56, 46),         // face to face
            shot(121, 130, -1.9f, 0.35f, 1.9f, -1.8f, 0.4f, 1.8f, At.BOTH, 0, -0.05f, 0, 62, 60),             // down again
            shot(130, EYES_FROM, 1.05f, 0.32f, 2.35f, 0.9f, 0.36f, 2.2f, At.CROSS, 0, -0.35f, 0, 66, 60),       // the cross goes up
            shot(EYES_FROM, EYES_TO, 0, 0, 0, 0, 0, 0, At.CROSS, 0, -0.16f, 0, 80, 68),                       // through the vessel's eyes
            shot(EYES_TO, 159, 1.5f, 0.55f, 1.75f, 1.42f, 0.53f, 1.7f, At.FACE, 0, 0.1f, -0.1f, 50, 44),      // the moment
            shot(159, 180, 3.0f, 0.9f, 4.6f, 4.6f, 2.4f, 7.0f, At.POINT, 0, 2.0f, 0.9f, 72, 66),              // the great cross
            shot(180, 211, -3.3f, 1.5f, 1.3f, -3.0f, 1.3f, 0.9f, At.POINT, 0, 0.7f, 0.0f, 56, 50)};         // it is over
    private static final List<Scene> SCENES = new ArrayList<>();
    private static Scene mine;
    private static CameraEntity camera;
    private static CameraType before;
    private static float yaw, pitch;

    /** Never in the world: a place to look from. The eyes at a player's height: the camera glides when that height changes. */
    private static final class CameraEntity extends Entity {
        static final float EYES = 1.62f;

        CameraEntity(ClientLevel level) {
            super(EntityType.MARKER, level);
            noPhysics = true;
        }

        void put(Vec3 at, Vec3 look) {
            Vec3 d = look.subtract(at);
            setPos(at.x, at.y - EYES, at.z);
            xo = xOld = at.x;
            yo = yOld = at.y - EYES;
            zo = zOld = at.z;
            setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
            yRotO = getYRot();
            xRotO = getXRot();
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions size) {
            return EYES;
        }

        @Override
        protected void defineSynchedData() {}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {}
    }

    /** Takes the keys and the mouse while the scene lasts; draws nothing. */
    private static final class Still extends Screen {
        Still() {
            super(Component.empty());
        }

        @Override
        protected void init() {
            var window = minecraft.getWindow();
            InputConstants.grabOrReleaseMouse(window.getWindow(), 212994 /* GLFW_CURSOR_HIDDEN */, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, float partialTick) {}

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    // ---- start, end -------------------------------------------------------------------------------------------------

    public static void on(CrossScenePacket p) {
        Minecraft mc = Minecraft.getInstance();
        for (Scene s : List.copyOf(SCENES)) if (s.attacker == p.attacker()) finish(mc, s);
        if (p.stop() || mc.level == null || mc.player == null) return;
        Scene s = new Scene(p, p.victim() == 0 ? DUMMY_ID : p.victim());
        if (p.victim() == 0) {
            s.dummy = new RemotePlayer(mc.level, new GameProfile(new UUID(0x4d57L, 6), "vessel"));
            s.dummy.setId(DUMMY_ID);
            s.dummy.moveTo(s.at.x, s.at.y, s.at.z, s.yaw + 180, 0);
            mc.level.addPlayer(DUMMY_ID, s.dummy);
        }
        SCENES.add(s);
        if (mc.player.getId() != s.attacker && mc.player.getId() != s.victim) return;
        mine = s;
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        camera = new CameraEntity(mc.level);
        aim(0);
        mc.setCameraEntity(camera);
        mc.setScreen(new Still());
    }

    private static void finish(Minecraft mc, Scene s) {
        SCENES.remove(s);
        if (s.dummy != null && mc.level != null) mc.level.removeEntity(DUMMY_ID, Entity.RemovalReason.DISCARDED);
        if (s == mine) release(mc);
    }

    /** The camera back in the player's eyes. */
    private static void release(Minecraft mc) {
        mine = null;
        if (before != null) mc.options.setCameraType(before);
        before = null;
        if (mc.player != null && mc.getCameraEntity() == camera) mc.setCameraEntity(mc.player);
        camera = null;
        if (mc.screen instanceof Still) mc.setScreen(null);
    }

    public static void clear() {
        SCENES.clear();
        if (mine != null) release(Minecraft.getInstance());
    }

    public static void tick(Minecraft mc) {
        if (SCENES.isEmpty() || mc.isPaused()) return;
        if (mc.level == null) {
            clear();
            return;
        }
        for (Scene s : List.copyOf(SCENES)) if (++s.t > CrossScene.END + 20) finish(mc, s); // the server's word got lost
        for (Scene s : SCENES) {
            if (s.t < CrossScene.END) CrossSceneFx.tick(s, mc.level);
            // red only for a moment: the blows come fast
            if (mc.level.getEntity(s.victim) instanceof net.minecraft.world.entity.LivingEntity e && e.isAlive()) e.hurtTime = Math.min(e.hurtTime, since(s.t, CrossScene.HITS) < 3 || s.t - CrossScene.FINAL >= 0 && s.t - CrossScene.FINAL < 4 ? 10 : 0);
        }
        if (mine == null || mc.player == null) return;
        if (!mc.player.isAlive() || mc.player.level() != camera.level() || mc.getCameraEntity() != camera) { // dead, or somewhere else
            Scene s = mine;
            release(mc);
            if (s.dummy != null) finish(mc, s);
            return;
        }
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        if (mc.screen == null) mc.setScreen(new Still());
    }

    /** The scene this player is in, or null. */
    static Scene of(Entity e) {
        for (Scene s : SCENES) if (s.attacker == e.getId() || s.victim == e.getId()) return s;
        return null;
    }

    static List<Scene> scenes() {
        return SCENES;
    }

    /** Ticks since the latest of these, or a lot. */
    private static float since(float time, int... ticks) {
        float least = 1000;
        for (int t : ticks) if (time >= t) least = Math.min(least, time - t);
        return least;
    }

    /** This client watches that scene and the camera is in the vessel's eyes. */
    static boolean throughTheirEyes(Scene s, float time) {
        return s == mine && time >= EYES_FROM && time < EYES_TO;
    }

    /** How bright the two are at least: more when the cross shines. */
    static int light(float time) {
        if (time > CrossScene.RAISE + 6 && time < CrossScene.FINAL + 30) return 15;
        return 12;
    }

    static boolean watching() {
        return mine != null;
    }

    static float time(Scene s, float partialTick) {
        return s.t + (Minecraft.getInstance().isPaused() ? 0 : partialTick);
    }

    // ---- the camera -------------------------------------------------------------------------------------------------

    private static Shot shot(float time) {
        for (Shot s : SHOTS) if (time < s.to) return s;
        return SHOTS[SHOTS.length - 1];
    }

    private static float along(Shot s, float time) {
        float k = Mth.clamp((time - s.from) / (s.to - s.from), 0, 1);
        return 1 - (1 - k) * (1 - k); // fast, then slower
    }

    /** 1 at the moment of a blow, then quickly less; the last one longer. */
    private static float shake(float time) {
        float most = after(time, CrossScene.FALLEN, 8) * 0.9f;
        most = Math.max(most, after(time, CrossScene.LANDS, 7) * 0.8f);
        most = Math.max(most, after(time, CrossScene.SLAM, 9) * 1.5f);
        for (int hit : CrossScene.HITS) most = Math.max(most, after(time, hit, 6));
        most = Math.max(most, after(time, CrossScene.FINAL + 3, 30) * 3f);
        if (time > CrossScene.RAISE && time < CrossScene.FINAL) most = Math.max(most, (time - CrossScene.RAISE) / 28f * 0.22f);
        return most;
    }

    private static float after(float time, float from, float lasts) {
        if (time < from || time > from + lasts) return 0;
        float k = 1 - (time - from) / lasts;
        return k * k;
    }

    private static void aim(float partialTick) {
        float time = Math.min(time(mine, partialTick), CrossScene.END);
        Shot s = shot(time);
        float k = along(s, time);
        CrossSceneRig[] rigs = mine.rigs(time);
        org.joml.Vector3f to = switch (s.at) {
            case POINT -> new org.joml.Vector3f();
            case FACE -> new org.joml.Vector3f(rigs[1].headAt);
            case INQUISITOR -> new org.joml.Vector3f(rigs[0].headAt);
            case CROSS -> new org.joml.Vector3f(rigs[0].middle);
            case BOTH -> new org.joml.Vector3f(rigs[0].headAt).lerp(rigs[1].headAt, 0.5f).add(0, -0.12f, 0);
        };
        Vec3 look = mine.world(to.add(s.off[0], s.off[1], -s.off[2])), at;
        boolean eyes = throughTheirEyes(mine, time);
        if (eyes) {
            at = mine.world(new org.joml.Vector3f(rigs[1].headAt).add(0, 0.12f, 0));
        } else {
            at = mine.point(Mth.lerp(k, s.a[0], s.b[0]), Mth.lerp(k, s.a[1], s.b[1]), Mth.lerp(k, s.a[2], s.b[2]));
            // a hand holds this camera
            at = at.add(Mth.sin(time * 0.21f) * 0.018, Mth.sin(time * 0.27f + 1) * 0.015, Mth.sin(time * 0.17f + 2) * 0.018);
            // a wall in the way: closer
            HitResult wall = camera.level().clip(new ClipContext(look, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
            if (wall.getType() != HitResult.Type.MISS) at = wall.getLocation().add(look.subtract(at).normalize().scale(0.25));
        }
        float shake = shake(time) * (eyes ? 0.02f : 0.055f);
        at = at.add(Mth.sin(time * 5.1f) * shake, Mth.sin(time * 6.7f + 1) * shake, Mth.sin(time * 5.9f + 2) * shake);
        camera.put(at, look);
    }

    /** Before each frame. */
    public static void frame(Minecraft mc, float partialTick) {
        if (mine != null && mc.level != null) aim(partialTick);
    }

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (mine == null) return;
        float time = time(mine, (float) event.getPartialTick());
        float roll = Mth.sin(time * 4.3f) * shake(time) * 2.4f + Mth.sin(time * 0.13f) * 0.9f;
        if (throughTheirEyes(mine, time)) roll += Mth.sin(time * 0.16f) * 7;
        event.setRoll(roll);
    }

    public static void fov(ViewportEvent.ComputeFov event) {
        if (mine == null) return;
        float time = time(mine, (float) event.getPartialTick());
        Shot s = shot(time);
        // each blow pulls the camera in for a moment
        event.setFOV(Mth.lerp(along(s, time), s.fov, s.fov2) - Math.min(1, shake(time)) * 3.5f);
    }

    // ---- the dark around them ---------------------------------------------------------------------------------------

    private static float dark(float partialTick) {
        if (mine == null) return 0;
        float time = time(mine, partialTick);
        if (time >= CrossScene.FINAL) return Mth.clamp(1 - (time - CrossScene.FINAL - 16) / 26f, 0, 1) * 0.85f;
        float first = Mth.clamp((time - 40) / 20f, 0, 1) * 0.5f;
        return Math.max(first, Mth.clamp((time - CrossScene.RAISE) / 9f, 0, 1));
    }

    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        float light = 1 - dark((float) event.getPartialTick());
        if (light >= 1) return;
        event.setRed(event.getRed() * light);
        event.setGreen(event.getGreen() * light);
        event.setBlue(event.getBlue() * light);
    }

    public static void fog(ViewportEvent.RenderFog event) {
        float d = dark((float) event.getPartialTick());
        if (d <= 0) return;
        event.setNearPlaneDistance(Mth.lerp(d, event.getNearPlaneDistance(), 1.5f));
        event.setFarPlaneDistance(Mth.lerp(Mth.sqrt(d), event.getFarPlaneDistance(), mineTime(event) >= CrossScene.FINAL ? 16 : 6.5f));
        event.setCanceled(true);
    }

    private static float mineTime(ViewportEvent event) {
        return mine == null ? 0 : time(mine, (float) event.getPartialTick());
    }

    /** Lines of speed, the picture turned inside out at the hardest blows, eyelids, light, the film's black bars. */
    public static void render(GuiGraphics g, float partialTick, int width, int height) {
        if (mine == null) return;
        float time = time(mine, partialTick);
        negative(g, width, height, time);
        // the corners darker
        int corner = (int) (Mth.clamp(time / 20f, 0, 1) * 120) << 24;
        g.fillGradient(0, 0, width, height / 3, corner, 0);
        g.fillGradient(0, height * 2 / 3, width, height, 0, corner);
        float lines = 0;
        for (int hit : CrossScene.HITS) lines = Math.max(lines, after(time, hit, 5) * 0.55f);
        lines = Math.max(lines, after(time, CrossScene.FINAL + 3, 14));
        if (time > CrossScene.FINAL - 3 && time < CrossScene.FINAL) lines = 0.8f;
        if (lines > 0.02f) speed(g, width, height, (int) (time * 1.2f), lines);
        if (throughTheirEyes(mine, time)) lids(g, width, height, time);
        float white = after(time, CrossScene.FINAL + 3, 20);
        if (time < 30) white = Math.max(white, Math.max(after(time, CrossScene.STANDING[0], 4), after(time, CrossScene.STANDING[1], 4)) * 0.3f);
        if (white > 0.01f) g.fill(0, 0, width, height, (int) (white * 255) << 24 | 0xFFFBEA);
        float in = Mth.clamp(Math.min(time / 6f, (CrossScene.END - time) / 8f), 0, 1);
        int bar = Math.round(height * 0.11f * in);
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
    }

    /** A hard frame at the heaviest moments: the picture turned inside out, or only its light. Three times in all, not to flicker. */
    private static void negative(GuiGraphics g, int width, int height, float time) {
        float last = time - CrossScene.FINAL;
        boolean inside = last >= 0 && last < 1.6f || time >= CrossScene.STANDING[1] && time < CrossScene.STANDING[1] + 1.4f || time >= CrossScene.SLAM && time < CrossScene.SLAM + 1.4f;
        if (!inside && !(last >= 1.6f && last < 3)) return;
        g.flush();
        RenderSystem.enableBlend();
        if (inside) blend(g, width, height, 255, GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ZERO);
        // darker, then twice twice as bright: hard edges
        RenderSystem.blendEquation(org.lwjgl.opengl.GL14.GL_FUNC_REVERSE_SUBTRACT);
        blend(g, width, height, inside ? 90 : 40, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.blendEquation(org.lwjgl.opengl.GL14.GL_FUNC_ADD);
        for (int i = 0; i < 2; i++) blend(g, width, height, 255, GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.SRC_COLOR);
        RenderSystem.defaultBlendFunc();
    }

    private static void blend(GuiGraphics g, int width, int height, int grey, GlStateManager.SourceFactor from, GlStateManager.DestFactor to) {
        RenderSystem.blendFunc(from, to);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        var tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        var out = tess.getBuilder();
        var mat = g.pose().last().pose();
        out.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        out.vertex(mat, 0, height, 0).color(grey, grey, grey, 255).endVertex();
        out.vertex(mat, width, height, 0).color(grey, grey, grey, 255).endVertex();
        out.vertex(mat, width, 0, 0).color(grey, grey, grey, 255).endVertex();
        out.vertex(mat, 0, 0, 0).color(grey, grey, grey, 255).endVertex();
        tess.end();
    }

    /** Sharp triangles from the edges to the middle. */
    private static void speed(GuiGraphics g, int width, int height, int frame, float alpha) {
        java.util.Random rnd = new java.util.Random(frame * 977L);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        var tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        var out = tess.getBuilder();
        var mat = g.pose().last().pose();
        out.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        float cx = width / 2f, cy = height / 2f, far = (float) Math.hypot(cx, cy);
        for (int i = 0; i < 44; i++) {
            float a = (i + rnd.nextFloat()) * Mth.TWO_PI / 44, near = far * (0.52f + rnd.nextFloat() * 0.35f), half = far * (0.004f + rnd.nextFloat() * 0.012f), c = Mth.cos(a), s = Mth.sin(a);
            int al = (int) (alpha * (110 + rnd.nextInt(120)));
            out.vertex(mat, cx + c * near, cy + s * near, 0).color(255, 250, 235, 0).endVertex();
            out.vertex(mat, cx + c * far * 1.05f - s * half, cy + s * far * 1.05f + c * half, 0).color(255, 250, 235, al).endVertex();
            out.vertex(mat, cx + c * far * 1.05f + s * half, cy + s * far * 1.05f - c * half, 0).color(255, 250, 235, al).endVertex();
        }
        tess.end();
        RenderSystem.enableCull();
    }

    /** The vessel can hardly keep their eyes open: {tick, how open}. */
    private static final float[][] LIDS = {{138, 0}, {141, 0.35f}, {143, 0.12f}, {146, 0.75f}, {150, 0.85f}, {152, 0.4f}, {154, 1}, {156, 1}};

    private static void lids(GuiGraphics g, int width, int height, float time) {
        float open = 1;
        for (int i = 1; i < LIDS.length; i++) {
            if (time >= LIDS[i][0]) continue;
            float k = Mth.clamp((time - LIDS[i - 1][0]) / (LIDS[i][0] - LIDS[i - 1][0]), 0, 1);
            open = Mth.lerp(k * k * (3 - 2 * k), LIDS[i - 1][1], LIDS[i][1]);
            break;
        }
        // red at the edge of the sight
        int red = 90 << 24 | 0x5A0008;
        g.fillGradient(0, 0, width, height / 2, red, 0x5A0008);
        g.fillGradient(0, height / 2, width, height, 0x5A0008, red);
        if (open > 0.99f) return;
        int step = 4;
        for (int x = 0; x < width; x += step) {
            float u = (x + step / 2f) / width * 2 - 1;
            int gap = Math.round(height * open * (0.62f - 0.3f * u * u) / step) * step, top = height / 2 - gap, bottom = height / 2 + gap, x1 = Math.min(width, x + step);
            if (top > 0) g.fill(x, 0, x1, top, 0xFF000000);
            if (bottom < height) g.fill(x, bottom, x1, height, 0xFF000000);
            for (int i = 0; i < 4 && gap > i * step; i++) {
                int a = (int) ((0.7f - i * 0.17f) * 255) << 24;
                g.fill(x, top + i * step, x1, top + (i + 1) * step, a);
                g.fill(x, bottom - (i + 1) * step, x1, bottom - i * step, a);
            }
        }
    }

    private CrossSceneView() {}
}
