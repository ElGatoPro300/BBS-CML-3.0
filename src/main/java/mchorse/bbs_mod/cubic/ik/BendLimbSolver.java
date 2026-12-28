package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.bend.BoneBend;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns a limb and folds the joint inside it ({@link BoneBend}) so its end reaches a goal: an elbow or a knee of one bone.
 * Places are measured from the pivot of the limb, in the axes of its parent; angles of the joint are in degrees and count
 * everything the joint takes (rest, parent and pose), before its limits.
 */
public final class BendLimbSolver
{
    private static final float EPS = 1.0e-5F;
    /** How far a fold has to be able to go to count as a side the joint bends to, in degrees. */
    private static final float ROOM = 1F;

    private final BoneBend bend;
    private final int component;
    private final Vector3f joint;
    private final Vector3f end;
    private final Matrix3f scale;
    private final Vector3f hinge;
    /** From the joint to the end, when the limb does not bend. */
    private final Vector3f lower;

    /* The square of the distance to the end is base + swing * cos(turn - straight) */
    private final float base;
    private final float swing;
    private final float straight;
    private final float unit;

    /** @param angle the one of the joint, within its limits */
    public record Solution(Quaternionf rotation, float angle)
    {}

    /**
     * @param joint the place of the joint and
     * @param end the one of the end when the limb does not bend, both from the pivot of the limb and in the axes of its vertices
     * @param scale the one of the limb
     */
    public BendLimbSolver(BoneBend bend, Vector3f joint, Vector3f end, Matrix3f scale)
    {
        this.bend = bend;
        this.component = getFold(bend);
        this.joint = new Vector3f(joint);
        this.end = new Vector3f(end);
        this.scale = new Matrix3f(scale);
        this.hinge = bend.frame.transform(new Vector3f().setComponent(Math.max(0, this.component), 1F));
        this.lower = new Vector3f(end).sub(joint);

        Vector3f along = new Vector3f(this.hinge).mul(this.hinge.dot(this.lower));
        float cos = 2F * joint.dot(new Vector3f(this.lower).sub(along));
        float sin = 2F * joint.dot(new Vector3f(this.hinge).cross(this.lower));

        this.base = joint.lengthSquared() + this.lower.lengthSquared() + 2F * joint.dot(along);
        this.swing = (float) Math.sqrt(cos * cos + sin * sin);
        this.straight = (float) Math.toDegrees(Math.atan2(sin, cos));
        this.unit = end.length() < EPS ? 1F : new Vector3f(end).mul(scale).length() / end.length();
    }

    /** @return the only component a joint folds around (0 to 2), or -1 when it has several or it is a twist: those are not an elbow */
    public static int getFold(BoneBend bend)
    {
        int fold = -1;

        for (int i = 0; i < 3; i++)
        {
            if (!bend.isEnabled(i))
            {
                continue;
            }

            if (fold >= 0 || i == bend.axis)
            {
                return -1;
            }

            fold = i;
        }

        return fold;
    }

    /** Whether the joint can bring the end nearer. */
    public boolean canFold()
    {
        return this.component >= 0 && this.swing > EPS && this.unit > EPS;
    }

    public float clamp(float angle)
    {
        return Math.max(this.getMin(), Math.min(this.getMax(), angle));
    }

    /** The farthest the end can be from the pivot of the limb. */
    public float getReach()
    {
        if (!Float.isNaN(this.fit(this.straight)))
        {
            return (float) Math.sqrt(Math.max(0F, this.base + this.swing)) * this.unit;
        }

        return Math.max(this.getDistance(this.getMin()), this.getDistance(this.getMax())) * this.unit;
    }

    /** The place of the end for an angle of the joint, before the turn of the limb. */
    public Vector3f getEnd(float angle)
    {
        return this.getTurn(angle).transform(new Vector3f(this.lower)).add(this.joint).mul(this.scale);
    }

    /** Where the joint sticks out to for an angle, across the line to the end, before the turn of the limb. */
    public Vector3f getSide(float angle)
    {
        return this.getSide(this.getEnd(angle), this.getBranch(angle));
    }

