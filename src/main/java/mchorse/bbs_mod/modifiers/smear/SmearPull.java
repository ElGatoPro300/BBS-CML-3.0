package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.motion.MotionCurve;
import mchorse.bbs_mod.modifiers.motion.MotionTurn;

import java.util.List;

/**
 * What one motion does to everything that goes with it, once its strength is known. Zero-UI.
 *
 * @param piece    everything that goes with it
 * @param curve    the way it came
 * @param turn     how it moves now
 * @param simple   all of it moved and stretched the same way
 * @param part     how much of the way is gone back along; over 1 it goes on
 * @param length   how long that is for what goes the furthest, in the units of the root
 * @param unit     how many blocks one of them is
 * @param minWidth the least it counts as measuring along the way, in those units
 * @param held     how many times further it goes than what carries it and smears too, see {@link GeometryCarrier#held}
 */
public record SmearPull(GeometryPiece piece, MotionCurve curve, MotionTurn turn, SmearDeform simple, float part, float length, float unit, float minWidth, List<Float> held)
{
    /** Everything the way of a point depends on, besides what {@link SmearSpan} says. */
    void key(GeometryKey key)
    {
        key.add(this.part).add(this.length);
        this.curve.key(key);
    }
}
