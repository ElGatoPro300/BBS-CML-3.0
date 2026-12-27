package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Where the corners of the triangles of a cut are on the faces they were cut from. It says nothing of where the faces are, so it serves for all the poses. Render thread only. Zero-UI.
 */
public final class CutPlaces
{
    /** The copies of a form share one picture. */
    private static final int MOST_SPOTS = 8;

    /** The face of each triangle. */
    private final int[] faces;
    /** Two for each corner: how far it is from the first corner of the face to the second one, and from that to the third. */
    private final float[] along;
    /** Where the corners are on some pictures, from the one used longest ago to the last. */
    private final Map<HolePicture, int[]> spots = new LinkedHashMap<>(MOST_SPOTS, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<HolePicture, int[]> eldest)
        {
            return this.size() > MOST_SPOTS;
        }
    };

    static float along(float[] weights)
    {
        return weights[1] + weights[2];
    }

    static float down(float[] weights)
    {
        return weights[2] + (weights.length == 4 ? weights[3] : 0F);
    }

    CutPlaces(int[] faces, float[] along)
    {
        this.faces = faces;
        this.along = along;
    }

    int faceOf(int triangle)
    {
        return this.faces[triangle];
    }

    /**
     * @param axis    0 for the way from the first corner of the face to the second one, 1 for the one from that to the third
     * @param weights how much of each corner of the triangle a place is
     */
    float at(int triangle, int axis, float[] weights)
    {
        int first = triangle * 6 + axis;

        return this.along[first] * weights[0] + this.along[first + 2] * weights[1] + this.along[first + 4] * weights[2];
    }

    /**
     * @param picture one with a tile for each face
     * @return where each corner is on it ({@link HolePicture#spot})
     */
    public int[] on(HolePicture picture)
    {
        return this.spots.computeIfAbsent(picture, (key) ->
        {
            int[] spots = new int[this.faces.length * 3];

            for (int i = 0; i < spots.length; i++)
            {
                spots[i] = picture.spot(this.faces[i / 3], this.along[i * 2], this.along[i * 2 + 1]);
            }

            return spots;
        });
    }
}
