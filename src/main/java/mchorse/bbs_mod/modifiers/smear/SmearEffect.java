package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryCarrier;
import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionCurve;
import mchorse.bbs_mod.modifiers.motion.MotionEntry;
import mchorse.bbs_mod.modifiers.motion.MotionPace;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.MotionTurn;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A Smear Frames with its parameters already read. Zero-UI.
 *
 * @param amount    how many times the way of the piece the smear is long
 * @param maxLength the longest it gets, in blocks; 0 is no limit. A body part is measured on what it hangs from ({@link GeometryCarrier}), or something big that a form takes around would hardly
 *                  bend next to it
 * @param noise     how ragged its end is; only of the Curved mode
 * @param strength  how strong the modifier is, 0 to 1
 * @param entry     how it comes in since the motion starts
 * @param sticks    whether the body parts are as some more faces of what they hang from
 */
public record SmearEffect(MotionSettings motion, SmearMode mode, float amount, float maxLength, float lead, float squash, SmearNoise noise, SmearDissolve dissolve, float strength, MotionEntry entry, boolean sticks) implements GeometryEffect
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
        return this.motion.manual() == null ? this.entry.reach(this.motion.reach(), this.amount) : 0F;
    }

    @Override
    public float motionDetail()
    {
        return this.motion.reach();
    }

    @Override
    public boolean sticksBodyParts()
    {
        return this.sticks;
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        MotionPath path = context.motion().get(this.motion);

        return this.motion.manual() == null ? SmearLimbs.of(this.carried(piece, context), piece, path, this.entry.isNone() ? null : context.motion().get(this.motion, this.motionWindow()), context.mesh(), GeometryCarrier.held(this.motion, context.motion(), piece.parts(), context.carrier(), context.modifier())) : this.byHand(piece, path, context.mesh());
    }

    private SmearEffect carried(GeometryPiece piece, GeometryContext context)
    {
        float times = this.maxLength > 0F ? GeometryCarrier.times(this.motion, context.motion(), piece.parts(), context.carrier()) : 1F;

        return times == 1F ? this : new SmearEffect(this.motion, this.mode, this.amount, this.maxLength * times, this.lead, this.squash, this.noise, this.dissolve, this.strength, this.entry, this.sticks);
    }

    /** The vector is what is left behind. */
    private GeometryDeform byHand(GeometryPiece piece, MotionPath path, boolean mesh)
    {
        Vector3f behind = this.motion.manualWorld() ? path.fromWorld(this.motion.manual()) : new Vector3f(this.motion.manual());
        float size = behind == null ? 0F : behind.length();
        float unit = size > NOTHING ? path.blocks(new Vector3f(behind).div(size)) : 0F;

        if (!(unit > NOTHING))
        {
            return null;
        }

        /* It is written in blocks in both spaces, so a form that is drawn bigger does not make it longer */
        float length = this.motion.manual().length();
        MotionCurve curve = new MotionCurve(behind.mul(length / unit / size));
        SmearPull pull = this.pull(piece, new PieceMotion(piece.centre(new Vector3f()), length, new float[] {0F, 1F}, 0F, 1F), curve, path, this.entry.share(Float.MAX_VALUE), 0F, Float.MAX_VALUE, List.of());

        return pull == null ? null : this.join(List.of(pull), mesh);
    }

    /**
     * @param pulls from the one of the limb itself to the one of what everything hangs from
     * @param mesh  whether it is drawn as faces that can be cut and moved
     */
    GeometryDeform join(List<SmearPull> pulls, boolean mesh)
    {
        SmearDeform simple = SmearDeform.join(pulls);

        if (mesh && this.mode == SmearMode.CURVED)
        {
            return new SmearCurve(pulls, this.lead, this.squash, this.noise, this.dissolve, this.sticks, simple.matrix());
        }

        if (!mesh || this.dissolve.isNone())
        {
            return simple;
        }

        /* Simple stretches a limb from its leading side to the trailing one also in a turn */
        return new SmearCells(simple.matrix(), new SmearTip(this.dissolve, pulls, pulls.stream().map((pull) -> new SmearSpan(pull, 0F)).toList(), this.sticks));
    }

    /**
     * How much the way of a limb pulls what goes with it.
     *
     * @param legs   {@link PieceMotion#legs}
     * @param pace   how fast it goes
     * @param parts  the parts that tell it
     * @param all    how long it is with every other motion that is added to it, in blocks: they share the limit
     * @param start  how it comes in, or {@code null} when it is there at once
     * @param held   as in {@link SmearPull}
     * @return one for each part of the way that can be seen
     */
    List<SmearPull> pulls(GeometryPiece piece, String bone, List<PieceMotion.Leg> legs, MotionPace pace, List<GeometryPiece.Part> parts, float all, SmearStart start, List<Float> held)
    {
        List<SmearPull> pulls = new ArrayList<>();
        float since = 0F;

        for (PieceMotion.Leg leg : legs)
        {
            float factor = pace.factor(parts, leg.from(), leg.to()) * (start == null ? 1F : start.grown());
            /* What came before a sharp change of direction goes away as what comes after it grows: in one frame an arm that comes back would lose all of its smear, and
             * something that only stopped is still catching up with where it came from. At an even speed it takes a tick */
            float share = leg.from() == 0 ? 1F : 1F - since / leg.motion().longest() * Math.max(1F, this.motion.window() - 1F);
            SmearPull pull = factor * share > 0F ? this.pull(piece, leg.motion(), new MotionCurve(bone, leg.path(), leg.motion()), leg.path(), factor * share, all, start == null ? Float.MAX_VALUE : start.furthest(leg), held) : null;

            since = leg.motion().longest();

            if (pull != null)
            {
                pulls.add(pull);
            }
        }

        return pulls;
    }

    /**
     * @param furthest how many times its way it can be long
     * @return {@code null} when it cannot be seen
     */
    private SmearPull pull(GeometryPiece piece, PieceMotion motion, MotionCurve curve, MotionPath path, float factor, float all, float furthest, List<Float> held)
    {
        /* Past half a turn it would close over itself */
        float limit = curve.isLine() ? Float.MAX_VALUE : (float) Math.PI / curve.bend();

        if (this.maxLength > 0F)
        {
            limit = Math.min(limit, this.maxLength / Math.max(all, motion.longest()));
        }

        /* A limb that starts or stops is not left behind much further than it came: with a big amount all of it would be there in one frame, and go in another */
        float times = Math.min(this.amount, limit);
        float part = Math.min(Math.min(times, furthest), Math.max(1F, times * motion.steady())) * factor * this.strength * piece.weight();

        if (!(motion.longest() * part > NOTHING))
        {
            return null;
        }

        MotionTurn turn = MotionTurn.of(curve, piece);
        Matrix4f half = curve.at((0.5F - this.lead) * part);
        Vector3f way = new Vector3f(motion.point()).sub(curve.at(part).transformPosition(motion.point(), new Vector3f()));
        float length = way.length();
        Vector3f direction = length > 0F ? new Matrix4f(half).invert().transformDirection(way, new Vector3f()).normalize() : way;

        if (!direction.isFinite() || !(length > 0F))
        {
            return null;
        }

        float unit = path.blocks(direction);
        SmearDeform simple = SmearDeform.of(piece, half, direction, length, this.squash, MIN_WIDTH / unit, turn.pivot(), turn.turns());

        return new SmearPull(piece, curve, turn, simple, part, motion.longest() * part / unit, unit, MIN_WIDTH / unit, held);
    }
}
