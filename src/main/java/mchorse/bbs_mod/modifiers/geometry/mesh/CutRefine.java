package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Math;

import java.util.Arrays;

/**
 * A fine cut of a mesh over a coarse one of the same mesh. The blocks of a dissolve need many small cells, and the shape does not: only the points of the coarse cut are moved, and the ones of
 * the fine one are where those leave the face. So something that dissolves has the very same shape as when it does not. It is made once for each pair of cuts. Zero-UI.
 *
 * <p>A point on an edge goes by the two of the coarse cut it is between along that edge, whatever face looks at it, so nothing opens between two faces.</p>
 */
final class CutRefine
{
    /** The most points of the coarse cut a fine one goes by: two for each corner of a cell. */
    private static final int MOST = 8;

    /** The mixes of one of the two kinds: the ones of an index go from its start to the one of the next index. */
    private static final class Mixes
    {
        private final int[] start;
        private int[] from = new int[64];
        private float[] weights = new float[64];
        private int size;

        private Mixes(int count)
        {
            this.start = new int[count + 1];
        }

        private void add(int from, float weight)
        {
            if (this.size == this.from.length)
            {
                this.from = Arrays.copyOf(this.from, this.size * 2);
                this.weights = Arrays.copyOf(this.weights, this.size * 2);
            }

            this.from[this.size] = from * 3;
            this.weights[this.size] = weight;
            this.size += 1;
        }

        /** Writes three numbers for an index. */
        private void write(float[] values, int index, float[] out)
        {
            float x = 0F;
            float y = 0F;
            float z = 0F;

            for (int i = this.start[index]; i < this.start[index + 1]; i++)
            {
                int at = this.from[i];
                float weight = this.weights[i];

                x += values[at] * weight;
                y += values[at + 1] * weight;
                z += values[at + 2] * weight;
            }

            out[index * 3] = x;
            out[index * 3 + 1] = y;
            out[index * 3 + 2] = z;
        }
    }

    private final CutMesh coarse;
    private final Mixes places;
    private final Mixes normals;
    /** The points of the coarse cut the last point that was looked at goes by, and how much of each. */
    private final int[] points = new int[MOST];
    private final float[] weights = new float[MOST];
    private int count;

    CutRefine(CutMesh fine, CutMesh coarse)
    {
        this.coarse = coarse;
        this.places = new Mixes(fine.places().size());
        this.normals = new Mixes(fine.normals().size());

        int[] placePoints = new int[fine.places().size()];
        int[] normalPoints = new int[fine.normals().size()];
        int[] faces = new int[fine.pointCount()];

        Arrays.fill(placePoints, -1);
        Arrays.fill(normalPoints, -1);

        for (int cell = 0; cell < fine.cellCount(); cell++)
        {
            for (int point : fine.pointsOf(cell))
            {
                faces[point] = fine.faceOf(cell);
                placePoints[fine.placeOf(point)] = placePoints[fine.placeOf(point)] < 0 ? point : placePoints[fine.placeOf(point)];
                normalPoints[fine.normalOf(point)] = normalPoints[fine.normalOf(point)] < 0 ? point : normalPoints[fine.normalOf(point)];
            }
        }

        this.fill(this.places, placePoints, faces, fine, true);
        this.fill(this.normals, normalPoints, faces, fine, false);
    }

    /** @param points one of the fine cut for each index, or -1 */
    private void fill(Mixes mixes, int[] points, int[] faces, CutMesh fine, boolean places)
    {
        for (int i = 0; i < points.length; i++)
        {
            if (points[i] >= 0)
            {
                this.find(faces[points[i]], fine.weightsOf(points[i]));

                for (int k = 0; k < this.count; k++)
                {
                    mixes.add(places ? this.coarse.placeOf(this.points[k]) : this.coarse.normalOf(this.points[k]), this.weights[k]);
                }
            }

            mixes.start[i + 1] = mixes.size;
        }
    }

    CutMesh coarse()
    {
        return this.coarse;
    }

