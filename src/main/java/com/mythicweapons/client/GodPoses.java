package com.mythicweapons.client;

import com.mythicweapons.LesserGod;
import com.mythicweapons.LesserGodEntity;
import com.mythicweapons.client.CrossSceneRig.Ease;
import com.mythicweapons.client.CrossSceneRig.Track;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.util.Mth;

/**
 * How each lesser god is met, on the jointed bones of CrossSceneRig (right, up, forward in blocks of a player's size; the
 * shoulders are at 1.27, the hips at 0.69). First the pose he is seen in, then, from the moment he turns to you, his own
 * greeting, which ends in the way he stands while he speaks. The free arm of Kairos and Alyg ends along the body.
 */
final class GodPoses {
    private static final int SEEN = 0, GREETS = 1;
    private static final Map<LesserGod, Track[]> ALL = new EnumMap<>(Map.of(LesserGod.KAIROS, kairos(), LesserGod.XIUHTECUHTLI, xiuhtecuhtli(),
            LesserGod.NESTIS, nestis(), LesserGod.ALYG, alyg()));

    /** Right now. */
    static CrossSceneRig of(LesserGodEntity god, float partialTicks) {
        return CrossSceneRig.one(ALL.get(god.god())[god.watching() ? SEEN : GREETS], god.poseTime() + partialTicks, Mth.sin((god.tickCount + partialTicks) * 0.05f));
    }

    private static Track stands(double apart) {
        return new Track().at(0, Ease.LINEAR).hips(0, 0.69 - apart * 0.3, 0).feet(0.12 + apart, 0, 0, -0.12 - apart, 0, 0).knees(0.1, 0, 1)
                .rightHangs(0.04, -0.52, 0.03).leftHangs(-0.04, -0.52, 0.03);
    }

    /** The judge. Hands behind his back; then a deep bow, a hand on his heart. */
    private static Track[] kairos() {
        Track seen = stands(0).turn(-2, 0, 0).head(-16, 0, 0).right(0.07, 0.86, -0.24).left(-0.07, 0.9, -0.24);
        seen.pole(0, 1, 0, -0.5).pole(1, -1, 0, -0.5);
        Track t = stands(0).right(0.56, 1.18, 0.4).left(0.02, 1.16, 0.2);
        t.pole(1, -1, -0.5, 0.1);
        t.at(6, Ease.LINEAR);
        t.at(22, Ease.SMOOTH).hips(0, 0.67, -0.12).turn(30, 0, 0).chest(14, 0, 0).head(12, 0, 0).right(0.56, 1.02, 0.56).left(0.0, 1.0, 0.5);
        t.at(44, Ease.LINEAR);
        t.at(62, Ease.SMOOTH).hips(0, 0.69, 0).turn(0, 0, 0).chest(0, 0, 0).head(4, 0, 0).right(0.56, 1.18, 0.4).left(0.02, 1.16, 0.2);
        t.at(80, Ease.SMOOTH).right(0.32, 1.27, 0.54).leftHangs(-0.04, -0.52, 0.03).head(6, 0, 0);
        return new Track[] {seen, t};
    }

    /** The warrior. Arms thrown up to the great fire; then the lantern high over his head, and a fist on his hip. */
    private static Track[] xiuhtecuhtli() {
        Track seen = stands(0.1).turn(-6, 0, 0).chest(-8, 0, 0).head(-14, 0, 0).right(0.62, 1.72, 0.1).left(-0.62, 1.72, 0.1);
        Track t = stands(0.1).hips(0, 0.52, 0).turn(14, 0, 0).chest(10, 0, 0).head(10, 0, 0).right(0.4, 0.95, 0.3).left(-0.45, 0.8, 0.1);
        t.at(12, Ease.OUT).hips(0, 0.68, 0).turn(-6, 0, 0).chest(-10, -6, 0).head(-8, 4, 0).right(0.5, 1.86, 0.12).left(-0.66, 1.62, 0.05);
        t.at(46, Ease.LINEAR);
        t.at(68, Ease.SMOOTH).hips(0.03, 0.66, 0).turn(0, 0, 0).chest(-3, 10, 0).head(4, -8, 0).right(0.5, 1.32, 0.42).left(-0.29, 0.8, 0.04);
        t.pole(1, -1, 0, -0.35);
        return new Track[] {seen, t};
    }

    private static Track kneels(double lean) {
        return new Track().at(0, Ease.LINEAR).hips(0, 0.26, 0).turn(lean, 0, 0).feet(0.1, 0.06, -0.12, -0.1, 0.06, -0.12).knees(0.25, 0, 1);
    }

    /** The one who fasts. Kneels before the empty table; then holds the empty bowl up to you over her bent head. She stays on her knees. */
    private static Track[] nestis() {
        Track seen = kneels(6).chest(8, 0, 0).head(26, 0, 0).right(0.12, 0.42, 0.3).left(-0.12, 0.42, 0.3);
        Track t = kneels(4).head(10, 0, 0).right(0.17, 0.62, 0.4).left(-0.17, 0.62, 0.4);
        t.at(22, Ease.SMOOTH).turn(16, 0, 0).chest(12, 0, 0).head(24, 0, 0).right(0.17, 1.2, 0.62).left(-0.17, 1.2, 0.62);
        t.at(50, Ease.LINEAR);
        t.at(74, Ease.SMOOTH).turn(2, 0, 0).chest(2, 0, 0).head(-8, 0, 0).right(0.17, 0.58, 0.42).left(-0.17, 0.58, 0.42);
        return new Track[] {seen, t};
    }

    /** Alyg waits in the dark, sitting. */
    private static Track sits() {
        Track t = new Track().at(0, Ease.LINEAR).hips(0, 0.13, 0).turn(2, 0, 0).chest(10, 0, 0).head(20, 0, 0).feet(-0.14, 0.07, 0.3, 0.14, 0.07, 0.36)
                .right(0.36, 0.42, 0.36).left(-0.3, 0.3, 0.32);
        t.pole(2, 1, 0.45, 0.35).pole(3, -1, 0.45, 0.35);
        return t;
    }

    /** The blind one. Hears you, an ear to you; stands up, and his hand looks for your face. He never quite faces you. */
    private static Track[] alyg() {
        Track t = sits();
        t.at(12, Ease.OUT).chest(4, 0, 0).head(-4, 48, 10);
        t.at(22, Ease.LINEAR);
        t.at(34, Ease.SMOOTH).hips(0, 0.36, -0.02).turn(30, 0, 0).chest(8, 0, 0).head(-20, 30, 6).feet(0.13, 0, 0.02, -0.13, 0, 0.12).knees(0.2, 0, 1).right(0.42, 0.75, 0.42).left(-0.3, 0.62, 0.42);
        t.at(48, Ease.SMOOTH).hips(0, 0.69, 0).turn(6, 0, 0).chest(4, 14, 0).head(0, 14, 8).feet(0.12, 0, 0, -0.12, 0, 0.1).right(0.42, 1.05, 0.4).left(-0.28, 1.36, 0.54);
        t.at(58, Ease.SMOOTH).left(-0.08, 1.42, 0.62).chest(4, 20, 0);
        t.at(68, Ease.SMOOTH).left(-0.3, 1.3, 0.56).chest(4, 12, 0);
        t.at(88, Ease.SMOOTH).turn(0, 0, 0).chest(0, 0, 0).head(2, 22, 7).feet(0.12, 0, 0, -0.12, 0, 0).right(0.32, 1.27, 0.54).leftHangs(-0.04, -0.52, 0.03);
        return new Track[] {sits(), t};
    }

    private GodPoses() {}
}
