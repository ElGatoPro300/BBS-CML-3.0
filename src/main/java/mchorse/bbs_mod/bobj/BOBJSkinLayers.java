package mchorse.bbs_mod.bobj;

/**
 * The order of the triangles of a mesh that wears a player skin. The outer layer of the skin (hat, jacket, sleeves, trousers) wraps
 * the base one, and both are in one draw that writes depth: a translucent pixel of the outer layer drawn first leaves the base behind it
 * undrawn, and the world shows through the limb. The files of the emoticons mix both layers, so the base goes first. Pure Java.
 */
public final class BOBJSkinLayers
{
    /** The outer layer in the 64x64 layout of a skin, as minimum and maximum U and V: hat, jacket, right sleeve, right trouser, left trouser, left sleeve. */
    private static final float[][] OUTER = {{32F, 0F, 64F, 16F}, {16F, 32F, 40F, 48F}, {40F, 32F, 56F, 48F}, {0F, 32F, 16F, 48F}, {0F, 48F, 16F, 64F}, {48F, 48F, 64F, 64F}};
    private static final float SKIN_SIZE = 64F;

    private BOBJSkinLayers()
    {}

    /**
     * @return the mesh with the triangles of the base layer before the ones of the outer layer, which go limb by limb; the same
     *         mesh when it does not wear a skin with both layers (one has as many triangles in each)
     */
    public static BOBJLoader.CompiledData baseFirst(BOBJLoader.CompiledData data)
    {
        int triangles = data.texData.length / 6;
        int[] parts = new int[triangles];
        int[] sizes = new int[OUTER.length + 1];

        for (int i = 0; i < triangles; i++)
        {
            parts[i] = part(data.texData, i);
            sizes[parts[i]] += 1;
        }

        if (triangles == 0 || sizes[0] * 2 != triangles)
        {
            return data;
        }

        int[] order = new int[triangles];
        int next = 0;

        for (int part = 0; part < sizes.length; part++)
        {
            for (int i = 0; i < triangles; i++)
            {
                if (parts[i] == part)
                {
                    order[next++] = i;
                }
            }
        }

        float[] positions = new float[data.posData.length];
        float[] textures = new float[data.texData.length];
        float[] normals = new float[data.normData.length];
        float[] weights = new float[data.weightData.length];
        int[] bones = new int[data.boneIndexData.length];

        for (int i = 0; i < triangles; i++)
        {
            copy(data.posData, positions, order[i], i, 9);
            copy(data.texData, textures, order[i], i, 6);
            copy(data.normData, normals, order[i], i, 9);
            copy(data.weightData, weights, order[i], i, 3 * BOBJVertexAlpha.SLOTS);
            copy(data.boneIndexData, bones, order[i], i, 3 * BOBJVertexAlpha.SLOTS);
        }

        BOBJLoader.CompiledData sorted = new BOBJLoader.CompiledData(positions, textures, normals, weights, bones, data.indexData, data.mesh);

        sorted.outerLayer = sizes[0] * 3;

        return sorted;
    }

    private static void copy(Object from, Object to, int source, int target, int size)
    {
        System.arraycopy(from, source * size, to, target * size, size);
    }

    /** @return the part of the outer layer the center of a triangle is on, from 1; 0 for the base layer */
    private static int part(float[] textures, int triangle)
    {
        int i = triangle * 6;
        float u = (textures[i] + textures[i + 2] + textures[i + 4]) / 3F * SKIN_SIZE;
        float v = (textures[i + 1] + textures[i + 3] + textures[i + 5]) / 3F * SKIN_SIZE;

        for (int part = 0; part < OUTER.length; part++)
        {
            float[] area = OUTER[part];

            if (u >= area[0] && v >= area[1] && u < area[2] && v < area[3])
            {
                return part + 1;
            }
        }

        return 0;
    }
}
