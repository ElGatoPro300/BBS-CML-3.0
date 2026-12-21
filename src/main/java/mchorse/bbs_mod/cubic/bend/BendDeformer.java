package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Turns the points of a limb around its joint for one angle of a {@link BoneBend}. Points are in pixels from the pivot of
 * the bone. It keeps scratch objects, so an instance belongs to one thread.
 */
public final class BendDeformer
{
    private final BoneBend bend;
    private final Vector3f angles = new Vector3f();
    private final boolean active;

    private final Vector3f joint = new Vector3f();
    private final Vector3f degrees = new Vector3f();
    private final Matrix4f rotation = new Matrix4f();

    /** @param angle the angle of the pose in degrees, added to the rest angle */
    public BendDeformer(BoneBend bend, Vector3f angle)
    {
        Vector3f limited = new Vector3f();

        this.bend = bend;
        this.joint.setComponent(bend.axis, bend.offset);

        for (int i = 0; i < 3; i++)
        {
            if (bend.isEnabled(i))
            {
                this.angles.setComponent(i, bend.rest.get(i) + angle.get(i));
                limited.setComponent(i, bend.limit(i, this.angles.get(i)));
            }
        }

        this.active = limited.lengthSquared() > 0.000001F;
    }

    public boolean isActive()
    {
        return this.active;
    }

    /** Bends a point of the limb, in place. */
    public Vector3f apply(Vector3f point)
    {
        return this.active ? this.turn(point, this.getWeight(point.get(this.bend.axis))) : point;
    }

    /** Turns a point with the whole angle, in place: for what is attached to the half that moves. */
    public Vector3f applyFull(Vector3f point)
    {
        return this.active ? this.turn(point, 1F) : point;
    }

    /** The turn of every point at a position along the axis of the limb. */
    public Matrix4f getMatrix(float position, Matrix4f matrix)
    {
        return this.active ? this.getTurn(this.getWeight(position), matrix) : matrix.identity();
    }

    /** The turn of what is attached to the half that moves. */
    public Matrix4f getFullMatrix(Matrix4f matrix)
    {
        return this.active ? this.getTurn(1F, matrix) : matrix.identity();
    }

    private Matrix4f getTurn(float weight, Matrix4f matrix)
    {
        this.setRotation(weight);

        return matrix.translation(this.joint).mul(this.rotation).translate(-this.joint.x, -this.joint.y, -this.joint.z);
    }

    /** How much of the angle a point takes, from 0 in the half that stays to 1 in the one that moves. */
    private float getWeight(float position)
    {
        float weight = (position - this.bend.offset) / this.bend.getSize() + 0.5F;

        weight = Math.max(0F, Math.min(1F, weight));

        return this.bend.positive ? weight : 1F - weight;
    }

    private Vector3f turn(Vector3f point, float weight)
    {
        this.setRotation(weight);

        return this.rotation.transformPosition(point.sub(this.joint)).add(this.joint);
    }

    private void setRotation(float weight)
    {
        /* A twist (Y) is even along the zone, a fold (X and Z) gathers at the middle, as in Mine-imator */
        float eased = weight < 0.5F
            ? 16F * weight * weight * weight * weight * weight
            : 1F - (float) Math.pow(-2F * weight + 2F, 5D) / 2F;

        this.degrees.set(this.angles).mul(eased, weight, eased);

        for (int i = 0; i < 3; i++)
        {
            /* Limits that leave out the zero do not move the half that stays */
            if (this.degrees.get(i) != 0F)
            {
                this.degrees.setComponent(i, this.bend.limit(i, this.degrees.get(i)));
            }
        }

        this.rotation.identity()
            .rotateY(MathUtils.toRad(this.degrees.y))
            .rotateX(MathUtils.toRad(this.degrees.x))
            .rotateZ(MathUtils.toRad(this.degrees.z));
    }
}
