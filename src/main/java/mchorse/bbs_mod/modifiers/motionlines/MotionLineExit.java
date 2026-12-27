package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Finds out where a line comes out of the piece it starts in, by the boxes of its parts. Zero-UI. */
final class MotionLineExit
{
    /** How many times the way between two points of a line is halved to find the place. */
    private static final int HALVES = 8;
    /** Blocks: something flat has some depth, or nothing would be in it. */
    private static final double DEPTH = 1.0E-3D;

    private final List<GeometryPiece.Part> parts;
    private final Matrix4f[] back;

    MotionLineExit(List<GeometryPiece.Part> parts)
    {
        this.parts = parts;
        this.back = new Matrix4f[parts.size()];

        for (int i = 0; i < this.back.length; i++)
        {
            Matrix4f back = new Matrix4f(parts.get(i).matrix()).invert();

            this.back[i] = back.isFinite() ? back : null;
        }
    }

    /**
     * @param lengths how far each place is along the line, in blocks
     * @return how far along the line it comes out; 0 when it starts outside, and all of it when it never does
     */
    float leaves(Vector3f[] places, float[] lengths)
    {
        Vector3f spare = new Vector3f();

        if (!this.isInside(places[0], spare))
        {
            return 0F;
        }

        for (int i = 1; i < places.length; i++)
        {
            if (this.isInside(places[i], spare))
            {
                continue;
            }

            Vector3f middle = new Vector3f();
            float in = 0F;
            float out = 1F;

            for (int half = 0; half < HALVES; half++)
            {
                float at = (in + out) * 0.5F;

                if (this.isInside(middle.set(places[i - 1]).lerp(places[i], at), spare))
                {
                    in = at;
                }
                else
                {
                    out = at;
                }
            }

            return lengths[i - 1] + (lengths[i] - lengths[i - 1]) * out;
        }

        return lengths[lengths.length - 1];
    }

    private boolean isInside(Vector3f place, Vector3f spare)
    {
        for (int i = 0; i < this.back.length; i++)
        {
            if (this.back[i] == null)
            {
                continue;
            }

            AABB box = this.parts.get(i).box();

            this.back[i].transformPosition(place, spare);

            if (spare.x >= box.x - DEPTH && spare.x <= box.maxX() + DEPTH && spare.y >= box.y - DEPTH && spare.y <= box.maxY() + DEPTH && spare.z >= box.z - DEPTH && spare.z <= box.maxZ() + DEPTH
                && (this.parts.get(i).matter() == null || this.parts.get(i).matter().isAt(spare)))
            {
                return true;
            }
        }

        return false;
    }
}
