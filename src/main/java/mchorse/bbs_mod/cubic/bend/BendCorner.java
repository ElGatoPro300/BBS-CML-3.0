package mchorse.bbs_mod.cubic.bend;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The sharp style of a joint: both halves of the limb stay straight and are cut along the plane between them, as the corner
 * of a frame. Points only slide along the limb to reach that plane, so the faces stay flat. Points are in pixels from the
 * joint, in the axes of the limb.
 */
final class BendCorner
{
    /** How far from the joint the outer side of a right angle reaches, for each pixel of thickness. More closed, it goes back to 1 as in Mine-imator. */
    private static final float RIGHT_ANGLE = (float) Math.sqrt(2D);
    /** How far along the limb the inner side is cut for each pixel of thickness, at most. */
    private static final float MAX_INNER = 1.75F;
    /** The part of the size of the joint whose texture stretches over the outer side of the corner. */
    private static final float STRETCH = 0.25F;
    private static final float EPSILON = 0.00001F;

    private final float size;
    /** Along the limb, toward the half that moves. */
    private final Vector3f along;
    /** Across the limb, toward the outer side of the corner. */
    private final Vector3f across = new Vector3f();
    private final Quaternionf fold = new Quaternionf();
    private final float twist;
    /** How far from the joint the corner is on the outer side, for each pixel of thickness. */
    private final float outer;
    private final float inner;
    /** The plane between the halves, seen from the side: its direction in {@link #along} and {@link #across}. */
    private float planeAlong;
    private float planeAcross;

    /** @param rotation the whole turn of the half that moves */
    BendCorner(BoneBend bend, Matrix4f rotation)
    {
        this.size = bend.getSize();
        this.along = new Vector3f().setComponent(bend.axis, bend.positive ? 1F : -1F);

        Vector3f turned = rotation.transformDirection(new Vector3f(this.along));
        float cos = turned.dot(this.along);
        float sin = this.along.cross(turned, new Vector3f()).length();
        double half = Math.atan2(sin, cos) / 2D;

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
            float slope = (float) Math.tan(half);

            if (closed)
            {
                this.along.cross(whole.x, whole.y, whole.z, this.across).normalize();
            }
            else
            {
                this.across.set(this.along).mul(cos).sub(turned).normalize();
            }

            this.outer = getOuter(half);
            this.inner = Math.min(slope, MAX_INNER);
            this.planeAlong = (float) -Math.sin(half);
            this.planeAcross = (float) -Math.cos(half);
        }
        else
        {
            this.outer = 0F;
            this.inner = 0F;
        }
    }

    /** @param half half of the angle of the fold, in radians */
    private static float getOuter(double half)
    {
        double open = 2D - half * 4D / Math.PI;

        if (open >= 1D)
        {
            return (float) (1D / Math.cos(half));
        }

        open = Math.max(0D, open);

        return 1F + (RIGHT_ANGLE - 1F) * (float) (open * open * open);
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

    /** @return how far the plane cut the point along the limb, toward the half that moves; what is stretched to the plane does not count */
    float transform(Vector3f point)
    {
        float position = this.getPosition(point);
        float distance = Math.abs(position);

        if (this.twist != 0F)
        {
            point.rotateAxis(this.twist * Math.max(0F, Math.min(1F, position / this.size + 0.5F)), this.along.x, this.along.y, this.along.z);
        }

        float side = point.dot(this.across);
        boolean inside = side < 0F;
        float shift = inside ? -side * this.inner : 0F;
        /* Where the end of the half meets the plane. Sliding gets there, unless the corner is cut flat: then it is pushed across too */
        float reach = inside ? side * this.planeAcross - shift * this.planeAlong : -side * this.outer;
        float end = -reach * this.planeAlong;
        float stretched = Math.max(0F, 1F - distance / (this.size * STRETCH));
        float push = (reach * this.planeAcross - side) * (inside ? Math.max(0F, 1F - distance / Math.max(this.size / 2F, shift)) : stretched);
        /* On the inner side the plane only cuts; on the outer one the last bit of the half stretches to it */
        float slid = end > 0F ? Math.max(distance, end) : distance + end * stretched;

        point.fma(position > 0F ? slid - distance : distance - slid, this.along).fma(push, this.across);

        if (position > 0F)
        {
            this.fold.transform(point);
        }

        if (end <= 0F)
        {
            return 0F;
        }

        return position > 0F ? slid - distance : distance - slid;
    }
}
