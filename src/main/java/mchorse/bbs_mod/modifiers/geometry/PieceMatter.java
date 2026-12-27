package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Vector3f;

/** What there is in the box of a part, for who has to know more of it than where it is. The points are in the space of the box. Zero-UI. */
public interface PieceMatter
{
    /** Whether there is something at a point of the box. */
    default boolean isAt(Vector3f point)
    {
        return true;
    }

    /**
     * Chooses a place where there is something.
     *
     * @param pick which of the things in it, 0 to 1
     * @param x    a place of that thing, 0 to 1 along each of its sides
     * @return whether there is any
     */
    default boolean place(AABB box, double pick, float x, float y, float z, Vector3f dest)
    {
        dest.set((float) (box.x + box.w * x), (float) (box.y + box.h * y), (float) (box.z + box.d * z));

        return true;
    }

    /** @return the color of what is at a point, packed RGB, or -1 when it cannot be told */
    int color(Vector3f point);
}
