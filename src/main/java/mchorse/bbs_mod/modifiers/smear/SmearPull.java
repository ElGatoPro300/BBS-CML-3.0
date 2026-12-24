package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.motion.MotionCurve;

/**
 * What one motion does to everything that goes with it, once its strength is known. Zero-UI.
 *
 * @param simple  all of it stretched the same way
 * @param stretch the same without getting thinner
 * @param curve  the way it came, or {@code null} when only the simple one is of use
 * @param part   how much of that way is gone back along; over 1 it goes on
 * @param length how long that is for what goes the furthest, in the units of the root
 * @param unit   how many blocks one of them is
 */
public record SmearPull(SmearDeform simple, SmearDeform stretch, MotionCurve curve, float part, float length, float unit)
{}