    /**
     * @param positions of the places of the coarse cut
     * @param out       gets the ones of the fine cut
     * @param indices   the ones that are wanted, or {@code null} for all of them
     */
    void places(float[] positions, float[] out, int[] indices)
    {
        int count = indices == null ? out.length / 3 : indices.length;

        MeshWork.run(count, (from, end) ->
        {
            for (int i = from; i < end; i++)
            {
                this.places.write(positions, indices == null ? i : indices[i], out);
            }
        });
    }

    /** The same for the normals, which are left with a length of 1. */
    void normals(float[] normals, float[] out, int[] indices)
    {
        MeshWork.run(indices == null ? out.length / 3 : indices.length, (from, end) -> this.normals(normals, out, indices, from, end));
    }

    private void normals(float[] normals, float[] out, int[] indices, int first, int end)
    {
        for (int i = first; i < end; i++)
        {
            int index = indices == null ? i : indices[i];

            this.normals.write(normals, index, out);

            int at = index * 3;
            float length = Math.sqrt(out[at] * out[at] + out[at + 1] * out[at + 1] + out[at + 2] * out[at + 2]);

            if (length > 0F && this.normals.start[index + 1] - this.normals.start[index] > 1)
            {
                out[at] /= length;
                out[at + 1] /= length;
                out[at + 2] /= length;
            }
        }
    }

    /** @param mix how much of each corner of the face the point is */
    private void find(int face, float[] mix)
    {
        FaceGrid grid = this.coarse.gridOf(face);
        int[] corners = grid.corners();
        float down = grid.isTriangle() ? 1F - mix[corners[0]] : mix[corners[2]] + mix[corners[3]];
        float along = grid.isTriangle() ? down > 0F ? mix[corners[2]] / down : 0F : mix[corners[1]] + mix[corners[2]];
        float atRow = clamp(down) * grid.rows();
        float atColumn = clamp(along) * grid.columns();
        int row = Math.min(grid.rows() - 1, (int) atRow);
        int column = Math.min(grid.columns() - 1, (int) atColumn);
        float partRow = atRow - row;
        float partColumn = atColumn - column;

        this.count = 0;
        this.corner(face, grid, row, column, (1F - partRow) * (1F - partColumn));
        this.corner(face, grid, row, column + 1, (1F - partRow) * partColumn);
        this.corner(face, grid, row + 1, column + 1, partRow * partColumn);
        this.corner(face, grid, row + 1, column, partRow * (1F - partColumn));
    }

    private static float clamp(float part)
    {
        return Math.max(0F, Math.min(1F, part));
    }

    /** Adds a point of the grid. An edge can have fewer points than its side of the grid. */
    private void corner(int face, FaceGrid grid, int row, int column, float weight)
    {
        int rows = grid.rows();
        int columns = grid.columns();

        if (!(weight > 0F))
        {
            return;
        }

        if (row == 0 && grid.isTriangle())
        {
            this.add(face, 0, 0, weight);
        }
        else if (row == 0 || row == rows)
        {
            int apart = columns / grid.parts()[grid.corners()[row == 0 ? 0 : 2]];
            int from = column / apart * apart;
            float part = (float) (column - from) / apart;

            this.add(face, row, from, weight * (1F - part));
            this.add(face, row, Math.min(columns, from + apart), weight * part);
        }
        else if (column == 0 || column == columns)
        {
            int apart = rows / grid.parts()[grid.corners()[column == 0 ? 3 : 1]];
            int from = row / apart * apart;
            float part = (float) (row - from) / apart;

            this.add(face, from, column, weight * (1F - part));
            this.add(face, Math.min(rows, from + apart), column, weight * part);
        }
        else
        {
            this.add(face, row, column, weight);
        }
    }

    private void add(int face, int row, int column, float weight)
    {
        if (!(weight > 0F))
        {
            return;
        }

        int point = this.coarse.pointAt(face, row, row == 0 && this.coarse.gridOf(face).isTriangle() ? 0 : column);

        for (int i = 0; i < this.count; i++)
        {
            if (this.points[i] == point)
            {
                this.weights[i] += weight;

                return;
            }
        }

        this.points[this.count] = point;
        this.weights[this.count] = weight;
        this.count += 1;
    }
}
