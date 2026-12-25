package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.List;

/**
 * Many quads that are known beforehand (a structure), moved all at once: it is several times faster than one by one, as {@link GeometryQuads} does. They are
 * still written one by one, in any order, so each one keeps whatever else it has. Zero-UI.
 */
public final class GeometryQuadMesh
{
    /** The corner of the quad each corner of its two triangles is. */
    private static final int[] CORNERS = {0, 1, 2, 0, 2, 3};
    private static final int TRIANGLES = CORNERS.length;

    private final int quads;
    /** Cut into as many parts as the detail of the settings lets it. */
    private GeometryMesh mesh;
    private Run last;

    /** The quads as one deform leaves them. */
    public static final class Run
    {
        private final GeometryMesh mesh;
        private final GeometryKey key;
        private final GeometryDriver.Moved moved;
        /** The first cell of each quad, and the end of the last one. */
        private final int[] cells;

        private Run(GeometryMesh mesh, int quads, BoneDeform deform)
        {
            this.mesh = mesh;
            this.key = deform.key();
            this.moved = GeometryDriver.run(mesh, GeometryDriver.Chains.of(mesh.bones(), (bone) -> deform), null);
            this.cells = new int[quads + 1];

            CutMesh cut = this.moved.rest().cut();

            /* The cells are in the order of the faces, and those in the one of the quads */
            for (int cell = 0; cell < cut.cellCount(); cell++)
            {
                this.cells[mesh.faces().get(cut.faceOf(cell)).source() / 2 + 1] = cell + 1;
            }

            for (int quad = 1; quad <= quads; quad++)
            {
                this.cells[quad] = Math.max(this.cells[quad], this.cells[quad - 1]);
            }
        }

        /** Adds the quads for what is stuck to them. */
        public void addTo(GeometrySurface surface, Matrix4f toRoot)
        {
            surface.add((min, max) -> this.moved.near(this.mesh, min, max), toRoot, new GeometryKey().add(this.key).add(Arrays.hashCode(this.mesh.positions())));
        }

        /** @return whether it gives as many corners as another one, in the same order and with the same weights: only where they are is not the same */
        public boolean isCutAs(Run other)
        {
            return this.moved.rest() == other.moved.rest() && this.moved.kept() == null && other.moved.kept() == null;
        }

        /** Gives what is left of a quad as quads. The weights are of its four corners. */
        public void write(int quad, QuadSink sink)
        {
            CutMesh cut = this.moved.rest().cut();

            for (int cell = this.cells[quad]; cell < this.cells[quad + 1]; cell++)
            {
                int[] corners = this.mesh.faces().get(cut.faceOf(cell)).corners();

                this.moved.writeQuads(cell, cell + 1, corners.length == 4 ? sink : ofTriangle(corners, sink));
            }
        }

        /** One that is not a parallelogram is two triangles, which only know of three of its corners. */
        private static QuadSink ofTriangle(int[] corners, QuadSink sink)
        {
            return (x, y, z, normalX, normalY, normalZ, weights) ->
            {
                float[] all = new float[4];

                for (int i = 0; i < corners.length; i++)
                {
                    all[CORNERS[corners[i] % TRIANGLES]] += weights[i];
                }

                sink.corner(x, y, z, normalX, normalY, normalZ, all);
            };
        }
    }

    private static float[] triangles(float[] values, int size)
    {
        int quads = values.length / size / 4;
        float[] triangles = new float[quads * TRIANGLES * size];

        for (int i = 0; i < quads * TRIANGLES; i++)
        {
            System.arraycopy(values, (i / TRIANGLES * 4 + CORNERS[i % TRIANGLES]) * size, triangles, i * size, size);
        }

        return triangles;
    }

    private static GeometryMesh create(String bone, float[] corners, float[] normals, float[] uvs, int mostParts)
    {
        String[] bones = new String[corners.length / 3];

        Arrays.fill(bones, bone);

        return GeometryMesh.ofFaces(bones, corners, normals, uvs, List.of(new int[] {0, bones.length}), mostParts);
    }

    /**
     * @param positions three for each corner, four corners for each quad
     * @param normals   the same
     * @param uvs       two for each corner
     */
    public GeometryQuadMesh(String bone, float[] positions, float[] normals, float[] uvs)
    {
        float[] corners = triangles(positions, 3);

        this.quads = positions.length / 12;
        this.mesh = create(bone, corners, triangles(normals, 3), triangles(uvs, 2), GeometryMesh.partsFor(this.quads));
    }

    /** @return the quads as a deform leaves them. The last ones are kept, as a form is drawn several times in a frame */
    public Run run(BoneDeform deform)
    {
        if (this.last == null || !this.last.key.equals(deform.key()))
        {
            int mostParts = GeometryMesh.partsFor(this.quads);

            if (this.quads > 0 && this.mesh.mostParts() != mostParts)
            {
                this.mesh = create(this.mesh.bone(0), this.mesh.positions(), this.mesh.normals(), this.mesh.uvs(), mostParts);
            }

            this.last = new Run(this.mesh, this.quads, deform);
        }

        return this.last;
    }
}
