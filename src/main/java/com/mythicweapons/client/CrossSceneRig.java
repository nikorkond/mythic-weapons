package com.mythicweapons.client;

import com.mythicweapons.CrossScene;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How the two bodies of the Golden Cross's scene (CrossScene) move: key poses, with elbows, knees and a waist, which
 * vanilla players do not have. A key says where the hips, hands and feet are; the arms and legs in between are worked out
 * (two-bone IK), so that a hand really holds the collar and a foot really stays on the ground.
 * Space of the scene, in blocks: x right, y up, z BACK (seen by the inquisitor), the origin where the vessel stands; the
 * keys are written as right, up, forward. Angles are in degrees: lean forward +, yaw to one's right +.
 */
final class CrossSceneRig {
    static final float PX = 0.9375f / 16;
    /** The bones; the order of the parts in CrossSceneRenderer.Body. */
    static final int HEAD = 0, CHEST = 1, PELVIS = 2, ARM_R = 3, FORE_R = 4, ARM_L = 5, FORE_L = 6, LEG_R = 7, SHIN_R = 8, LEG_L = 9, SHIN_L = 10, WAIST = 11, ELBOW_R = 12, ELBOW_L = 13, KNEE_R = 14, KNEE_L = 15, BONES = 16;

    private static final int HIPS = 0, HIP_TURN = 3, CHEST_TURN = 6, HEAD_TURN = 9, LIMBS = 12, DIR = 36, N = 39; // each limb: target, pole
    /** Where a hand or foot goes: a place in the scene; from its own shoulder or hip; the other's collar; the cross, under the right hand. */
    private static final int ABS = 0, REL = 1, COLLAR = 2, CROSS = 3;
    private static final int R = 0, L = 1, FR = 2, FL = 3;

    final Matrix4f[] bones = new Matrix4f[BONES];
    final Matrix4f cross = new Matrix4f();
    final Vector3f face = new Vector3f(), headAt = new Vector3f(), headUp = new Vector3f(), collar = new Vector3f(), heart = new Vector3f(), grip = new Vector3f(), gripL = new Vector3f(), tip = new Vector3f(), middle = new Vector3f();

    // ---- keys -------------------------------------------------------------------------------------------------------

    enum Ease { SMOOTH, IN, OUT, LINEAR }

    private static final class Key {
        float t;
        Ease ease;
        float[] v = new float[N];
        int[] mode = {REL, REL, ABS, ABS};
    }

    /** Keys one after another; what a key does not say stays as in the one before. */
    /** (Also for the lesser gods: GodPoses.) */
    static final class Track {
        final List<Key> keys = new ArrayList<>();
        Key k;

        Track at(double t, Ease ease) {
            Key n = new Key();
            n.t = (float) t;
            n.ease = ease;
            if (k != null) {
                n.v = k.v.clone();
                n.mode = k.mode.clone();
            }
            keys.add(k = n);
            return this;
        }

        private Track put(int from, double... values) {
            for (int i = 0; i < values.length; i++) k.v[from + i] = (float) values[i];
            return this;
        }

        Track hips(double r, double u, double f) { return put(HIPS, r, u, f); }

        Track turn(double lean, double yaw, double roll) { return put(HIP_TURN, lean, yaw, roll); }

        Track chest(double lean, double yaw, double roll) { return put(CHEST_TURN, lean, yaw, roll); }

        Track head(double lean, double yaw, double roll) { return put(HEAD_TURN, lean, yaw, roll); }

        private Track limb(int limb, int mode, double r, double u, double f) {
            k.mode[limb] = mode;
            return put(LIMBS + limb * 6, r, u, f);
        }

        /** Which way the elbow or knee points; limb: right hand, left hand, right foot, left foot. */
        Track pole(int limb, double r, double u, double f) { return put(LIMBS + limb * 6 + 3, r, u, f); }

        Track right(double r, double u, double f) { return limb(R, ABS, r, u, f).pole(R, 0.7, -0.5, -0.5); }

        Track left(double r, double u, double f) { return limb(L, ABS, r, u, f).pole(L, -0.7, -0.5, -0.5); }

