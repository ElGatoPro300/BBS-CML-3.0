package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

/**
 * A part of a face that is drawn or left out as one: one cell, or several when something else asks for finer cuts. Zero-UI.
 *
 * @param bone   the one of the first corner of its face
 * @param centre its middle at rest, in the space of the faces of the bone. In a shell, the point of the bone it is in front of
 * @param normal where its face looks at rest, of length 1; zero for one with no area
 * @param rest   where it is when nothing poses it, for a pattern that is stuck to it; {@code null} when {@link BoneDeform#rest} has to find it
 */
public record GeometryBlock(String bone, int piece, int face, int row, int column, Vector3f centre, Vector3f normal, Rest rest)
{
    /** @param point in blocks */
    public record Rest(Vector3f point, Vector3f normal)
    {}

    public GeometryBlock(String bone, int piece, int face, int row, int column, Vector3f centre, Vector3f normal)
    {
        this(bone, piece, face, row, column, centre, normal, null);
    }
}
