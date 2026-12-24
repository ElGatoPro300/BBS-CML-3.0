package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

/**
 * An edge at rest, the same for all the faces that share it, whichever end they start from. Zero-UI.
 *
 * @param a      an end, in the space of the faces
 * @param length in blocks, without the shape keys: the cuts do not change while a face smiles
 * @param texels how many it has of the texture, or how many it would have when that is not known
 */
public record GeometryEdge(String boneA, String boneB, Vector3f a, Vector3f b, float length, float texels)
{
    /** The texels of a block in what the game draws. */
    public static final float TEXELS = 16F;
    /** A layer of clothes has a few texels less than its size says. Further than this it is not a texture of whole pixels, and they say nothing. */
    private static final float MIN_RATIO = 0.6F;
    private static final float MAX_RATIO = 1.5F;

    /** @param texels the ones it has, or 0 when that is not known */
    static float texelsOf(float length, float texels)
    {
        float whole = length * TEXELS;

        return texels >= whole * MIN_RATIO && texels <= whole * MAX_RATIO ? texels : whole;
    }
}
