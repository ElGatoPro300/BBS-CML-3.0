package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** From the pose of a bone to what a project says of its part: the way back of {@link MineimatorSkeleton}. */
public final class MineimatorUnsolver
{
    /** The places of what comes out: three numbers for each of the first ones. */
    static final int POSITION = 0;
    static final int ROTATION = 3;
    static final int SCALE = 6;
    static final int BEND = 9;
    static final int ALPHA = 12;
    static final int COLOR = 13;
    static final int EMISSION = 16;
    static final int VISIBLE = 17;
    static final int SIZE = 18;

    private static final Matrix4d TURN = new Matrix4d().rotationY(Math.PI);
    /** How far a scale can be from the one of the bone before it is another shape. */
    private static final double SKEWED = 0.02D;

    private static final double PAINTED = 0.01D;

    private final MineimatorRig rig;
    private final MineimatorSkeleton.Stand stand;
    /** Where each part is at rest in the bone model. */
    private final Map<String, Matrix4d> rests = new HashMap<>();
    /** The parts that are saved. */
    private final Set<String> parts = new HashSet<>();
    private boolean straight = true;
    private boolean painted = true;

    /** @param stand the model that is used instead, or {@code null} when it is the one of the project */
    public MineimatorUnsolver(MineimatorRig rig, MineimatorSkeleton.Stand stand)
    {
        this.rig = rig;
        this.stand = stand;

        for (MineimatorRig.Part part : rig.parts().values())
        {
            Matrix4d rest = MineimatorPlacement.toFile(MineimatorNode.createRest(part));

            this.rests.put(part.name(), rest.mulLocal(part.parent() == null ? TURN : this.rests.get(part.parent())));
        }
    }

    /** The part of a bone, or {@code null} when nothing in the project is like it. */
    public String getPart(String bone)
    {
        if (this.stand == null)
        {
            return this.rig.parts().containsKey(bone) ? bone : null;
        }

        for (Map.Entry<String, String> entry : this.stand.names().entrySet())
        {
            if (entry.getValue().equals(bone) || bone.equals(this.stand.drawn().get(entry.getValue())))
            {
                return entry.getKey();
            }
        }

        return null;
    }

    /** Whether all of it could be said: a part is stretched along the axes of what it hangs from, and a bone along its own. */
    public boolean isStraight()
    {
        return this.straight;
    }

    /**
     * Whether every part could have its look: in a project, what hangs from a part takes its color and is hidden with it, so it
     * cannot be lighter than it.
     */
    public boolean isPainted()
    {
        return this.painted;
    }

    /** Says that a part is saved, which has to be known before any is solved: what hangs from it takes its look. */
    public void include(String part)
    {
        this.parts.add(part);
    }

    /**
     * @param pose the bones that are not at rest
     * @param previous what the part was a moment before, or {@code null}: its angles go on from there
     */
    double[] solve(String part, Map<String, PoseTransform> pose, double[] previous)
    {
        MineimatorRig.Part own = this.rig.parts().get(part);
        String bone = this.stand == null ? part : this.stand.names().get(part);
        PoseTransform transform = get(pose, bone);
        Matrix4d rest = this.rests.get(part);
        double[] value = new double[SIZE];

        this.place(transform, bone, rest, previous, value);

        for (int i = 0; i < 3; i++)
        {
            int component = MineimatorAxes.toModel(i);

            if (own.bend() != null && own.bend().isEnabled(component))
            {
                value[BEND + i] = transform.bend.get(component) + own.bend().rest.get(component);
            }
        }

        this.paint(own, pose, value);

        return value;
    }

    private void paint(MineimatorRig.Part part, Map<String, PoseTransform> pose, double[] value)
    {
        PoseTransform look = this.getLook(part.name(), pose);
        String above = part.parent();

        while (above != null && !this.parts.contains(above))
        {
            above = this.rig.parts().get(above).parent();
        }

        PoseTransform taken = above == null ? new PoseTransform() : this.getLook(above, pose);

        value[ALPHA] = this.divide(look.color.a, taken.color.a);
        value[COLOR] = this.divide(look.color.r, taken.color.r);
        value[COLOR + 1] = this.divide(look.color.g, taken.color.g);
        value[COLOR + 2] = this.divide(look.color.b, taken.color.b);
        value[EMISSION] = look.lighting;
        value[VISIBLE] = look.visible ? 1D : 0D;
        this.painted &= taken.visible || !look.visible;
    }

    private double divide(double whole, double taken)
    {
        this.painted &= whole <= taken + PAINTED;

        return taken <= 0D ? 1D : Math.min(1D, whole / taken);
    }

    /** What the geometry of a part looks like, which may be of another bone. */
    private PoseTransform getLook(String part, Map<String, PoseTransform> pose)
    {
        String bone = this.stand == null ? part : this.stand.names().get(part);

        return get(pose, this.stand == null ? bone : this.stand.drawn().getOrDefault(bone, bone));
    }

    private void place(PoseTransform transform, String bone, Matrix4d rest, double[] previous, double[] value)
    {
        Vector3d pivot = this.stand == null ? rest.getTranslation(new Vector3d()) : new Vector3d(this.stand.pivots().get(bone));
        Matrix4d turn = new Matrix4d().rotation(new Quaterniond(transform.createRotation()));
        Matrix4d axes = MineimatorMath.removePosition(rest);
        Vector3d scale = new Vector3d(transform.scale);

        pivot.add(transform.pivot.x, transform.pivot.y, transform.pivot.z);

        /* The poses of this mod count X the other way */
        Matrix4d posed = new Matrix4d().translation(pivot).translate(-transform.translate.x, transform.translate.y, transform.translate.z)
            .mul(turn).mul(axes).scale(scale).mul(axes.transpose(new Matrix4d())).translate(-pivot.x, -pivot.y, -pivot.z);
        Vector3d place = rest.invert(new Matrix4d()).mul(posed).mul(rest).getTranslation(new Vector3d());
        Matrix4d own = MineimatorPlacement.toFile(axes.transpose(new Matrix4d()).mul(turn).mul(axes));
        Vector3d stretch = this.stretch(own, new Vector3d(scale.x, scale.z, scale.y));
        Vector3d near = previous == null ? null : new Vector3d(previous[ROTATION], previous[ROTATION + 1], previous[ROTATION + 2]);
        Vector3d angles = MineimatorMath.getRotation(own, near);

        for (int i = 0; i < 3; i++)
        {
            value[POSITION + i] = place.get(MineimatorAxes.toModel(i));
            value[ROTATION + i] = angles.get(i);
            value[SCALE + i] = stretch.get(i);
        }
    }

    /** The scale along the axes of what the part hangs from, for one along its own axes. */
    private Vector3d stretch(Matrix4d turn, Vector3d scale)
    {
        Vector3d stretch = new Vector3d();

        for (int i = 0; i < 3; i++)
        {
            Vector3d row = turn.getRow(i, new Vector3d());
            Vector3d scaled = new Vector3d(row).mul(scale);
            double size = scaled.length() * (scale.get(row.maxComponent()) < 0D ? -1D : 1D);

            this.straight &= scaled.distance(row.mul(size)) <= SKEWED * Math.max(1D, Math.abs(size));
            stretch.setComponent(i, size);
        }

        return stretch;
    }

    private static PoseTransform get(Map<String, PoseTransform> pose, String bone)
    {
        PoseTransform transform = pose.get(bone);

        return transform == null ? new PoseTransform() : transform;
    }
}
