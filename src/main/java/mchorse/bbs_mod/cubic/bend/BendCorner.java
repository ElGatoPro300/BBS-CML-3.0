package mchorse.bbs_mod.cubic.bend;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The sharp style of a joint, as the blocky one of Mine-imator: both halves of the limb stay straight until the last bit before
 * the joint, and there they go straight to a section in the middle, turned by half of the fold and wider so the corner is not
 * pinched. The halves go into each other on the inner side, so the texture of neither is squeezed. Points are in pixels from the
 * joint, in the axes of the limb.
 */
final class BendCorner
{
    /** How long the bit of each half that goes to the middle section is. */
    static final float LENGTH = 0.5F;
    /** How much wider the middle section is at a right angle. */
    private static final float WIDER = 0.4F;
    /** How much bigger the half that moves is, so its faces win where both halves are at the same place. */
    private static final float BIGGER = 0.005F;
    private static final float EPSILON = 0.00001F;

    private final float size;
    /** Along the limb, toward the half that moves. */
    private final Vector3f along;
    /** Across the limb, toward the outer side of the corner. */
    private final Vector3f across = new Vector3f();
    private final Quaternionf fold = new Quaternionf();
    /** Half of the fold, the turn of the middle section. */
    private final Quaternionf half = new Quaternionf();
    private final float twist;
    /** How much wider the middle section is, along {@link #across}. */
    private final float wider;

    /** @param rotation the whole turn of the half that moves */
    BendCorner(BoneBend bend, Matrix4f rotation)
    {
        this.size = bend.getSize();
        this.along = new Vector3f().setComponent(bend.axis, bend.positive ? 1F : -1F);

        Vector3f turned = rotation.transformDirection(new Vector3f(this.along));
        float cos = turned.dot(this.along);
        float sin = this.along.cross(turned, new Vector3f()).length();

        Quaternionf whole = rotation.getNormalizedRotation(new Quaternionf());
        boolean closed = sin <= EPSILON && cos < 0F;

        if (closed)
        {
            /* Folded onto itself: the ends do not tell the side, but such a turn is all around one axis across the limb */
            this.fold.set(whole);
        }
        else
        {
            this.fold.rotationTo(this.along, turned);
        }

        /* What is left of the turn without the fold is a twist around the limb */
        Quaternionf rest = this.fold.conjugate(new Quaternionf()).mul(whole);
        float twist = 2F * (float) Math.atan2(this.along.dot(rest.x, rest.y, rest.z), rest.w);

        this.twist = (float) Math.IEEEremainder(twist, Math.PI * 2D);

        if (sin > EPSILON || closed)
        {
            if (closed)
            {
                this.along.cross(whole.x, whole.y, whole.z, this.across).normalize();
            }
            else
            {
                this.across.set(this.along).mul(cos).sub(turned).normalize();
            }

            this.wider = getWider((float) Math.toDegrees(Math.atan2(sin, cos)));
        }
        else
        {
            this.wider = 0F;
        }

        this.half.slerp(this.fold, 0.5F);
    }

    /** @param angle of the fold, from 0 to 180: past a right angle the corner goes back in */
    private static float getWider(float angle)
    {
        float closed = Math.min(angle, 180F - angle) / 90F;

        return WIDER * closed * closed * closed;
    }

    /** The turn of the half a position is in, with the twist it has there. */
    Quaternionf getTurn(float position, Quaternionf turn)
    {
        float weight = Math.max(0F, Math.min(1F, position / this.size + 0.5F));

        turn.rotationAxis(this.twist * weight, this.along);

        return position > 0F ? turn.premul(this.fold) : turn;
    }

    /** @param position where the point is along the limb, toward the half that moves */
    float getPosition(Vector3f point)
    {
        return point.dot(this.along);
    }

    void transform(Vector3f point)
    {
        float position = this.getPosition(point);

        if (this.twist != 0F)
        {
            point.rotateAxis(this.twist * Math.max(0F, Math.min(1F, position / this.size + 0.5F)), this.along.x, this.along.y, this.along.z);
        }

        float distance = Math.abs(position);

        if (distance >= LENGTH)
        {
            this.turn(point, position);

            return;
        }

        /* From the end of the straight part of its half, straight to the middle section */
        Vector3f middle = new Vector3f(point).fma(-position, this.along);

        middle.fma(middle.dot(this.across) * this.wider, this.across).mul(1F + BIGGER / 2F);
        this.half.transform(middle);

        this.turn(point.fma(Math.copySign(LENGTH, position) - position, this.along), position);
        point.lerp(middle, 1F - distance / LENGTH);
    }

    /** Moves a point with the half it is in. */
    private void turn(Vector3f point, float position)
    {
        if (position > 0F)
        {
            this.fold.transform(point.mul(1F + BIGGER));
        }
    }
}
