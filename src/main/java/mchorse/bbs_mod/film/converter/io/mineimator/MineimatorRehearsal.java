package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.modifiers.constraint.ConstraintGoal;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

/**
 * What the constraints of an object did at each frame of a project, to play them again with the keyframes that came out. Some constraints are on the edge:
 * one that looks at something that passes right by it turns around with the least change, and keyframes are never exact.
 */
final class MineimatorRehearsal
{
    private static final ModifierEnv NOW = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
    /** How far from its place something can end, in blocks, and its axes in parts of their size. */
    static final double AWAY = 0.25D;
    /** How much what it follows can be off, in blocks and in radians. */
    private static final float SHIFT = 0.05F;
    private static final int[] SIDES = {0, 1, -1};

    /**
     * @param base where it is without constraints
     * @param targets where what each constraint follows is, or {@code null} for nobody
     * @param points the ones of the curve, or {@code null} out of a path
     * @param place where the project says that it is
     */
    private record Frame(Matrix4f base, Matrix4f[] targets, MineimatorCurve curve, double[] points, Matrix4d place)
    {}

    private final List<MineimatorLink> links;
    private final List<Frame> frames = new ArrayList<>();

    MineimatorRehearsal(List<MineimatorLink> links)
    {
        this.links = links;
    }

    /** What a constraint does, with its settings of now. */
    static ConstraintGoal getGoal(ConstraintModifier constraint)
    {
        ConstraintGoal[] found = new ConstraintGoal[1];

        constraint.contributeConstraint((source, uid, member, influence, places, goal) -> found[0] = goal, NOW);

        return found[0];
    }

    /**
     * Keeps a frame.
     *
     * @return where the constraints put it
     */
    Matrix4d add(Matrix4f base, MineimatorCurve curve, float progress, Matrix4d place)
    {
        Matrix4f[] targets = new Matrix4f[this.links.size()];
        Frame last = this.frames.isEmpty() ? null : this.frames.get(this.frames.size() - 1);
        double[] points = curve == null ? null : curve.getNumbers();

        for (int i = 0; i < targets.length; i++)
        {
            MineimatorTarget target = this.links.get(i).getTarget();

            targets[i] = target == null ? null : new Matrix4f(target.getWorld());
        }

        /* Most of them do not move all the time */
        targets = last != null && Arrays.equals(last.targets, targets) ? last.targets : targets;
        points = last != null && Arrays.equals(last.points, points) ? last.points : points;

        Frame frame = new Frame(base, targets, curve, points, place);

        this.frames.add(frame);

        if (curve != null)
        {
            curve.show(points);
        }

        return new Matrix4d(this.resolve(frame, base, progress, 0));
    }

    /** Where the constraints would put it at the last frame if it was somewhere else without them. */
    Matrix4f retry(Matrix4f base)
    {
        return this.resolve(this.frames.get(this.frames.size() - 1), base, 0F, 0);
    }

    /** Where what a constraint follows is at the last frame. */
    Matrix4f getTarget(int link)
    {
        return this.frames.get(this.frames.size() - 1).targets[link];
    }

    /** @param side to which side what it follows is off, or 0 */
    private Matrix4f resolve(Frame frame, Matrix4f base, float progress, int side)
    {
        List<ConstraintRequest> requests = new ArrayList<>();

        for (int i = 0; i < this.links.size(); i++)
        {
            MineimatorLink link = this.links.get(i);
            int index = i;

            if (link.constraint instanceof FollowPathModifier path)
            {
                path.progress.set(progress);
            }

            if (frame.targets[i] != null && link.constraint.envelope.get() > 0F)
            {
                link.constraint.contributeConstraint((source, uid, member, influence, places, goal) -> requests.add(new ConstraintRequest(source, index, member, influence, places, goal)), NOW);
            }
        }

        return AnchorResolver.resolve(new AnchorResolver.Source()
        {
            @Override
            public AnchorResolver.Node node(int replay)
            {
                float shift = SHIFT * side;
                Matrix4f target = new Matrix4f().translation(shift, shift, shift).mul(frame.targets[replay]).rotateXYZ(shift, shift, shift);

                return new AnchorResolver.Node(target, new ActorHold(new Anchor()));
            }

            @Override
            public Matrix4f attachment(int replay, String path)
            {
                return null;
            }

            @Override
            public PathForm path(int replay, String attachment)
            {
                return frame.curve == null ? null : frame.curve.getForm();
            }
        }, new ActorHold(new Anchor(), requests), base).matrix();
    }

    /**
     * Whether the object ends where the project says with the keyframes, also when what it follows is a bit off.
     *
     * @param base where the keyframes of the actor put it, or {@code null} when it has none
     * @param progress how far along its path it is
     * @param left where the form is from what the constraints do
     * @param away how far it can end when what it follows is right where it has to be
     */
    boolean isRight(IntFunction<Matrix4f> base, IntFunction<Float> progress, IntFunction<Matrix4d> left, double away)
    {
        List<IntFunction<Float>> influences = this.links.stream().map(MineimatorLink::play).toList();
        double[] shown = null;

        for (int i = 0; i < this.frames.size(); i++)
        {
            Frame frame = this.frames.get(i);
            Matrix4f start = base == null ? frame.base : base.apply(i);
            Matrix4d own = left.apply(i);

            for (int j = 0; j < influences.size(); j++)
            {
                this.links.get(j).constraint.envelope.set(influences.get(j).apply(i));
            }

            if (frame.curve != null && frame.points != shown)
            {
                frame.curve.show(frame.points);
                shown = frame.points;
            }

            for (int side : SIDES)
            {
                if (!isLike(new Matrix4d(this.resolve(frame, start, progress.apply(i), side)).mul(own), frame.place, side == 0 ? away : AWAY))
                {
                    return false;
                }
            }
        }

        return true;
    }

    private static boolean isLike(Matrix4d matrix, Matrix4d place, double away)
    {
        if (!(matrix.getTranslation(new Vector3d()).distance(place.getTranslation(new Vector3d())) < away))
        {
            return false;
        }

        for (int i = 0; i < 3; i++)
        {
            Vector3d axis = place.getColumn(i, new Vector3d());

            if (!(matrix.getColumn(i, new Vector3d()).distance(axis) < away * Math.max(1D, axis.length())))
            {
                return false;
            }
        }

        return true;
    }
}
