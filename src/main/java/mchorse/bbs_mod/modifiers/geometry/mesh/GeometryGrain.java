package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import java.util.Collection;
import java.util.function.DoubleToLongFunction;

/**
 * How small something that is stuck to the surface of a form can be. Every edge is cut into parts of that size, so in a model with thousands of faces something
 * tiny would need millions of cells in each frame. It goes by the faces at rest and never by what was drawn before, so it is the same in all the frames, and by
 * all of the form, so what goes around a limb or is worn on it has the same. Zero-UI.
 */
public final class GeometryGrain
{
    /** The most cells a form is cut into for it, about. The ones its shape needs are apart. */
    private static final int MAX_CELLS = 262144;
    /** The smallest size, in blocks, and how many times it can be doubled. */
    private static final float SMALLEST = 1F / 256F;
    private static final int DOUBLES = 16;
    /**
     * How many times its size a cell can be: a layer that is a little bigger than the limb it covers is cut as the limb. As the parts are a power of 2, one cell
     * more was twice as many along each side.
     */
    private static final float LOOSE = 1.2F;

    private GeometryGrain()
    {}

    /** @return the size for the faces of a form, in blocks */
    public static float ofMeshes(Collection<GeometryMesh> meshes)
    {
        return of((size) ->
        {
            long cells = 0L;

            for (GeometryMesh mesh : meshes)
            {
                cells += mesh.cells((float) size);
            }

            return cells;
        });
    }

    /** The same for faces that are only known as the boxes they are of. */
    public static float ofBoxes(Collection<AABB> boxes)
    {
        return of((size) ->
        {
            long cells = 0L;

            for (AABB box : boxes)
            {
                long x = cuts((float) box.w, (float) size, GeometryMesh.MAX_PARTS);
                long y = cuts((float) box.h, (float) size, GeometryMesh.MAX_PARTS);
                long z = cuts((float) box.d, (float) size, GeometryMesh.MAX_PARTS);

                cells += 2L * (x * y + y * z + x * z);
            }

            return cells;
        });
    }

    /** @param cells how many there are with a size */
    private static float of(DoubleToLongFunction cells)
    {
        int most = GeometryDetail.cells(MAX_CELLS);
        float size = SMALLEST;

        for (int i = 0; i < DOUBLES && cells.applyAsLong(size) > most; i++)
        {
            size *= 2F;
        }

        return size;
    }

    /** How many parts of a size an edge needs. */
    public static int parts(float length, float size)
    {
        return (int) Math.ceil(length / size / LOOSE);
    }

    /** How many parts an edge is really cut into for a size. */
    static int cuts(float length, float size, int most)
    {
        return GeometryDriver.partsOf(parts(length, size), 0, most);
    }
}