        Track rightHangs(double r, double u, double f) { return limb(R, REL, r, u, f).pole(R, 0.35, -0.1, -1); }

        Track leftHangs(double r, double u, double f) { return limb(L, REL, r, u, f).pole(L, -0.35, -0.1, -1); }

        Track leftGrabs() { return limb(L, COLLAR, 0, 0, 0).pole(L, -1, -0.35, -0.1); }

        Track leftOnCross() { return limb(L, CROSS, 0, 0, 0).pole(L, -1, 0.1, 0.1).pole(R, 1, 0.1, 0.1); }

        Track feet(double rr, double ru, double rf, double lr, double lu, double lf) { return limb(FR, ABS, rr, ru, rf).limb(FL, ABS, lr, lu, lf); }

        Track feetHang(double rr, double ru, double rf, double lr, double lu, double lf) {
            return limb(FR, REL, rr, ru, rf).limb(FL, REL, lr, lu, lf).pole(FR, 0.1, 0, 1).pole(FL, -0.1, 0, 1);
        }

        Track knees(double r, double u, double f) { return pole(FR, r, u, f).pole(FL, -r, u, f); }

        Track dir(double r, double u, double f) { return put(DIR, r, u, f); }
    }

    private static final Track INQUISITOR = inquisitor(), VESSEL = vessel();

