package mchorse.bbs_mod.bobj;

import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

import java.util.Arrays;

/**
 * The alpha of the vertices of a skinned mesh, from the alpha of the bones that deform them. Every vertex carries up
 * to four bones with weights, so a bone cannot be drawn on its own; its alpha reaches the mesh through the weights:
 * {@code alpha(vertex) = sum(weight * alpha(bone)) / sum(weight)}. A vertex shared by two bones gets a mix of both,
 * so a seam fades smoothly and bones that overlap a zone never conflict. Pure Java: the adapter uploads the result.
 */
public final class BOBJVertexAlpha
{
    /** Bone slots per vertex in the compiled data. */
    public static final int SLOTS = 4;

    /** The alpha a mesh with hidden vertices counts as for the soft gate: any translucent value, it only has to keep depth writes off. */
    public static final float HIDDEN_ZONE_ALPHA = 0.5F;

    private BOBJVertexAlpha()
    {}

    /**
     * @param into an array to reuse, or {@code null}
     * @return the alpha of every bone, by bone index
     */
    public static float[] boneAlphas(BOBJArmature armature, float[] into)
    {
        int count = armature.orderedBones.size();
        float[] alphas = into != null && into.length == count ? into : new float[count];

        Arrays.fill(alphas, 1F);

        for (BOBJBone bone : armature.orderedBones)
        {
            if (bone.index >= 0 && bone.index < count)
            {
                alphas[bone.index] = bone.alpha;
            }
        }

        return alphas;
    }

    /** @return whether no bone changes the alpha, so the mesh keeps the alpha of the form and nothing has to be computed */
    public static boolean isNeutral(float[] boneAlphas)
    {
        for (float alpha : boneAlphas)
        {
            if (alpha < 1F)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * @param weights the weight of each slot, {@link #SLOTS} per vertex (zero or negative: unused)
     * @param bones   the bone index of each slot
     * @return the alpha of one vertex; 1 when no bone deforms it, and for a bone index outside the list
     */
    public static float of(float[] weights, int[] bones, int vertex, float[] boneAlphas)
    {
        float sum = 0F;
        float alpha = 0F;

        for (int slot = vertex * SLOTS; slot < vertex * SLOTS + SLOTS; slot++)
        {
            float weight = weights[slot];

            if (weight <= 0F)
            {
                continue;
            }

            int bone = bones[slot];

            sum += weight;
            alpha += weight * (bone >= 0 && bone < boneAlphas.length ? boneAlphas[bone] : 1F);
        }

        if (sum <= 0F)
        {
            return 1F;
        }

        return Math.max(0F, Math.min(1F, alpha / sum));
    }

    /** @return the highest alpha among the vertices (0 for none) */
    public static float highest(float[] vertexAlphas)
    {
        float highest = 0F;

        for (float alpha : vertexAlphas)
        {
            highest = Math.max(highest, alpha);
        }

        return highest;
    }

    /** @return the lowest alpha among the vertices that are not hidden (1 when none is translucent or every vertex is hidden) */
    public static float lowestVisible(float[] vertexAlphas)
    {
        float lowest = 1F;

        for (float alpha : vertexAlphas)
        {
            if (alpha > SoftOpacityPolicy.MIN_VISIBLE)
            {
                lowest = Math.min(lowest, alpha);
            }
        }

        return lowest;
    }

    /**
     * The alpha the soft gate decides with. Vertices that are hidden are not skipped by the draw, they are drawn with
     * alpha 0, and in a draw that writes depth they would punch holes in what is behind: a mesh with hidden vertices
     * therefore counts as translucent.
     *
     * @param lowest        the lowest alpha of all vertices
     * @param lowestVisible the lowest alpha of the visible ones
     */
    public static float gateAlpha(float lowest, float lowestVisible)
    {
        if (lowest > SoftOpacityPolicy.MIN_VISIBLE)
        {
            return lowest;
        }

        return Math.min(lowestVisible, HIDDEN_ZONE_ALPHA);
    }

    /**
     * Fills the alpha of every vertex.
     *
     * @param out one entry per vertex
     * @return the lowest alpha of the mesh (1 when nothing is translucent); a bone that deforms no vertex does not count
     */
    public static float fill(float[] weights, int[] bones, float[] boneAlphas, float[] out)
    {
        float lowest = 1F;

        for (int vertex = 0; vertex < out.length; vertex++)
        {
            out[vertex] = of(weights, bones, vertex, boneAlphas);
            lowest = Math.min(lowest, out[vertex]);
        }

        return lowest;
    }
}
