package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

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
     * How many poses are kept, for the other passes of the frame. The copies of a see-through form take turns in a frame, a slice of each, so these many cells are kept for them besides the first ones.
     */
    private static final int MAX_POSED = 8;
    private static final int MAX_POSED_CELLS = 131072;
    private static final int MOST_BLOCKS = 4;
    private static final int MOST_PICTURES = 128;

    private final int quads;
    /** Cut into as many parts as the detail of the settings lets it. */
    private GeometryMesh mesh;
    /** From the one used last to the one used longest ago. */
    private final List<Run> runs = new ArrayList<>();
    /** The quads with nothing done to them, once somebody asks. */
    private GeometryDriver.Moved still;
    /** The blocks of the last dissolves, for what is stuck to the quads. */
    private final Map<GeometryKey, MeshBlocks> blocks = new LinkedHashMap<>(MOST_BLOCKS, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GeometryKey, MeshBlocks> eldest)
        {
            return this.size() > MOST_BLOCKS;
        }
    };
    /** The most of them along an edge in the last pictures that did not have room for all. */
    private final Map<GeometryKey, Integer> most = new LinkedHashMap<>()
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GeometryKey, Integer> eldest)
        {
            return this.size() > MOST_PICTURES;
        }
    };

    /** The quads as one deform leaves them. */
    public static final class Run
    {
        private final GeometryMesh mesh;
        private final GeometryKey key;
        private final GeometryDriver.Moved moved;
        /** The first cell of each quad, and the end of the last one. */
        private final int[] cells;

        private Run(GeometryMesh mesh, int quads, GeometryKey key, BoneDeform deform)
        {
            this.mesh = mesh;
            this.key = key;
            this.moved = GeometryDriver.move(mesh, deform);
            this.cells = this.moved.rest().quads(quads);
        }

        /** What it is cut into. With the same one, two of them give the same corners with the same weights, and only where they are is not the same. */
        public Object cut()
        {
            return this.moved.rest();
        }

        /** @return the first cell of a quad; the ones of the last quad end where the one after it would start */
        public int cell(int quad)
        {
            return this.cells[quad];
        }

        /**
         * Gives a cell as a quad where it is at rest; nothing for one with no area. The weights are of the four corners of the quad it is of.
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

            cut.writeQuads(cut.positions(), cut.normals(), cell, cell + 1, corners.length == 4 ? sink : ofTriangle(corners, sink));

            for (int i = 0; points.length > 2 && i < 4; i++)
            {
                int point = points[Math.min(i, points.length - 1)];

                places[at + i] = cut.cut().placeOf(point) * 3;
                normals[at + i] = cut.cut().normalOf(point) * 3;
            }
        }

        /** Three for each place, as the deform leaves them. */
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

    /**
     * @param shape moves their points
     * @return the quads as it leaves them. The last ones are kept, as a form is drawn several times in a frame, and so are its copies
     */
    public Run run(BoneDeform shape)
    {
        GeometryKey key = shape.key();
        Run run = null;

        for (int i = 0; i < this.runs.size() && run == null; i++)
        {
            run = this.runs.get(i).key.equals(key) ? this.runs.remove(i) : null;
        }

        if (run == null)
        {
            this.followDetail();
            run = new Run(this.mesh, this.quads, key, shape);
        }

        this.runs.add(0, run);
        this.forget();

        return run;
    }

    /** Adds the quads for what is stuck to them, with all that is done to them. */
    public void addTo(GeometrySurface surface, BoneDeform deform)
    {
        BoneDeform shape = deform.shape();

        surface.add((min, max) ->
        {
            this.followDetail();

            this.still = shape != null || this.still != null ? this.still : GeometryDriver.move(this.mesh, null);

            GeometryDriver.Moved now = shape == null ? this.still : this.run(shape).moved;
            IntPredicate near = SurfaceReach.near(this.mesh, min, max);
            MeshBlocks blocks = this.blocksOf(deform);

            return now.rest().writeFaces(now.positions(), near, (places, triangles) -> blocks == null ? null : blocks.on(places, triangles));
        }, deform.toRoot(), new GeometryKey().add(deform.key()).add(this.mesh.placesKey()));
    }

    /** @return the blocks of all the quads, as their picture has them, or {@code null} when they lose none. The last ones are kept: it takes a while with many quads */
    private MeshBlocks blocksOf(BoneDeform deform)
    {
        HoleOrder order = HoleOrder.of(deform);

        return order == null ? null : this.blocks.computeIfAbsent(order.key(), (key) -> MeshBlocks.of(this.mesh, deform, true, this.most.getOrDefault(key, GeometryMesh.MAX_PARTS), null, null));
    }

    /** The detail of the settings may be another one since the last time. */
    private void followDetail()
    {
        int mostParts = GeometryMesh.partsFor(this.quads);

        if (this.quads > 0 && this.mesh.mostParts() != mostParts)
        {
            this.mesh = create(this.mesh.bone(0), this.mesh.positions(), this.mesh.normals(), this.mesh.uvs(), mostParts);
            this.still = null;
            this.blocks.clear();
            this.most.clear();
        }
    }

    /** @return the blocks of the quads in the order they are left out, or {@code null} when there are too many quads for a picture. It is not kept here */
    public HolePicture picture(HoleOrder order)
    {
        this.followDetail();

        HolePicture picture = HolePicture.of(this.mesh, order, this.quads, null, null, GeometryMesh.MAX_PARTS);

        if (picture != null && picture.most() < this.mesh.mostParts())
        {
            this.most.put(order.key(), picture.most());
        }

        return picture;
    }

    /** Lets go the ones used longest ago. */
    private void forget()
    {
        int cells = 0;

        for (int i = 0; i < this.runs.size(); i++)
        {
            cells += this.runs.get(i).moved.rest().cut().cellCount();

            if (i >= MAX_POSED && cells > MAX_POSED_CELLS)
            {
                cells -= this.runs.remove(i).moved.rest().cut().cellCount();
                i -= 1;
            }
        }
    }

    /** Whether a run is still kept, for who keeps something made of it. */
    public boolean has(Run run)
    {
        return this.runs.contains(run);
    }
}
