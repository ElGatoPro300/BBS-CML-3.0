package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.LimbSkin;

/**
 * Which triangles of a limb can be seen with the images it is drawn with. The 3D players have a cube for each texel of their outer layer, and in most skins
 * nearly all of them are transparent: cut for a geometry modifier, they were 97 of each 100 cells.
 */
final class SeenFaces
{
    private SeenFaces()
    {}

    /**
     * @param uvs two for each corner of the triangles
     * @return for each triangle whether it can be seen, or {@code null} when all of them can
     */
    static boolean[] ofTriangles(float[] uvs, LimbSkin skin)
    {
        float[] boxes = new float[uvs.length / 6 * 4];

        for (int i = 0; i < boxes.length; i += 4)
        {
            for (int axis = 0; axis < 2; axis++)
            {
                float a = uvs[i / 4 * 6 + axis];
                float b = uvs[i / 4 * 6 + 2 + axis];
                float c = uvs[i / 4 * 6 + 4 + axis];

                boxes[i + axis] = Math.min(a, Math.min(b, c));
                boxes[i + 2 + axis] = Math.max(a, Math.max(b, c));
            }
        }

        return of(boxes, skin);
    }

    /** @param boxes the box of the UV of each triangle, or of the face it was cut from: its least u and v, and its most */
    static boolean[] of(float[] boxes, LimbSkin skin)
    {
        if (!skin.isKnown())
        {
            return null;
        }

        boolean[] seen = new boolean[boxes.length / 4];

        for (int i = 0; i < seen.length; i++)
        {
            seen[i] = !skin.isClear(boxes[i * 4], boxes[i * 4 + 1], boxes[i * 4 + 2], boxes[i * 4 + 3]);
        }

        return seen;
    }
}