    /**
     * @param pole where the joint has to stick out to, or {@code null} to turn from the current rotation as little as possible
     * @param poleAngle a turn around the line to the goal, in radians
     * @param rotation the current rotation of the limb
     * @param angle the current angle of the joint: it says the side when the joint bends to both
     */
    public Solution solve(Vector3f goal, Vector3f pole, float poleAngle, Quaternionf rotation, float angle)
    {
        float distance = goal.length();
        float square = distance / this.unit;
        float open = (float) Math.toDegrees(Math.acos(Math.max(-1F, Math.min(1F, (square * square - this.base) / this.swing))));
        float first = this.fit(this.straight + open);
        float second = this.fit(this.straight - open);
        int branch;
        float solved;

        if (Float.isNaN(first) && Float.isNaN(second))
        {
            /* Out of the limits: as near as they let */
            float min = Math.abs(this.getDistance(this.getMin()) - square);
            float max = Math.abs(this.getDistance(this.getMax()) - square);

            solved = min < max ? this.getMin() : this.getMax();
            branch = this.getBranch(solved);
        }
        else
        {
            branch = Float.isNaN(second) ? 1 : Float.isNaN(first) ? -1 : this.getBranch(angle);
            solved = branch > 0 ? first : second;
        }

        Vector3f end = this.getEnd(solved);

        if (distance < EPS || end.length() < EPS)
        {
            return new Solution(new Quaternionf(rotation), solved);
        }

        return new Solution(this.aim(end, this.getSide(end, branch), new Vector3f(goal).div(distance), pole, poleAngle, rotation), solved);
    }

    private Quaternionf aim(Vector3f end, Vector3f side, Vector3f direction, Vector3f pole, float poleAngle, Quaternionf rotation)
    {
        Vector3f from = new Vector3f(end).normalize();
        Vector3f out = pole == null ? null : across(pole, direction);

        if (out == null)
        {
            Quaternionf swing = new Quaternionf().rotationTo(rotation.transform(new Vector3f(from)), direction);

            out = across(swing.transform(rotation.transform(new Vector3f(side))), direction);
        }

        if (out == null)
        {
            return new Quaternionf(rotation);
        }

        if (poleAngle != 0F)
        {
            out.rotateAxis(poleAngle, direction.x, direction.y, direction.z);
        }

        Matrix3f before = new Matrix3f(from, side, new Vector3f(from).cross(side));
        Matrix3f after = new Matrix3f(direction, out, new Vector3f(direction).cross(out));

        return after.mul(before.transpose()).getNormalizedRotation(new Quaternionf()).normalize();
    }

    /** The side of the joint across the line to the end: a fold takes the end one way, so the joint goes the other. */
    private Vector3f getSide(Vector3f end, int branch)
    {
        Vector3f along = new Vector3f(end).normalize();
        Vector3f side = across(new Vector3f(this.hinge).cross(end).mul(-branch), along);

        /* The end can only be on the hinge with a scale of nothing: any side does */
        return side == null ? across(Math.abs(along.x) < 0.9F ? new Vector3f(1F, 0F, 0F) : new Vector3f(0F, 1F, 0F), along) : side;
    }

    /** Which way the joint folds at an angle: 1 or -1, as its turn. A straight limb folds to where its limits let it. */
    private int getBranch(float angle)
    {
        boolean first = !Float.isNaN(this.fit(this.straight + ROOM));
        boolean second = !Float.isNaN(this.fit(this.straight - ROOM));

        if (first != second)
        {
            return first ? 1 : -1;
        }

        float limited = this.bend.limit(this.component, angle);
        float turn = (float) Math.IEEEremainder(limited - this.straight, 360D);

        if (Math.abs(turn) > EPS)
        {
            return turn > 0F ? 1 : -1;
        }

        return this.bend.isInverted(this.component) ? -1 : 1;
    }

    /** The angle of the joint within its limits that gives a turn, in degrees, or NaN. */
    private float fit(float turn)
    {
        float angle = this.bend.isInverted(this.component) ? -turn : turn;

        for (int i = -1; i <= 1; i++)
        {
            float candidate = angle + 360F * i;

            if (Math.abs(this.clamp(candidate) - candidate) < 0.001F)
            {
                return this.clamp(candidate);
            }
        }

        return Float.NaN;
    }

    private float getDistance(float angle)
    {
        return this.getTurn(angle).transform(new Vector3f(this.lower)).add(this.joint).length();
    }

    private Quaternionf getTurn(float angle)
    {
        float turn = (float) Math.toRadians(this.bend.limit(this.component, angle));

        return new Quaternionf().rotationAxis(turn, this.hinge);
    }

    private float getMin()
    {
        return this.bend.min.get(this.component);
    }

    private float getMax()
    {
        return this.bend.max.get(this.component);
    }

    private static Vector3f across(Vector3f vector, Vector3f axis)
    {
        Vector3f out = new Vector3f(vector).fma(-vector.dot(axis), axis);

        return out.lengthSquared() < EPS * EPS ? null : out.normalize();
    }
}
