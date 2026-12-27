package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;

import java.util.ArrayList;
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
    /** How many cuts are kept: the copies of a form are drawn one after another, each one with the cut of its own moment. */
    public static final int MAX_CUTS = 8;
    /**
     * The same for what a deform leaves of them in one pose, which only serves for the other passes of the frame. The copies of a see-through form take turns in a frame, a slice of each, so these many
     * cells are kept for them besides the first ones.
     */
    private static final int MAX_POSED = 8;
    private static final int MAX_POSED_CELLS = 131072;
    /**
     * How many cells there can be in all the ones that serve for every pose (128 bytes each). There is one for each copy of the form, and they go by their size and not by their number: with one
     * less than the copies, each one would take the place of the next and none would ever be found.
     */
    private static final int MAX_CELLS = 524288;

    private final int quads;
    /** Cut into as many parts as the detail of the settings lets it. */
    private GeometryMesh mesh;
    /** From the one used last to the one used longest ago. */
    private final List<Run> runs = new ArrayList<>();

    /** The quads as one deform leaves them. */
    public static final class Run
    {
        private final GeometryMesh mesh;
        private final GeometryKey key;
        private final GeometryDriver.Moved moved;
        /** The first cell of each quad, and the end of the last one. */
        private final int[] cells;
        /** Whether it serves for every pose. */
        private final boolean lasting;
        /** How many cells are drawn. */
        private final int size;

        private Run(GeometryMesh mesh, int quads, GeometryKey key, BoneDeform deform, boolean lasting)
        {
            this.mesh = mesh;
            this.key = key;
            this.moved = GeometryDriver.run(mesh, GeometryDriver.Chains.of(mesh.bones(), (bone) -> deform), null);
            this.cells = this.moved.rest().quads(quads);
            this.lasting = lasting;

            int size = this.moved.kept() == null ? this.moved.rest().cut().cellCount() : 0;

            for (int cell = 0; this.moved.kept() != null && cell < this.moved.kept().length; cell++)
            {
                size += this.moved.kept()[cell] ? 1 : 0;
            }

            this.size = size;
        }

        /** Adds the quads for what is stuck to them. */
        public void addTo(GeometrySurface surface, Matrix4f toRoot)
        {
            surface.add((min, max) -> this.moved.near(this.mesh, min, max), toRoot, new GeometryKey().add(this.key).add(Arrays.hashCode(this.mesh.positions())));
        }

        /** What it is cut into. With the same one, two of them give the same corners with the same weights, and only where they are is not the same. */
        public Object cut()
        {
            return this.moved.rest();
        }

        /** Whether the points are somewhere else than at rest. */
        public boolean moves()
        {
            return this.moved.positions() != this.moved.rest().positions();
        }

        /** @return the first cell of a quad; the ones of the last quad end where the one after it would start */
        public int cell(int quad)
        {
            return this.cells[quad];
        }

        /** Whether a cell is not left out. */
        public boolean isKept(int cell)
        {
            return this.moved.kept() == null || this.moved.kept()[cell];
        }

        /**
         * Gives a cell as a quad where it is at rest, left out or not; nothing for one with no area. The weights are of the four corners of the quad it is of.
         *
         * @param places  gets where the place of each corner is in {@link #positions}
         * @param normals gets where its normal is in {@link #normals}
         * @param at      where the ones of the first corner go
         */
        public void writeRest(int cell, QuadSink sink, int[] places, int[] normals, int at)
        {
            CutRest cut = this.moved.rest();
            int[] points = cut.cut().pointsOf(cell);
            int[] corners = this.mesh.faces().get(cut.cut().faceOf(cell)).corners();

            cut.writeQuads(cut.positions(), cut.normals(), null, cell, cell + 1, corners.length == 4 ? sink : ofTriangle(corners, sink));

            for (int i = 0; points.length > 2 && i < 4; i++)
            {
                int point = points[Math.min(i, points.length - 1)];

                places[at + i] = cut.cut().placeOf(point) * 3;
                normals[at + i] = cut.cut().normalOf(point) * 3;
            }
        }

        /** Three for each place, as the deform leaves them. The ones of a cell that is left out are not known. */
        public float[] positions()
        {
            return this.moved.positions();
        }

        /** Three for each normal, the same. */
        public float[] normals()
        {
            return this.moved.normals();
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

        return GeometryMesh.ofFaces(bones, corners, normals, uvs, List.of(new int[] {0, bones.length}), MAX_CUTS, mostParts);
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

    /** @return the quads as a deform leaves them. The last ones are kept, as a form is drawn several times in a frame, and so are its copies */
    public Run run(BoneDeform deform)
    {
        /* Something that hangs from a limb goes back with its joint, which only the pose tells */
        boolean lasting = deform.body().rest() == null && deform.isStill();
        GeometryKey key = lasting ? deform.still() : deform.key();
        Run run = null;

        for (int i = 0; i < this.runs.size() && run == null; i++)
        {
            run = this.runs.get(i).key.equals(key) ? this.runs.remove(i) : null;
        }

        if (run == null)
        {
            this.followDetail();

            run = new Run(this.mesh, this.quads, key, deform, lasting);
        }

        this.runs.add(0, run);

        this.forget();

        return run;
    }

    /** The detail of the settings may be another one since the last time. */
    private void followDetail()
    {
        int mostParts = GeometryMesh.partsFor(this.quads);

        if (this.quads > 0 && this.mesh.mostParts() != mostParts)
        {
            this.mesh = create(this.mesh.bone(0), this.mesh.positions(), this.mesh.normals(), this.mesh.uvs(), mostParts);
        }
    }

    /** @return the blocks of the quads in the order they are left out, or {@code null} when there are too many quads for a picture. It is not kept here */
    public HolePicture picture(HoleOrder order)
    {
        this.followDetail();

        int[] blocks = this.mesh.edges().stream().mapToInt((edge) -> Math.min(order.blocks(edge), this.mesh.mostParts())).toArray();
        CutRest cut = this.mesh.cut(Arrays.stream(blocks).map((each) -> GeometryDriver.partsOf(1, each, this.mesh.mostParts())).toArray(), false);
        CutBlocks cells = cut.blocks(blocks);
        float[] of = new float[cells.all().size()];
        float[] orders = new float[cells.ofCell().length];

        for (int i = 0; i < of.length; i++)
        {
            of[i] = order.of(cells.all().get(i));
        }

        for (int cell = 0; cell < orders.length; cell++)
        {
            orders[cell] = of[cells.ofCell()[cell]];
        }

        return HolePicture.of(cut.cut(), cut.quads(this.quads), orders);
    }

    /** Lets go the ones used longest ago, each kind by itself: the ones of a pose are others in every frame, and would take the place of the ones that last. */
    private void forget()
    {
        int posed = 0;
        int posedCells = 0;
        int cells = 0;

        for (int i = 0; i < this.runs.size(); i++)
        {
            Run run = this.runs.get(i);

            posed += run.lasting ? 0 : 1;
            posedCells += run.lasting ? 0 : run.size;
            cells += run.lasting ? run.size : 0;

            if (i > 0 && (run.lasting ? cells > MAX_CELLS : posed > MAX_POSED && posedCells > MAX_POSED_CELLS))
            {
                this.runs.remove(i);
                i -= 1;
                cells -= run.lasting ? run.size : 0;
                posedCells -= run.lasting ? 0 : run.size;
            }
        }
    }

    /** Whether a run is still kept, for who keeps something made of it. */
    public boolean has(Run run)
    {
        return this.runs.contains(run);
    }
}
