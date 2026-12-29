package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quads of a bone that are not known beforehand, as the game writes what a limb wears and holds: each one is cut and moved by itself. Two that share an edge
 * still get the same points there, as the cuts only look at the edge. It keeps the ways a quad was cut, so it is worth keeping it. Zero-UI.
 */
public final class GeometryQuads
{
    private static final int MAX_CUTS = 32;
    /** A quad is given to the engine as two triangles, and only these corners of them are read. */
    private static final int[] CORNERS = {0, 1, 2, 5};

    private final MeshTopology topology;
    private final HolePictures pictures = new HolePictures();

    /** A quad as it was given. */
    private record Quad(float[] positions, float[] normals, float[] uvs)
    {
        @Override
        public boolean equals(Object object)
        {
            return object instanceof Quad quad && Arrays.equals(this.positions, quad.positions) && Arrays.equals(this.normals, quad.normals) && Arrays.equals(this.uvs, quad.uvs);
        }

        @Override
        public int hashCode()
        {
            return Arrays.hashCode(this.positions) * 31 + Arrays.hashCode(this.uvs);
        }
    }

    /** Where a quad is at rest, to find the picture of its holes again. */
    public static final class Place
    {
        /** Parts of a block that are told apart: the way back from where it is drawn is never the very same. */
        private static final float PRECISION = 1024F;

        private final int[] corners;
        private final int hash;

        private Place(float[] places)
        {
            this.corners = new int[places.length];

            for (int i = 0; i < places.length; i++)
            {
                this.corners[i] = Math.round(places[i] * PRECISION);
            }

            this.hash = Arrays.hashCode(this.corners);
        }

        @Override
        public boolean equals(Object object)
        {
            return object instanceof Place place && Arrays.equals(this.corners, place.corners);
        }

        @Override
        public int hashCode()
        {
            return this.hash;
        }
    }

    /** The holes of the quads of a {@link Run}: the quads are whole, and who draws them leaves out the pixels. It tells the ones of the quad that was set. */
    public final class Apart
    {
        /** How much further than what they are of the quads can be, in blocks: an armor is a little bigger than its limb. Some wings go much further, and are told in a bigger box. */
        private static final float MARGIN = 0.125F;
        private static final float WIDER = 2F;
        private static final int MOST_WIDE = 7;
        /** Parts of a block that are told apart in the size of what they are of. */
        private static final float PRECISION = 64F;

        private final HoleOrder order;
        private final Run run;
        private final HoleBox box;
        private final GeometryKey key;
        /** The same with a bigger box, once something needs it. */
        private final int wide;
        private Apart wider;

        private Apart(HoleOrder order, Run run, int wide)
        {
            AABB body = order.body();

            this.order = order;
            this.run = run;
            this.wide = wide;
            this.box = HoleBox.of(body, MARGIN * (float) Math.pow(WIDER, wide));
            this.key = new GeometryKey().add(order.pattern()).add(wide);

            if (run.shell != null)
            {
                this.key.add(run.shell.key(run.deform));
            }

            for (double side : new double[] {body.x, body.y, body.z, body.w, body.h, body.d})
            {
                this.key.add(Math.round((float) side * PRECISION));
            }
        }

        public HoleOrder order()
        {
            return this.order;
        }

        /** @return the same with a box the quad that was set fits in */
        public Apart fitting()
        {
            if (this.wide == MOST_WIDE || !this.order.isPlaced() || this.order.isStuck() || this.fits())
            {
                return this;
            }

            this.wider = this.wider == null ? new Apart(this.order, this.run, this.wide + 1) : this.wider;

            return this.wider.fitting();
        }

        private boolean fits()
        {
            Vector3f place = new Vector3f();

            for (int corner : CORNERS)
            {
                place.set(this.run.positions[corner * 3], this.run.positions[corner * 3 + 1], this.run.positions[corner * 3 + 2]);

                if (!this.order.isIn(this.box, this.run.shell == null ? place : this.run.shell.inside(place)))
                {
                    return false;
                }
            }

            return true;
        }

        /** The box the places of the blocks are told in. */
        public HoleBox box()
        {
            return this.box;
        }

        /** What the pictures depend on, besides the quad. */
        public GeometryKey key()
        {
            return this.key;
        }

        /** Where the quad that was set is. */
        public Place place()
        {
            float[] corners = new float[12];

            for (int i = 0; i < corners.length; i++)
            {
                corners[i] = this.run.positions[CORNERS[i / 3] * 3 + i % 3];
            }

            return new Place(this.order.straight(corners));
        }

        /**
         * @param most the most blocks along an edge
         * @return the blocks of the quad that was set, in the order they are left out
         */
        public HolePicture picture(int most)
        {
            return HolePicture.of(new GeometryMesh(GeometryQuads.this.topology, this.run.positions, this.run.normals, this.run.uvs, true), this.order, 1, this.box, this.run.shell, most);
        }
    }

