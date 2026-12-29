package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.List;

/** The blocks of several faces that were found one by one. Zero-UI. */
final class QuadBlocks implements FaceBlocks
{
    private final List<GeometrySurface.Faces> faces;
    /** The first triangle of each one. */
    private final int[] first;
    private final GeometryKey key = new GeometryKey();

    /** @return all of them as one. Each one has a face of its own */
    static GeometrySurface.Faces join(List<GeometrySurface.Faces> faces)
    {
        int triangles = faces.stream().mapToInt((each) -> each.sources().length).sum();
        float[] rest = new float[triangles * 9];
        float[] positions = new float[rest.length];
        int[] sources = new int[triangles];
        int[] first = new int[faces.size()];
        int face = 0;
        int at = 0;

        for (int i = 0; i < first.length; i++)
        {
            GeometrySurface.Faces each = faces.get(i);

            first[i] = at;
            System.arraycopy(each.rest(), 0, rest, at * 9, each.rest().length);
            System.arraycopy(each.positions(), 0, positions, at * 9, each.positions().length);

            for (int triangle = 0; triangle < each.sources().length; triangle++)
            {
                sources[at + triangle] = face + each.sources()[triangle];
            }

            at += each.sources().length;
            face += each.sources()[each.sources().length - 1] + 1;
        }

        return new GeometrySurface.Faces(rest, positions, sources, faces.stream().allMatch((each) -> each.blocks() == null) ? null : new QuadBlocks(faces, first));
    }

    private QuadBlocks(List<GeometrySurface.Faces> faces, int[] first)
    {
        this.faces = faces;
        this.first = first;

        for (GeometrySurface.Faces each : faces)
        {
            this.key.add(each.blocks() != null);

            if (each.blocks() != null)
            {
                this.key.add(each.blocks().key());
            }
        }
    }

    @Override
    public GeometryBlock at(int triangle, float[] weights)
    {
        int low = 0;
        int high = this.first.length - 1;

        while (low < high)
        {
            int middle = (low + high + 1) >>> 1;

            if (this.first[middle] <= triangle)
            {
                low = middle;
            }
            else
            {
                high = middle - 1;
            }
        }

        FaceBlocks blocks = this.faces.get(low).blocks();

        return blocks == null ? null : blocks.at(triangle - this.first[low], weights);
    }

    @Override
    public GeometryKey key()
    {
        return this.key;
    }
}
