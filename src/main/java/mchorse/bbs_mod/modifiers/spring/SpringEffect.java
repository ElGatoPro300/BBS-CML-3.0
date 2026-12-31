package mchorse.bbs_mod.modifiers.spring;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3f;

/**
 * A Spring with its parameters already read. Zero-UI.
 *
 * @param motion      how it looks at the motion; its window is the one of the slowest bone
 * @param position    how much of the place goes after the original, on each axis of the form
 * @param turn        the same of the turn
 * @param size        the same of the size
 * @param maxDistance the furthest it gets from its place, in blocks; 0 is no limit
 * @param jointed     whether a limb stays on its joint, and what its place would be left behind swings it
 * @param separate    whether each bone of a limb goes by itself
 * @param chainDelay  how much slower each bone is than the one it hangs from, when they go by themselves
 * @param strength    how strong the modifier is, 0 to 1
 * @param limb        whether it is asked for a limb, and not for the whole form
 */
public record SpringEffect(
    MotionSettings motion, float speed, float bounce, Vector3f position, float turn, float size, float maxDistance, boolean jointed, boolean separate, float chainDelay, float strength, boolean limb
) implements GeometryEffect
{
    /** From this bone of a chain on they are all as slow. */
    static final int MAX_DEPTH = 4;

    /** The spring of a bone that has some others between it and the limb that was chosen. */
    SpringCurve curve(int depth)
    {
        return SpringCurve.of(this.speed / (1F + this.chainDelay * Math.min(MAX_DEPTH, depth)), this.bounce);
    }

    @Override
    public float motionWindow()
    {
        return this.motion.reach();
    }

    @Override
    public GeometryEffect of(String limb)
    {
        boolean chosen = !limb.equals(PieceReach.FORM) && !limb.equals(LimbTarget.SELF_SEGMENT);

        return chosen == this.limb ? this : new SpringEffect(
            this.motion, this.speed, this.bounce, this.position, this.turn, this.size, this.maxDistance, this.jointed, this.separate, this.chainDelay, this.strength, chosen
        );
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        MotionPath path = context.motion().get(this.motion);

        return path.end() == 0 ? null : new SpringPose(this, piece, path).deform();
    }
}