    /** What is done to them in one draw. */
    public final class Run
    {
        private final BoneDeform deform;
        /** What moves their points, or {@code null}. */
        private final GeometryDriver.Chains chains;
        private final ShellSpace shell;
        private final float[] positions = new float[18];
        private final float[] normals = new float[18];
        private final float[] uvs = new float[12];
        /** The ones of this draw that were moved: an enchanted armor is drawn again, with the very same quads. */
        private final Map<Quad, GeometryDriver.Moved> moved = new HashMap<>();
        /** All the ones that were written, for what is stuck to them. */
        private final Set<Quad> written = new LinkedHashSet<>();

        private Run(BoneDeform deform, ShellSpace shell)
        {
            BoneDeform shape = deform.shape();

            this.deform = deform;
            this.shell = shell;
            this.chains = shape == null ? null : GeometryDriver.Chains.of(GeometryQuads.this.topology.names, (bone) -> shape);
        }

        /** Sets a corner of the quad, 0 to 3: its place and its normal in the space of the faces of the bone. */
        public void corner(int corner, Vector3f position, Vector3f normal, float u, float v)
        {
            int at = CORNERS[corner];

            for (int axis = 0; axis < 3; axis++)
            {
                this.positions[at * 3 + axis] = position.get(axis);
                this.normals[at * 3 + axis] = normal.get(axis);
            }

            this.uvs[at * 2] = u;
            this.uvs[at * 2 + 1] = v;
        }

        /** @return the holes of the quads, or {@code null} when they lose nothing */
        public Apart apart()
        {
            HoleOrder order = HoleOrder.of(this.deform);

            return order == null ? null : new Apart(order, this, 0);
        }

        private GeometryMesh meshOf(Quad quad)
        {
            return new GeometryMesh(GeometryQuads.this.topology, quad.positions(), quad.normals(), quad.uvs(), true);
        }

        private GeometryDriver.Moved move(Quad quad)
        {
            return GeometryDriver.run(this.meshOf(quad), this.chains, this.shell);
        }

        /** Gives the quad that was set as quads, where it is now. One with three corners repeats the last one. */
        public void write(QuadSink sink)
        {
            Quad quad = new Quad(this.positions.clone(), this.normals.clone(), this.uvs.clone());

            this.written.add(quad);

            if (this.chains != null)
            {
                this.moved.computeIfAbsent(quad, this::move).writeQuads(sink);

                return;
            }

            for (int i = 0; i < 4; i++)
            {
                float[] weights = new float[4];
                int at = CORNERS[i] * 3;

                weights[i] = 1F;
                sink.corner(this.positions[at], this.positions[at + 1], this.positions[at + 2], this.normals[at], this.normals[at + 1], this.normals[at + 2], weights);
            }
        }

        /** @return where all the quads that were written were and are, for what is stuck to them, or {@code null} when there is none */
        public GeometrySurface.Faces faces()
        {
            List<GeometrySurface.Faces> faces = new ArrayList<>();

            for (Quad quad : this.written)
            {
                GeometryMesh mesh = this.meshOf(quad);
                GeometryDriver.Moved now = this.chains == null ? GeometryDriver.move(mesh, null) : this.moved.computeIfAbsent(quad, this::move);
                GeometrySurface.Faces each = now.rest().writeFaces(now.positions(), (face) -> true, (places, triangles) -> MeshBlocks.of(mesh, this.deform, true, GeometryMesh.MAX_PARTS, places, triangles));

                if (each != null)
                {
                    faces.add(each);
                }
            }

            return faces.isEmpty() ? null : QuadBlocks.join(faces);
        }

        /** @return the matrix that does the most alike around a point of the space of the faces */
        public Matrix4f near(Vector3f point)
        {
            return GeometryDriver.near(GeometryQuads.this.topology.names.get(0), this.deform, point);
        }
    }

    public GeometryQuads(String bone)
    {
        this(bone, GeometryMesh.MAX_PARTS);
    }

    /** @param mostParts the most parts to cut an edge into, see {@link GeometryMesh#partsFor} */
    public GeometryQuads(String bone, int mostParts)
    {
        /* Any quad will do, as long as its corners are apart */
        float[] positions = {0F, 0F, 0F, 1F, 0F, 0F, 1F, 1F, 0F, 0F, 0F, 0F, 1F, 1F, 0F, 0F, 1F, 0F};
        String[] bones = {bone, bone, bone, bone, bone, bone};

        this.topology = new MeshTopology(bones, positions, new float[18], new float[12], List.of(new int[] {0, 6}), positions, 0, 0, MAX_CUTS, mostParts);
    }

    /** The most parts an edge is cut into. */
    public int mostParts()
    {
        return this.topology.mostParts;
    }

    /** Keeps the pictures of the holes of something flat that is drawn with them. */
    public HolePictures pictures()
    {
        return this.pictures;
    }

    public Run run(BoneDeform deform)
    {
        return new Run(deform, null);
    }

    /** @param shell where the quads are around the bone, to be as far from it as they were before both were deformed */
    public Run run(BoneDeform deform, ShellSpace shell)
    {
        return new Run(deform, shell);
    }
}