    private static Track inquisitor() {
        Track a = new Track();
        a.at(0, Ease.LINEAR).hips(0, 0.69, -1.1).feet(0.13, 0, -1.1, -0.13, 0, -1.1).knees(0.1, 0, 1).rightHangs(0.08, -0.4, 0.2).leftHangs(-0.05, -0.5, 0.03).dir(0.1, 0.8, 0.6);
        // a step, the collar, a pull
        a.at(5, Ease.OUT).hips(0, 0.6, -0.72).turn(16, -8, 0).head(-10, 0, 0).feet(0.17, 0, -1.05, -0.15, 0, -0.45).leftGrabs().rightHangs(0.25, -0.35, -0.12).dir(0.3, 0.8, -0.5);
        a.at(9, Ease.OUT).hips(0, 0.64, -0.86).turn(3, 6, 0).head(4, -6, 0);
        a.at(14, Ease.SMOOTH).turn(-4, 14, 0).chest(-4, 30, 0).head(4, -40, 0).right(0.72, 1.5, -1.0).dir(0.6, 0.75, -0.3);
        // across the face
        a.at(17, Ease.IN).hips(0.02, 0.62, -0.78).turn(10, -8, 0).chest(6, -26, 0).head(-6, 26, 0).right(0.5, 1.48, -0.5).dir(-0.35, 0.25, 0.9);
        a.at(19, Ease.LINEAR).right(0.42, 1.48, -0.48).dir(-0.5, 0.22, 0.84);
        a.at(20.5, Ease.OUT).chest(8, -38, 0).right(0.02, 1.42, -0.62).dir(-0.93, 0.12, 0.35);
        // from below, under the jaw
        a.at(23.5, Ease.SMOOTH).hips(0, 0.5, -0.82).turn(26, 10, 0).chest(10, 24, 0).head(-30, -20, 0).right(0.42, 0.72, -0.75).dir(0.35, -0.5, -0.8);
        a.at(26, Ease.IN).hips(0, 0.7, -0.62).turn(-2, 0, 0).chest(-6, -6, 0).head(-6, 4, 0).right(0.1, 1.3, -0.45).dir(0, 0.75, 0.6).leftHangs(-0.25, -0.38, -0.2);
        a.at(28, Ease.LINEAR).right(0.12, 1.36, -0.43).dir(0, 0.8, 0.5);
        a.at(31, Ease.OUT).hips(0, 0.71, -0.58).turn(-10, 0, 0).chest(-12, 16, 0).head(-14, 0, 0).right(0.38, 1.82, -0.5).dir(0.1, 0.9, -0.4);
        // after them, through the air
        a.at(35, Ease.SMOOTH).hips(0, 0.42, -0.74).turn(34, 0, 0).chest(8, 0, 0).head(-34, 0, 0).rightHangs(0.22, -0.32, -0.3).leftHangs(-0.22, -0.3, -0.32).dir(0.3, 0.1, -0.9);
        a.at(40, Ease.OUT).hips(0, 1.0, 0.08).turn(4, 0, 0).chest(-14, 20, 0).head(20, -14, 0).feetHang(0.06, -0.34, -0.22, -0.06, -0.42, -0.3).right(0.42, 1.95, -0.1).dir(0.1, 0.8, -0.6).leftHangs(-0.42, -0.1, 0.2);
        a.at(44, Ease.IN).hips(0, 0.36, 0.52).turn(36, 0, 0).chest(14, 0, 0).head(-20, 0, 0).feet(0.3, 0.08, 0.2, -0.3, 0.08, 0.2).knees(0.45, -0.25, 1).right(0.42, 0.75, 0.85).dir(0.3, 0.6, 0.7).leftGrabs();
        a.at(47, Ease.OUT).hips(0, 0.33, 0.52).turn(40, 0, 0);
        // two heavy ones
        windRight(a, 53, 1.52);
        strike(a, 57, false, true);
        windLeft(a, 63.5, 1.42);
        strike(a, 67, true, true);
        // and now faster and faster
        boolean back = false;
        for (int i = 2; i < CrossScene.BLOWS.length; i++, back = !back) {
            int hit = CrossScene.BLOWS[i], before = CrossScene.BLOWS[i - 1];
            double up = before + (hit - before) * 0.58;
            if (back) windLeft(a, up, 1.1);
            else windRight(a, up, 1.18);
            strike(a, hit, back, i == CrossScene.BLOWS.length - 1);
        }
        // out of breath; the collar, face to face
        a.at(105, Ease.OUT).hips(0, 0.38, 0.54).turn(28, 0, 0).chest(12, 0, 0).head(-6, 0, 0).right(0.36, 0.5, 0.95).dir(0.3, -0.3, 0.8).leftGrabs();
        a.at(108, Ease.SMOOTH).chest(16, 0, 0);
        a.at(114, Ease.SMOOTH).hips(0, 0.4, 0.44).turn(0, 0, 0).chest(4, 10, 0).head(14, -8, 0).right(0.55, 0.7, 0.02).dir(0.25, 0.75, -0.65);
        a.at(118, Ease.LINEAR).chest(6, 10, 0).head(18, -8, 0);
        a.at(CrossScene.SLAM, Ease.IN).hips(0, 0.36, 0.56).turn(40, 0, 0).chest(14, -10, 0).head(-14, 0, 0).right(0.42, 0.85, 0.75).dir(0.3, 0.8, -0.2);
        a.at(125, Ease.OUT).turn(38, 0, 0);
        // both hands, high
        a.at(137, Ease.SMOOTH).hips(0, 0.44, 0.5).turn(-2, 0, 0).chest(-4, 0, 0).head(24, 0, 0).right(0.02, 1.4, 0.8).leftOnCross().dir(0, 0.95, 0.32);
        a.at(150, Ease.SMOOTH).hips(0, 0.5, 0.46).turn(-6, 0, 0).chest(-8, 0, 0).head(30, 0, 0).right(0.02, 1.5, 0.72).dir(0, 0.8, 0.6);
        a.at(CrossScene.FINAL - 3, Ease.SMOOTH).chest(-14, 0, 0).right(0.02, 1.54, 0.56).dir(0, 0.96, -0.2);
        a.at(CrossScene.FINAL, Ease.IN).hips(0, 0.4, 0.62).turn(40, 0, 0).chest(20, 0, 0).head(-18, 0, 0).right(0.02, 0.64, 1.1).dir(0, -0.8, 0.6);
        a.at(CrossScene.FINAL + 4, Ease.LINEAR).right(0.02, 0.58, 1.12);
        // empty hands, light; up and away
        a.at(CrossScene.FINAL + 13, Ease.OUT).hips(0, 0.36, 0.54).turn(26, 0, 0).chest(16, 0, 0).head(6, 0, 0).right(0.3, 0.42, 0.85).left(-0.3, 0.42, 0.85).dir(0, 0, 1);
        a.at(180, Ease.SMOOTH).turn(18, 0, 0).chest(10, 0, 0).head(-4, 0, 0);
        a.at(188, Ease.SMOOTH).hips(0.05, 0.56, 0.12).turn(24, 0, 0).chest(6, 0, 0).head(4, 0, 0).feet(0.34, 0.02, 0.3, -0.32, 0, -0.2).knees(0.3, 0, 1).rightHangs(0.06, -0.47, 0.12).leftHangs(-0.06, -0.47, 0.12);
        a.at(194, Ease.SMOOTH).hips(0, 0.66, -0.4).turn(10, 0, 0).chest(2, 0, 0).head(10, 0, 0).feet(0.16, 0.06, -0.35, -0.16, 0, -0.62).knees(0.1, 0, 1);
        a.at(200, Ease.SMOOTH).hips(0, 0.68, -0.95).turn(4, 0, 0).head(12, 0, 0).feet(0.14, 0, -1.08, -0.14, 0, -0.75).rightHangs(0.05, -0.5, 0.03).leftHangs(-0.05, -0.5, 0.03);
        a.at(CrossScene.END, Ease.SMOOTH).hips(0, 0.69, -1.1).turn(0, 0, 0).chest(0, 0, 0).head(8, 0, 0).feet(0.13, 0, -1.1, -0.13, 0, -1.1);
        return a;
    }

