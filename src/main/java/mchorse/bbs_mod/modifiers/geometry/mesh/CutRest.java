package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.IntPredicate;

/** A mesh with one of its cuts, before anything is moved: where its points are, how they are lit and where they are on the texture. Zero-UI. */
final class CutRest
{
    private final GeometryMesh mesh;
    private final CutMesh cut;
    /** Three for each place. */
    private final float[] positions;
    /** Three for each normal. */
    private final float[] normals;
    /** Two for each point. */
    private final float[] uvs;
    /** The cell each normal is measured with, and the normal as seen from there: it is not the way the cells face when they are lit as if they were round. */
    private int[] measured;
    private float[] leaning;
    private List<GeometryCell> cells;
    /** The ones that were asked for last. */
    private CutBlocks blocks;
    private int[] quads;
    /** All the cells written at rest: only where they are and how they are lit changes from one pose to another. With it, the place and the normal of each corner. */
    private Written whole;
    /** Whether it was written before: a limb that bends has another one in each frame, which is not worth it. */
    private boolean written;

    /**
     * Some cells written at rest.
     *
     * @param places  where the place of each corner is, and the same for its normal
     */
    private record Written(DeformedMesh mesh, int[] places, int[] normals)
    {}

    /** A mix of two lights is shorter than them. */
    private static void normalize(float[] values, int at)
    {
        float length = (float) Math.sqrt(values[at] * values[at] + values[at + 1] * values[at + 1] + values[at + 2] * values[at + 2]);

        for (int i = at; length > 0F && i < at + 3; i++)
        {
            values[i] /= length;
        }
    }

    /** @return the three numbers of each one that is asked for */
    private static float[] pick(float[] values, int[] indices)
    {
        float[] picked = new float[indices.length * 3];

        for (int i = 0, to = 0; i < indices.length; i++, to += 3)
        {
            int from = indices[i];

            picked[to] = values[from];
            picked[to + 1] = values[from + 1];
            picked[to + 2] = values[from + 2];
        }

        return picked;
    }

    CutRest(GeometryMesh mesh, CutMesh cut)
    {
        this.mesh = mesh;
        this.cut = cut;
        this.positions = new float[cut.places().size() * 3];
        this.normals = new float[cut.normals().size() * 3];
        this.uvs = new float[cut.pointCount() * 2];

        for (int i = 0; i < cut.places().size(); i++)
        {
            cut.places().get(i).write(mesh.positions(), 3, this.positions, i * 3);
        }

        for (int i = 0; i < cut.normals().size(); i++)
        {
            cut.normals().get(i).write(mesh.normals(), 3, this.normals, i * 3);

            if (cut.normals().get(i).corner() < 0)
            {
                normalize(this.normals, i * 3);
            }
        }

        for (int i = 0; i < cut.pointCount(); i++)
        {
            cut.writeUv(mesh, i, this.uvs, i * 2);
        }
    }

    CutMesh cut()
    {
        return this.cut;
    }

    float[] positions()
    {
        return this.positions;
    }

    float[] normals()
    {
        return this.normals;
    }

    /**
     * @param count how many quads the faces were made of, two triangles each
     * @return the first cell of each quad, and the end of the last one
     */
    int[] quads(int count)
    {
        if (this.quads == null)
        {
            this.quads = new int[count + 1];

            /* The cells are in the order of the faces, and those in the one of the quads */
            for (int cell = 0; cell < this.cut.cellCount(); cell++)
            {
                this.quads[this.mesh.faces().get(this.cut.faceOf(cell)).source() / 2 + 1] = cell + 1;
            }

            for (int quad = 1; quad <= count; quad++)
            {
                this.quads[quad] = Math.max(this.quads[quad], this.quads[quad - 1]);
            }
        }

        return this.quads;
    }

    /** @param parts the blocks along each edge */
    CutBlocks blocks(int[] parts)
    {
        if (this.blocks == null || !Arrays.equals(this.blocks.parts(), parts))
        {
            this.blocks = CutBlocks.of(this.mesh, this.cut, parts, null);
        }

        return this.blocks;
    }

    List<GeometryCell> cells()
    {
        if (this.cells == null)
        {
            this.cells = new ArrayList<>(this.cut.cellCount());

            for (int i = 0; i < this.cut.cellCount(); i++)
            {
                this.cells.add(new GeometryCell(this.mesh, this.cut, i));
            }
        }

        return this.cells;
    }

    /**
     * The normals once the places are moved: each one leans on the surface as it did at rest, so a face goes on being lit as round, and one that is stretched
     * leans the other way.
     *
     * @param positions three for each place
     * @return three for each normal
     */
    float[] normals(float[] positions)
    {
        if (this.leaning == null)
        {
            this.measured = SurfaceStand.choose(this.cut, this.positions);
            this.leaning = SurfaceStand.lean(SurfaceStand.of(this.cut, this.positions, this.measured), this.normals);
        }

        return SurfaceStand.stand(SurfaceStand.of(this.cut, positions, this.measured), this.leaning, this.normals);
    }

