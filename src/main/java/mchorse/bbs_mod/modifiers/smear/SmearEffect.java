package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

/**
 * A Smear Frames with its parameters already read. Zero-UI.
 *
 * @param amount    how many times the way of the piece the smear is long
 * @param maxLength the longest it gets, in blocks; 0 is no limit
 * @param strength  how strong the modifier is, 0 to 1
 */
public record SmearEffect(MotionSettings motion, float amount, float maxLength, float lead, float squash, float strength) implements GeometryEffect
{
    /** A shorter smear (blocks) cannot be seen. */
    private static final float NOTHING = 1.0E-4F;
    /** The least a piece counts as measuring, in blocks: a sheet that goes towards its own face is not stretched to infinity. */
    private static final float MIN_WIDTH = 1F / 16F;

    @Override
    public float motionWindow()
    {
        return this.motion.reach();
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        PieceMotion motion = PieceMotion.of(piece, context.motion(), this.motion);

        if (motion == null)
        {
            return null;
        }

        float length = motion.length() * this.amount * motion.factor();

        if (this.maxLength > 0F)
        {
            length = Math.min(length, this.maxLength);
        }

        length *= this.strength * piece.weight();

        return length > NOTHING
            ? SmearDeform.of(piece, motion.direction(), length / motion.unit(), this.lead, this.squash, MIN_WIDTH / motion.unit())
            : null;
    }
}