    private static void windRight(Track a, double t, double high) {
        a.at(t, Ease.OUT).hips(0, 0.44, 0.48).turn(high > 1.4 ? 2 : 14, 6, 0).chest(high > 1.4 ? -10 : 2, 32, 0).head(14, -30, 0).right(high > 1.4 ? 0.62 : 0.55, high, 0.5).dir(0.35, 0.85, -0.45);
        if (high > 1.4) a.left(-0.34, 0.55, 0.85);
    }

    private static void windLeft(Track a, double t, double high) {
        a.at(t, Ease.OUT).hips(0, 0.44, 0.48).turn(high > 1.4 ? 4 : 16, -6, 0).chest(high > 1.4 ? -6 : 4, -40, 0).head(14, 34, 0).right(-0.16, high, 0.66).dir(-0.6, 0.75, -0.3).leftGrabs();
    }

    /** The end of the cross meets the face (0, 0.37, 1.28); then the weight goes after it. */
    private static void strike(Track a, double t, boolean back, boolean heavy) {
        double side = back ? -1 : 1;
        a.at(t, Ease.IN).hips(0, 0.36, 0.58).turn(heavy ? 42 : 36, 0, 0).chest(heavy ? 18 : 14, -14 * side, 0).head(-16, 12 * side, 0)
                .right(0.1 * side + 0.03, 0.62, 1.1).dir(-0.3 * side, -0.72, 0.62).leftGrabs();
        a.at(t + (heavy ? 3 : 1), Ease.LINEAR).right(0.05 * side + 0.03, 0.57, 1.11).dir(-0.42 * side, -0.72, 0.55);
    }

