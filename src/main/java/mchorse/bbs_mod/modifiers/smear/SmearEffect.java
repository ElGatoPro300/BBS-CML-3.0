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
 * @param noise     how ragged its end is; only of the Curved mode
 * @param strength  how strong the modifier is, 0 to 1
 */
public record SmearEffect(MotionSettings motion, SmearMode mode, float amount, float maxLength, float lead, float squash, SmearNoise noise, float strength) implements GeometryEffect
{
    /** A shorter smear (blocks) cannot be seen. */
    private static final float NOTHING = 1.0E-4F;
    /** The least a piece counts as measuring, in blocks: a sheet that goes towards its own face is not stretched to infinity. */
    private static final float MIN_WIDTH = 1F / 16F;
    /** Only so it can be divided by. */
    private static final float STRAIGHT = 1.0E-6F;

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

        if (!(length > NOTHING))
        {
            return null;
        }

        SmearDeform simple = SmearDeform.of(piece, motion.direction(), length / motion.unit(), this.lead, this.squash, MIN_WIDTH / motion.unit());

        if (this.mode != SmearMode.CURVED || !context.mesh() || this.noise.isNone() && motion.isStraight())
        {
            return simple;
        }

        return this.curve(piece, motion, simple);
    }

    private GeometryDeform curve(GeometryPiece piece, PieceMotion motion, SmearDeform simple)
    {
        float part = this.amount * motion.factor();

        /* Each point goes its own way, so the limit is the one of the longest */
        if (this.maxLength > 0F)
        {
            part = Math.min(part, this.maxLength / motion.longest());
        }

        /* Past half a turn the fan would close over itself */
        part = Math.min(part * this.strength * piece.weight(), (float) Math.PI / Math.max(motion.curve().bend(), STRAIGHT));

        return new SmearCurve(piece, motion, new SmearCurve.Shape(part, this.lead, this.squash, MIN_WIDTH / motion.unit(), this.noise), simple.matrix());
    }
}
