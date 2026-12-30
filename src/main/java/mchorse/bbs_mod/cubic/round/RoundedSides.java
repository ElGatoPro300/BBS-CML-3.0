package mchorse.bbs_mod.cubic.round;

import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The faces of the sides of the boxes that were rounded last. The same boxes are drawn in each frame, so they are only worked out once. */
final class RoundedSides
{
    private static final int MOST = 4096;
    /** Parts of a unit the sizes are told apart in: where the camera is changes them a little. */
    private static final float SNAP = 16384F;

    private static final Map<Key, List<CubeRounding.Point[]>> SIDES = new LinkedHashMap<>(256, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, List<CubeRounding.Point[]>> eldest)
        {
            return this.size() > MOST;
        }
    };

    /**
     * @param sharp   the sides that are sharp, a bit for each one
     * @param side    the one whose faces these are, or -1 for none
     * @param corners the first, the second and the last corner of the side, three bits for each one
     */
    private record Key(float x, float y, float z, float radius, int segments, int sharp, int side, int corners)
    {}

    private RoundedSides()
    {}

    static float snap(float size)
    {
        return Math.round(size * SNAP) / SNAP;
    }

    /** @return the faces, that are read and never changed; empty when there is nothing to round */
    static synchronized List<CubeRounding.Point[]> of(Vector3f size, float radius, int segments, boolean[] sharp, int side, int a, int b, int d)
    {
        int bits = 0;

        for (int i = 0; i < sharp.length; i++)
        {
            bits |= sharp[i] ? 1 << i : 0;
        }

        return SIDES.computeIfAbsent(new Key(size.x, size.y, size.z, radius, segments, bits, side, a | b << 3 | d << 6), (key) ->
        {
            CubeRounding rounding = CubeRounding.of(new Vector3f(), size, radius, segments, sharp);

            return rounding == null ? List.of() : rounding.face(corner(size, a), corner(size, b), corner(size, d), side);
        });
    }

    static Vector3f corner(Vector3f size, int bits)
    {
        return new Vector3f((bits & 1) == 0 ? 0F : size.x, (bits & 2) == 0 ? 0F : size.y, (bits & 4) == 0 ? 0F : size.z);
    }
}