    private static Track vessel() {
        Track v = new Track();
        v.at(0, Ease.LINEAR).hips(0, 0.69, 0).feet(-0.13, 0, 0, 0.13, 0, 0).knees(0, 0, -1).rightHangs(0.05, -0.5, 0.03).leftHangs(-0.05, -0.5, 0.03);
        v.at(5, Ease.LINEAR);
        v.at(9, Ease.OUT).hips(0, 0.66, -0.12).turn(18, 0, 0).head(-22, 0, 0).feet(-0.15, 0, -0.1, 0.13, 0.03, 0.12);
        holdsWrist(v);
        v.at(13, Ease.SMOOTH).turn(14, 6, 0).head(-14, -10, 0);
        v.at(17, Ease.SMOOTH).turn(16, 0, 0).head(-16, 0, 0);
        v.at(18.5, Ease.OUT).hips(0, 0.65, -0.08).turn(10, 14, 0).chest(4, 22, 6).head(4, 58, 12).rightHangs(0.3, -0.35, 0.15).leftHangs(-0.25, -0.4, 0.2);
        v.at(23, Ease.SMOOTH).turn(16, 8, 0).chest(8, 10, 0).head(20, 20, 6).rightHangs(0.1, -0.48, 0.12).leftHangs(-0.1, -0.48, 0.12);
        v.at(26, Ease.LINEAR);
        v.at(28, Ease.OUT).hips(0, 0.74, 0.02).turn(-8, 0, 0).chest(-14, 0, 0).head(-62, 0, 0).feet(-0.13, 0.02, -0.08, 0.13, 0.1, -0.05);
        // off the ground
        v.at(33, Ease.OUT).hips(0, 1.2, 0.62).turn(-62, 0, 8).chest(-16, 0, 0).head(-20, 0, 0).rightHangs(0.35, 0.05, 0.36).leftHangs(-0.32, 0.12, 0.38).feetHang(0.1, -0.55, 0.32, -0.08, -0.5, 0.42);
        v.at(CrossScene.FALLEN, Ease.IN).hips(0, 0.15, 0.5).turn(-92, 0, 0).chest(8, 0, 0).head(-6, 0, 0).rightHangs(0.42, 0.1, 0.26).leftHangs(-0.42, 0.1, 0.26).feetHang(0.12, -0.6, 0.3, -0.1, -0.56, 0.38);
        v.at(41, Ease.OUT).hips(0, 0.27, 0.44).turn(-88, 0, 0).chest(14, 0, 0).head(16, 0, 0);
        v.at(44, Ease.IN);
        lies(v);
        v.at(45.5, Ease.OUT).chest(26, 0, 0).head(20, 0, 0).feet(-0.2, 0.32, -0.25, 0.2, 0.28, -0.25).right(-0.5, 0.5, 0.9).left(0.5, 0.5, 0.9); // under the knees
        v.at(49, Ease.SMOOTH);
        lies(v);
        v.at(54, Ease.SMOOTH).right(-0.22, 0.58, 1.0).left(0.2, 0.62, 1.02).head(2, -8, 0); // the hands before the face
        v.at(57, Ease.LINEAR);
        hit(v, 57, 1, true);
        v.at(64, Ease.SMOOTH).right(-0.3, 0.5, 1.05).left(0.3, 0.4, 1.0).head(-4, 10, 0);
        v.at(67, Ease.LINEAR);
        hit(v, 67, -1, true);
        int side = 1;
        for (int i = 2; i < CrossScene.BLOWS.length; i++, side = -side) {
            v.at(CrossScene.BLOWS[i], Ease.LINEAR);
            hit(v, CrossScene.BLOWS[i], side, i == CrossScene.BLOWS.length - 1);
        }
        v.at(106, Ease.SMOOTH);
        lies(v);
        v.head(-10, -24, 0);
        // up by the collar
        v.at(109, Ease.LINEAR);
        v.at(115, Ease.SMOOTH).turn(-80, 0, 0).chest(56, 0, 0).head(-46, -10, 8).rightHangs(0.1, -0.44, 0.22).leftHangs(-0.1, -0.44, 0.22);
        v.at(118, Ease.LINEAR).chest(58, 0, 0).head(-38, 4, -4);
        v.at(CrossScene.SLAM, Ease.IN);
        lies(v);
        v.at(123.5, Ease.OUT).chest(30, 0, 0).head(22, 10, 0).feet(-0.18, 0.26, -0.28, 0.18, 0.2, -0.28).right(-0.55, 0.4, 0.95).left(0.55, 0.4, 0.95);
        v.at(128, Ease.IN);
        lies(v);
        // a hand reaches up to the light, and gives up
        v.at(131, Ease.LINEAR);
        v.at(141, Ease.SMOOTH).head(8, 0, 0).right(-0.26, 0.72, 0.86);
        v.at(147, Ease.SMOOTH).right(-0.24, 0.76, 0.84).head(4, 4, 0);
        v.at(152, Ease.IN).right(-0.55, 0.06, 1.0).head(-2, 8, 0);
        v.at(CrossScene.FINAL, Ease.LINEAR);
        v.at(CrossScene.FINAL + 1.5, Ease.OUT).hips(0, 0.1, 0.35).turn(-84, 0, 0).chest(34, 0, 0).head(20, 0, 0).feet(-0.26, 0.5, -0.12, 0.26, 0.46, -0.12).right(-0.5, 0.55, 0.85).left(0.5, 0.55, 0.85);
        v.at(CrossScene.FINAL + 4, Ease.LINEAR);
        v.at(CrossScene.FINAL + 10, Ease.IN);
        lies(v);
        v.head(-8, 34, 0);
        v.at(191, Ease.LINEAR);
        // slowly back on their feet
        v.at(197, Ease.SMOOTH).hips(0, 0.14, 0.3).turn(-24, 0, 0).chest(16, 0, 0).head(24, 0, 0).feet(-0.16, 0.02, -0.18, 0.16, 0.02, -0.26).knees(0, 1, -0.3).right(-0.34, 0.06, 0.6).left(0.34, 0.06, 0.6);
        v.at(203, Ease.SMOOTH).hips(0, 0.42, 0.12).turn(26, 0, 0).chest(10, 0, 0).head(10, 0, 0).feet(-0.14, 0, -0.16, 0.14, 0.02, 0.35).knees(0, 0.1, -1).right(-0.22, 0.52, -0.12).leftHangs(-0.08, -0.48, 0.1);
        v.at(CrossScene.END, Ease.SMOOTH).hips(0, 0.69, 0).turn(0, 0, 0).chest(0, 0, 0).head(6, 0, 0).feet(-0.13, 0, 0, 0.13, 0, 0).rightHangs(0.05, -0.5, 0.03).leftHangs(-0.05, -0.5, 0.03);
        return v;
    }

