package mchorse.bbs_mod.cubic.bend;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Bends quads that are worn on a limb (its armor) with its joint. Each quad is cut into strips along the limb, which stay
 * quads with the texture straight on them. A vertex has five floats: x, y, z in the space of the armor, u and v.
 */
public final class BendStrips
{
    public static final int VERTEX = 5;
    public static final int QUAD = VERTEX * 4;

    private static final float EPSILON = 0.001F;

    private final BoneBend joint;
    private final BendDeformer deformer;
    private final float[] planes;
    private final Matrix4f toLimb;
    private final Matrix4f fromLimb;

    /**
     * @param toLimb from the space of the armor to where it is on the straight limb, in pixels from the pivot of the limb and in
     *     the axes of its vertices
     * @param fromLimb from there, once bent, back to the space of the armor
     */
    public BendStrips(BoneBend joint, BendDeformer deformer, Matrix4f toLimb, Matrix4f fromLimb)
    {
        this.joint = joint;
        this.deformer = deformer;
        this.planes = BendMesh.getPlanes(joint);
        this.toLimb = toLimb;
        this.fromLimb = fromLimb;
    }

    /** @return the quads cut and bent, each strip with the order of the corners of its quad */
    public float[] bend(float[] quads)
    {
        List<float[]> strips = new ArrayList<>();
        List<float[]> bounds = new ArrayList<>();

        for (int i = 0; i < quads.length; i += QUAD)
        {
            this.cut(quads, i, strips);

            float[] bound = getBounds(quads, i);

            while (bounds.size() < strips.size())
            {
                bounds.add(bound);
            }
        }

        float[] bent = new float[strips.size() * QUAD];

        for (int i = 0; i < strips.size(); i++)
        {
            float[] strip = strips.get(i);
            float[] rest = strip.clone();

            for (int corner = 0; corner < 4; corner++)
            {
                this.move(strip, corner * VERTEX);

                if (this.deformer.getCut() != 0F)
                {
                    this.slide(strip, rest, bounds.get(i), corner, this.deformer.getCut());
                }
            }

            System.arraycopy(strip, 0, bent, i * QUAD, QUAD);
        }

        return bent;
    }

    /** The smallest u and v of a quad, then the biggest. */
    private static float[] getBounds(float[] quads, int at)
    {
        float[] bounds = {quads[at + 3], quads[at + 4], quads[at + 3], quads[at + 4]};

        for (int i = at; i < at + QUAD; i += VERTEX)
        {
            for (int j = 0; j < 2; j++)
            {
                bounds[j] = Math.min(bounds[j], quads[i + 3 + j]);
                bounds[j + 2] = Math.max(bounds[j + 2], quads[i + 3 + j]);
            }
        }

        return bounds;
    }

    private void cut(float[] quads, int at, List<float[]> strips)
    {
        float[] along = new float[4];

        for (int i = 0; i < 4; i++)
        {
            along[i] = this.getPosition(quads, at + i * VERTEX);
        }

        /* The strips go from the side of the first two corners to the one of the last two, starting at the corner that makes it so */
        float forward = Math.abs(along[2] + along[3] - along[0] - along[1]);
        float sideways = Math.abs(along[3] + along[0] - along[1] - along[2]);
        int first = forward >= sideways ? 0 : 1;
        int second = (first + 1) % 4;
        int third = (first + 2) % 4;
        int fourth = (first + 3) % 4;
        float from = (along[first] + along[second]) / 2F;
        float to = (along[third] + along[fourth]) / 2F;
        float last = 0F;

        if (Math.abs(to - from) > EPSILON)
        {
            for (int i = 0; i < this.planes.length; i++)
            {
                float plane = this.planes[to > from ? i : this.planes.length - 1 - i];
                float next = (plane - from) / (to - from);

                if (next > last + EPSILON && next < 1F - EPSILON)
                {
                    strips.add(strip(quads, at, first, second, third, fourth, last, next));
                    last = next;
                }
            }
        }

        strips.add(strip(quads, at, first, second, third, fourth, last, 1F));
    }

    private static float[] strip(float[] quads, int at, int first, int second, int third, int fourth, float from, float to)
    {
        float[] strip = new float[QUAD];

        for (int i = 0; i < VERTEX; i++)
        {
            float a = quads[at + first * VERTEX + i];
            float b = quads[at + second * VERTEX + i];
            float c = quads[at + third * VERTEX + i];
            float d = quads[at + fourth * VERTEX + i];

            strip[i] = a + (d - a) * from;
            strip[VERTEX + i] = b + (c - b) * from;
            strip[VERTEX * 2 + i] = b + (c - b) * to;
            strip[VERTEX * 3 + i] = a + (d - a) * to;
        }

        return strip;
    }

    /** Moves the texture of a corner that was cut, along the side of its strip that goes along the limb and not past its quad. */
    private void slide(float[] strip, float[] rest, float[] bounds, int corner, float distance)
    {
        /* The first corner is across from the last one, and the second from the third */
        int at = corner * VERTEX;
        int across = (3 - corner) * VERTEX;
        float length = this.getPosition(rest, across) - this.getPosition(rest, at);

        if (Math.abs(length) < EPSILON)
        {
            return;
        }

        for (int i = 0; i < 2; i++)
        {
            float from = rest[at + 3 + i];
            float moved = from + (rest[across + 3 + i] - from) * distance / length;

            strip[at + 3 + i] = Math.max(bounds[i], Math.min(bounds[i + 2], moved));
        }
    }

    private float getPosition(float[] vertices, int at)
    {
        Vector3f point = this.toLimb.transformPosition(vertices[at], vertices[at + 1], vertices[at + 2], new Vector3f());

        return this.joint.frame.transformInverse(point).get(this.joint.axis);
    }

    private void move(float[] vertices, int at)
    {
        Vector3f point = this.toLimb.transformPosition(vertices[at], vertices[at + 1], vertices[at + 2], new Vector3f());

        this.fromLimb.transformPosition(this.deformer.transform(point));

        vertices[at] = point.x;
        vertices[at + 1] = point.y;
        vertices[at + 2] = point.z;
    }
}
