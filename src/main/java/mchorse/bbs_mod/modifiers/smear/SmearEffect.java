package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionCurve;
import mchorse.bbs_mod.modifiers.motion.MotionPace;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import java.util.ArrayList;
import java.util.List;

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

    /** @return how long all of them are together, in blocks */
    static float longest(List<PieceMotion.Leg> legs)
    {
        float longest = 0F;

        for (PieceMotion.Leg leg : legs)
        {
            longest += leg.motion().longest();
        }

        return longest;
    }

    @Override
    public float motionWindow()
    {
        return this.motion.reach();
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        MotionPath path = context.motion().get(this.motion);
        boolean curved = this.mode == SmearMode.CURVED && context.mesh();

        if (this.motion.manual() != null)
        {
            return this.byHand(piece, path, curved);
        }

        if (curved || piece.loose())
        {
            return SmearLimbs.of(this, piece, path, curved);
        }

        List<PieceMotion.Leg> legs = PieceMotion.legs(piece, path);
        List<SmearPull> pulls = this.pulls(piece, legs, new MotionPace(path, this.motion.tolerance()).factor(piece.parts()), longest(legs), null);

        return pulls.isEmpty() ? null : SmearDeform.sum(pulls);
    }

    private GeometryDeform byHand(GeometryPiece piece, MotionPath path, boolean curved)
    {
        PieceMotion motion = PieceMotion.byHand(path, this.motion);
        SmearPull pull = motion == null ? null : this.pull(piece, motion, 1F, 0F, curved ? "" : null, path);

        if (pull == null)
        {
            return null;
        }

        return curved ? new SmearCurve(List.of(pull), this.lead, this.squash, this.noise, pull.simple().matrix()) : pull.simple();
    }

    /**
     * How much the way of a piece pulls what goes with it: see {@link #pull}.
     *
     * @param legs {@link PieceMotion#legs}
     * @return one for each part of the way that can be seen
     */
    List<SmearPull> pulls(GeometryPiece piece, List<PieceMotion.Leg> legs, float factor, float all, String bone)
    {
        List<SmearPull> pulls = new ArrayList<>();

        for (PieceMotion.Leg leg : legs)
        {
            SmearPull pull = this.pull(piece, leg.motion(), factor * leg.share(), all, bone, leg.path());

            if (pull != null)
            {
                pulls.add(pull);
            }
        }

        return pulls;
    }

    /**
     * How much a motion pulls what goes with it.
     *
     * @param factor how much it counts, by the tolerance, 0 to 1
     * @param all    how long it is with every other motion that is added to it, in blocks: they share the limit
     * @param bone   the bone whose way is followed, or {@code null} when only the simple one is wanted
     * @return {@code null} when it cannot be seen
     */
    private SmearPull pull(GeometryPiece piece, PieceMotion motion, float factor, float all, String bone, MotionPath path)
    {
        float part = this.amount * factor;
        float length = motion.length() * part;

        if (this.maxLength > 0F)
        {
            float most = Math.max(all, motion.longest());

            length = Math.min(length, this.maxLength * motion.longest() / most);
            part = Math.min(part, this.maxLength / most);
        }

        length *= this.strength * piece.weight();
        part *= this.strength * piece.weight();

        if (!(length > NOTHING))
        {
            return null;
        }

        SmearDeform stretch = SmearDeform.of(piece, motion.direction(), length / motion.unit(), this.lead, 0F, MIN_WIDTH / motion.unit());
        SmearDeform simple = this.squash > 0F ? SmearDeform.of(piece, motion.direction(), length / motion.unit(), this.lead, this.squash, MIN_WIDTH / motion.unit()) : stretch;

        if (bone == null)
        {
            return new SmearPull(simple, stretch, null, part, 0F, motion.unit());
        }

        MotionCurve curve = this.motion.manual() == null ? new MotionCurve(bone, path, motion) : new MotionCurve(motion);

        /* Past half a turn the fan would close over itself */
        part = curve.isLine() ? part : Math.min(part, (float) Math.PI / curve.bend());

        return new SmearPull(simple, stretch, curve, part, motion.longest() * part / motion.unit(), motion.unit());
    }
}