    private static void holdsWrist(Track v) {
        v.right(-0.2, 1.22, -0.42).left(0.02, 1.2, -0.46);
        v.pole(R, -0.8, -0.8, 0).pole(L, 0.8, -0.8, 0);
    }

    /** On the back, arms out. */
    private static void lies(Track v) {
        v.hips(0, 0.13, 0.35).turn(-90, 0, 0).chest(12, 0, 0).head(-10, 0, 0).feet(-0.16, 0.1, -0.34, 0.16, 0.1, -0.34).knees(0, 1, 0)
                .right(-0.62, 0.06, 0.98).left(0.62, 0.06, 0.98);
        v.pole(R, -0.3, 0.6, -0.6).pole(L, 0.3, 0.6, -0.6);
    }

    private static void hit(Track v, double t, int side, boolean heavy) {
        float k = heavy ? 1 : 0.7f;
        v.at(t + 1.2, Ease.OUT).chest(12 + 10 * k, 8 * side, 0).head(-14, 58 * side * k, 10 * side).feet(-0.18, 0.1 + 0.2 * k, -0.3, 0.18, 0.1 + 0.14 * k, -0.3)
                .right(-0.5 - 0.1 * k, 0.1 + 0.3 * k, 0.96).left(0.5 + 0.1 * k, 0.1 + 0.24 * k, 0.96);
        if (heavy) {
            v.at(t + 5.5, Ease.SMOOTH);
            lies(v);
            v.head(-10, 30 * side, 0);
        }
    }

    // ---- a pose at a time -------------------------------------------------------------------------------------------

    /** Both at once: the inquisitor's hand follows the vessel's collar. */
    static CrossSceneRig[] both(float time) {
        CrossSceneRig vessel = new CrossSceneRig(VESSEL, time, true, null, 0);
        return new CrossSceneRig[] {new CrossSceneRig(INQUISITOR, time, false, vessel, 0), vessel};
    }

    /** Someone alone, facing -z; breath -1..1. */
    static CrossSceneRig one(Track track, float time, float breath) {
        return new CrossSceneRig(track, time, false, null, breath);
    }

