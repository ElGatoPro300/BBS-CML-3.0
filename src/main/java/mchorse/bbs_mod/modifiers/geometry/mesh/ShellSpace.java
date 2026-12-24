package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Vector3f;

/**
 * Where a shell is: around a box, at the same distance on every side. It tells which point of the bone each one of the shell is in front of. Zero-UI.
 *
 * @param box      the box of the bone, in the space of its faces
 * @param distance how far from it the shell is, in blocks
 */
public record ShellSpace(AABB box, float distance)
{
    private static float inside(float value, double min, double size, float distance)
    {
        float half = (float) size * 0.5F;
        float middle = (float) min + half;

        return half + distance > 0F ? middle + (value - middle) * half / (half + distance) : value;
    }

    /** @return an edge of the shell as the one of the box it is in front of */
    GeometryEdge inside(GeometryEdge edge)
    {
        Vector3f a = this.inside(new Vector3f(edge.a()));
        Vector3f b = this.inside(new Vector3f(edge.b()));
        float length = a.distance(b);

        return new GeometryEdge(edge.boneA(), edge.boneB(), a, b, length, GeometryEdge.texelsOf(length, 0F));
    }

    /** Takes a point of the shell to the one of the box, in place. */
    Vector3f inside(Vector3f point)
    {
        return point.set(
            inside(point.x, this.box.x, this.box.w, this.distance),
            inside(point.y, this.box.y, this.box.h, this.distance),
            inside(point.z, this.box.z, this.box.d, this.distance)
        );
    }
}