    /**
     * Writes the cells as triangles, in the order of their pieces.
     *
     * @param positions three for each place
     * @param normals   three for each normal
     */
    DeformedMesh write(float[] positions, float[] normals)
    {
        if (!this.written)
        {
            this.written = true;

            return this.writeCells(positions, normals);
        }

        if (this.whole == null)
        {
            this.whole = this.gatherCorners(this.writeCells(this.positions, this.normals));
        }

        return this.whole.mesh().at(pick(positions, this.whole.places()), pick(normals, this.whole.normals()));
    }

    /**
     * Writes only some faces, for what is stuck to them.
     *
     * @param positions as in {@link #write}
     * @param blocks    gives the ones of some of all its triangles, which are told by where they are on the faces and which ones they are
     * @return {@code null} for none
     */
    GeometrySurface.Faces writeFaces(float[] positions, IntPredicate faces, BiFunction<CutPlaces, int[], FaceBlocks> blocks)
    {
        int count = 0;

        for (int cell = 0; cell < this.cut.cellCount(); cell++)
        {
            count += faces.test(this.cut.faceOf(cell)) ? Math.max(0, this.cut.pointsOf(cell).length - 2) : 0;
        }

        float[] moved = new float[count * 9];
        float[] rest = new float[count * 9];
        int[] sources = new int[count];
        int[] triangles = new int[count];
        int all = 0;
        int triangle = 0;

        for (int cell = 0; cell < this.cut.cellCount() && triangle < count; cell++)
        {
            int[] corners = this.cut.pointsOf(cell);

            if (!faces.test(this.cut.faceOf(cell)))
            {
                all += Math.max(0, corners.length - 2);

                continue;
            }

            for (int second = 1; second + 1 < corners.length; second++)
            {
                for (int i = 0; i < 3; i++)
                {
                    int place = this.cut.placeOf(corners[i == 0 ? 0 : second + i - 1]) * 3;

                    System.arraycopy(positions, place, moved, triangle * 9 + i * 3, 3);
                    System.arraycopy(this.positions, place, rest, triangle * 9 + i * 3, 3);
                }

                sources[triangle] = this.cut.faceOf(cell);
                triangles[triangle] = all;
                triangle += 1;
                all += 1;
            }
        }

        return count == 0 ? null : new GeometrySurface.Faces(rest, moved, sources, blocks.apply(this.cut.triangles(), triangles));
    }

    private Written gatherCorners(DeformedMesh mesh)
    {
        int count = 0;
        int[] places = new int[mesh.corners()];
        int[] normals = new int[mesh.corners()];

        for (int cell = 0; cell < this.cut.cellCount(); cell++)
        {
            int[] corners = this.cut.pointsOf(cell);

            for (int second = 1; second + 1 < corners.length; second++)
            {
                for (int i = 0; i < 3; i++)
                {
                    int point = corners[i == 0 ? 0 : second + i - 1];

                    places[count] = this.cut.placeOf(point) * 3;
                    normals[count] = this.cut.normalOf(point) * 3;
                    count += 1;
                }
            }
        }

        return new Written(mesh, places, normals);
    }

    private DeformedMesh writeCells(float[] positions, float[] normals)
    {
        DeformedMesh.Writer writer = new DeformedMesh.Writer(this.mesh.pieces(), this.cut.cellCount() * 2);
        float[] middle = new float[2];
        int lastFace = -1;

        for (int cell = 0; cell < this.cut.cellCount(); cell++)
        {
            int index = this.cut.faceOf(cell);
            GeometryFace face = this.mesh.faces().get(index);
            int[] corners = this.cut.pointsOf(cell);

            if (index != lastFace)
            {
                this.writeMiddle(face, middle);
                lastFace = index;
            }

            for (int second = 1; second + 1 < corners.length; second++)
            {
                writer.triangle(face.piece(), face.source());

                for (int i = 0; i < 3; i++)
                {
                    int point = corners[i == 0 ? 0 : second + i - 1];

                    writer.corner(positions, this.positions, this.cut.placeOf(point) * 3, normals, this.cut.normalOf(point) * 3, this.uvs, point * 2, middle);
                }
            }
        }

        return writer.finish(this.cut.triangles());
    }

    /** Writes some cells as they are, from one to another that is not written, with the last corner twice in the ones that have three. */
    void writeQuads(float[] positions, float[] normals, int first, int end, QuadSink sink)
    {
        for (int cell = first; cell < end; cell++)
        {
            int[] corners = this.cut.pointsOf(cell);

            if (corners.length < 3)
            {
                continue;
            }

            for (int i = 0; i < 4; i++)
            {
                int point = corners[Math.min(i, corners.length - 1)];
                int place = this.cut.placeOf(point) * 3;
                int normal = this.cut.normalOf(point) * 3;

                sink.corner(positions[place], positions[place + 1], positions[place + 2], normals[normal], normals[normal + 1], normals[normal + 2], this.cut.weightsOf(point));
            }
        }
    }

    /** The middle of a face on the texture, which the shader packs ask for at every point of it. */
    private void writeMiddle(GeometryFace face, float[] out)
    {
        float[] uvs = this.mesh.uvs();

        for (int axis = 0; axis < 2; axis++)
        {
            out[axis] = 0F;

            for (int corner : face.corners())
            {
                out[axis] += uvs[corner * 2 + axis] / face.corners().length;
            }
        }
    }
}