    private CrossSceneRig(Track track, float time, boolean facesUs, CrossSceneRig other, float breath) {
        List<Key> keys = track.keys;
        int i = keys.size() - 1;
        while (i > 0 && keys.get(i).t > time) i--;
        Key a = keys.get(i), b = keys.get(Math.min(i + 1, keys.size() - 1));
        float k = b.t <= a.t ? 0 : Mth.clamp((time - a.t) / (b.t - a.t), 0, 1);
        k = switch (b.ease) {
            case SMOOTH -> k * k * (3 - 2 * k);
            case IN -> k * k * k;
            case OUT -> 1 - (1 - k) * (1 - k) * (1 - k);
            case LINEAR -> k;
        };
        float[] v = new float[N];
        for (int c = 0; c < N; c++) v[c] = Mth.lerp(k, a.v[c], b.v[c]);
        v[CHEST_TURN] -= breath * 1.2f;
        v[HEAD_TURN] += breath * 1.2f;

        // the trunk
        Quaternionf pelvis = turn(new Quaternionf().rotationY(facesUs ? Mth.PI : 0), v, HIP_TURN), chest = turn(new Quaternionf(pelvis), v, CHEST_TURN), head = turn(new Quaternionf(chest), v, HEAD_TURN);
        Vector3f hips = new Vector3f(v[0], v[1], -v[2]);
        Vector3f waist = off(hips, pelvis, 0, 5 * PX, 0), neck = off(waist, chest, 0, 7 * PX, 0);
        bones[PELVIS] = bone(hips, pelvis);
        bones[CHEST] = bone(neck, chest);
        bones[HEAD] = bone(neck, head);
        bones[WAIST] = bone(waist, new Quaternionf(pelvis).slerp(chest, 0.5f));
        headAt.set(off(neck, head, 0, 4 * PX, 0));
        face.set(off(headAt, head, 0, -1 * PX, -4 * PX));
        head.transform(headUp.set(0, 1, 0));
        collar.set(off(neck, chest, 0, -1.5f * PX, -2.6f * PX));
        heart.set(off(neck, chest, -1.5f * PX, -4 * PX, -2.2f * PX));

        // the cross, then the arms: the left hand may hold on to it
        Vector3f dir = new Vector3f(v[DIR], v[DIR + 1], -v[DIR + 2]);
        if (dir.lengthSquared() < 1e-4f) dir.set(0, 1, 0);
        dir.normalize();
        for (int arm = R; arm <= L; arm++) {
            float side = arm == R ? 1 : -1;
            Vector3f from = off(neck, chest, side * 5 * PX, -2 * PX, 0);
            Vector3f to = target(a, arm, from, chest, dir, other).lerp(target(b, arm, from, chest, dir, other), k);
            Vector3f pole = pole(a, arm, chest).lerp(pole(b, arm, chest), k);
            Vector3f hand = limb(from, to, pole, 4 * PX, 5.5f * PX, false, arm == R ? ARM_R : ARM_L);
            if (arm != R) gripL.set(hand);
            if (arm != R) continue;
            grip.set(hand);
            tip.set(dir).mul(0.56f).add(hand);
            middle.set(dir).mul(0.31f).add(hand);
            // its face to where the chest looks
            Vector3f z = chest.transform(new Vector3f(0, 0, 1));
            if (Math.abs(z.dot(dir)) > 0.9f) z = chest.transform(new Vector3f(0, dir.dot(z) > 0 ? -1 : 1, 0));
            z.sub(new Vector3f(dir).mul(z.dot(dir))).normalize();
            Vector3f x = new Vector3f(dir).cross(z);
            cross.set(new Matrix4f(new Matrix3f(x, dir, z)).setTranslation(middle));
        }
        for (int leg = FR; leg <= FL; leg++) {
            float side = leg == FR ? 1 : -1;
            Vector3f from = off(hips, pelvis, side * 1.9f * PX, 0, 0);
            Vector3f to = target(a, leg, from, pelvis, dir, other).lerp(target(b, leg, from, pelvis, dir, other), k);
            Vector3f pole = pole(a, leg, pelvis).lerp(pole(b, leg, pelvis), k);
            limb(from, to, pole, 6 * PX, 6 * PX, true, leg == FR ? LEG_R : LEG_L);
        }
    }

