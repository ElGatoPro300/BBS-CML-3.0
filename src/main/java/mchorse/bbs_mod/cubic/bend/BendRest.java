package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The way back of a {@link BendDeformer}: where a point of a bent limb, or of what is worn over it, would be with the limb straight. Near a sharp corner it is a
 * little off, as the points there were slid along the limb. As the deformer, an instance belongs to one thread.
 */
public final class BendRest implements GeometryPiece.Part.Rest
{
    /** Halvings of the zone that curves to find the turn of a point in it. */
    private static final int STEPS = 14;

    private final BoneBend bend;
    private final BendDeformer deformer;
    /** Of the bone, in pixels. */
    private final Vector3f pivot;
    /** From the axes of the vertices to the ones of the limb, for the half that stays and for the one that moves. */
    private final Matrix4f still;
    private final Matrix4f moved;
    private final Matrix4f turn = new Matrix4f();
    private final Vector3f spare = new Vector3f();

    public BendRest(BoneBend bend, BendDeformer deformer, Vector3f pivot)
    {
        this.bend = bend;
        this.deformer = deformer;
        this.pivot = new Vector3f(pivot);
        this.still = this.back(-bend.getSize(), new Matrix4f());
        this.moved = this.back(bend.getSize(), new Matrix4f());
    }

    /** @param distance from the joint, along the limb and toward the half that moves */
    private Matrix4f back(float distance, Matrix4f matrix)
    {
        return this.deformer.getMatrix(this.bend.offset + (this.bend.positive ? distance : -distance), matrix).invert();
    }

    /** @return how far from the joint a point is, along the limb and toward the half that moves */
    private float distance(Matrix4f back, Vector3f point)
    {
        float distance = back.transformPosition(point, this.spare).get(this.bend.axis) - this.bend.offset;

        return this.bend.positive ? distance : -distance;
    }

    /** Takes a point back, and the direction the surface faces there, both in the space of the vertices of the model (blocks). They are changed in place. */
    @Override
    public void apply(Vector3f point, Vector3f normal)
    {
        point.mul(16F).sub(this.pivot);

        float distance = this.distanceOf(point);

        this.back(distance, this.turn).transformPosition(point);
        this.bend.frame.transform(point).add(this.pivot).div(16F);

        if (normal != null)
        {
            this.bend.frame.transform(this.turn.transformDirection(normal));
        }
    }

    @Override
    public void undo(Vector3f point)
    {
        this.deformer.transform(point.mul(16F).sub(this.pivot)).add(this.pivot).div(16F);
    }

    private float distanceOf(Vector3f point)
    {
        float still = this.distance(this.still, point);
        float moved = this.distance(this.moved, point);
        float half = this.bend.getSize() / 2F;
        /* The plane in the middle of the fold is as far from both halves */
        boolean isStill = still + moved < 0F;

        if (this.deformer.isSharp() || (isStill ? still <= -half : moved >= half))
        {
            return isStill ? still : moved;
        }

        float low = -half;
        float high = half;

        for (int i = 0; i < STEPS; i++)
        {
            float middle = (low + high) / 2F;

            if (this.distance(this.back(middle, this.turn), point) > middle)
            {
                low = middle;
            }
            else
            {
                high = middle;
            }
        }

        return (low + high) / 2F;
    }
}