    private static Quaternionf turn(Quaternionf q, float[] v, int at) {
        return q.rotateY(-v[at + 1] * Mth.DEG_TO_RAD).rotateX(-v[at] * Mth.DEG_TO_RAD).rotateZ(-v[at + 2] * Mth.DEG_TO_RAD);
    }

    private static Vector3f off(Vector3f from, Quaternionf q, float x, float y, float z) {
        return q.transform(new Vector3f(x, y, z)).add(from);
    }

    /** Model parts have y down and x to the left. */
    private static Matrix4f bone(Vector3f at, Quaternionf q) {
        return new Matrix4f().translation(at).rotate(q).scale(-0.9375f, -0.9375f, 0.9375f);
    }

    private Vector3f target(Key key, int limb, Vector3f from, Quaternionf q, Vector3f dir, CrossSceneRig other) {
        int at = LIMBS + limb * 6;
        Vector3f p = new Vector3f(key.v[at], key.v[at + 1], -key.v[at + 2]);
        return switch (key.mode[limb]) {
            case REL -> q.transform(p).add(from);
            case COLLAR -> other == null ? p : new Vector3f(other.collar);
            case CROSS -> new Vector3f(dir).mul(-0.13f).add(grip);
            default -> p;
        };
    }

    private static Vector3f pole(Key key, int limb, Quaternionf q) {
        int at = LIMBS + limb * 6 + 3;
        Vector3f p = new Vector3f(key.v[at], key.v[at + 1], -key.v[at + 2]);
        return key.mode[limb] == REL ? q.transform(p) : p;
    }

    /** Bends an arm or a leg so that its end reaches the target (or as near as it can); returns where it ends. */
    private Vector3f limb(Vector3f from, Vector3f to, Vector3f pole, float upper, float lower, boolean knee, int bone) {
        Vector3f d = new Vector3f(to).sub(from);
        float dist = Mth.clamp(d.length(), Math.abs(upper - lower) + 0.09f, (upper + lower) * 0.999f);
        if (d.lengthSquared() < 1e-6f) d.set(0, -1, 0);
        d.normalize();
        float along = (upper * upper - lower * lower + dist * dist) / (2 * dist), out = Mth.sqrt(Math.max(0, upper * upper - along * along));
        Vector3f p = new Vector3f(pole).sub(new Vector3f(d).mul(pole.dot(d)));
        if (p.lengthSquared() < 1e-5f) p.set(d.y, d.z, d.x).sub(new Vector3f(d).mul(d.y * d.x + d.z * d.y + d.x * d.z));
        p.normalize();
        Vector3f joint = new Vector3f(d).mul(along).add(new Vector3f(p).mul(out)).add(from), end = new Vector3f(d).mul(dist).add(from);
        Vector3f hinge = knee ? new Vector3f(d).cross(p) : new Vector3f(p).cross(d);
        bones[bone] = segment(from, joint, hinge);
        bones[bone + 1] = segment(joint, end, hinge);
        // the joint itself: turned halfway, it fills the gap on the outside
        Vector3f half = new Vector3f(joint).sub(from).normalize().add(new Vector3f(end).sub(joint).normalize());
        if (half.lengthSquared() < 1e-3f) half.set(joint).sub(from);
        bones[ELBOW_R + (bone - ARM_R) / 2] = segment(joint, half.normalize().add(joint), hinge);
        return end;
    }

    private static Matrix4f segment(Vector3f from, Vector3f to, Vector3f hinge) {
        Vector3f y = new Vector3f(from).sub(to).normalize(), z = new Vector3f(hinge).cross(y);
        return new Matrix4f(new Matrix3f(hinge, y, z)).setTranslation(from).scale(-0.9375f, -0.9375f, 0.9375f);
    }
}
