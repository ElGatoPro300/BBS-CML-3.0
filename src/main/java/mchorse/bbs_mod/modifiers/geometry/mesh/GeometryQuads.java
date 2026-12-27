package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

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
    /** The ones of the flat things that are drawn with them. */
    private final SheetHoles.Known holes = new SheetHoles.Known();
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

        private Place(float[] positions)
        {
            this.corners = new int[12];

            for (int i = 0; i < 12; i++)
            {
                this.corners[i] = Math.round(positions[CORNERS[i / 3] * 3 + i % 3] * PRECISION);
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

    /**
     * What is done to them in one draw that leaves out the pixels of the holes by itself: each one is only cut as much as its shape needs. The quads that are written are noted in the other
     * {@link Run}, for who wants to know where they are.
     */
    public final class Apart
    {
        /** How much further than what they are of the quads can be, in blocks: an armor is a little bigger than its limb. Some wings go much further, and are told in a bigger box. */
        private static final float MARGIN = 0.125F;
        private static final float WIDER = 2F;
        private static final int MOST_WIDE = 7;
        /** Parts of a block that are told apart in the size of what they are of. */
        private static final float PRECISION = 64F;

        private final HoledFaces holed;
        private final Run run;
        private final Run shape;
        private final HoleBox box;
        private final GeometryKey key;
        /** The same with a bigger box, once something needs it. */
        private final int wide;
        private Apart wider;

        private Apart(HoledFaces holed, Run run, int wide)
        {
            AABB body = holed.order().body();

            this.holed = holed;
            this.run = run;
            this.shape = holed.shape() == null || !holed.shape().moves() ? null : new Run(holed.shape(), run.shell);
            this.wide = wide;
            this.box = HoleBox.of(body, MARGIN * (float) Math.pow(WIDER, wide));
            this.key = new GeometryKey().add(holed.order().key()).add(wide);

            if (run.shell != null)
            {
                this.key.add(run.shell.key(run.deform));
            }

            /* It is another one with each angle of a joint, and then the same place is another one with the joint straight */
            for (double side : new double[] {body.x, body.y, body.z, body.w, body.h, body.d})
            {
                this.key.add(Math.round((float) side * PRECISION));
            }
        }

        public HoleOrder order()
        {
            return this.holed.order();
        }

        /** @return the same with a box the quad that was set fits in */
        public Apart fitting()
        {
            if (this.wide == MOST_WIDE || !this.order().isPlaced() || this.order().isStuck() || this.fits())
            {
                return this;
            }

            this.wider = this.wider == null ? new Apart(this.holed, this.run, this.wide + 1) : this.wider;

            return this.wider.fitting();
        }

        private boolean fits()
        {
            Vector3f place = new Vector3f();

            for (int corner : CORNERS)
            {
                place.set(this.run.positions[corner * 3], this.run.positions[corner * 3 + 1], this.run.positions[corner * 3 + 2]);

                if (!this.order().isIn(this.box, this.run.shell == null ? place : this.run.shell.inside(place)))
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

        /** The same as {@link Run#corner}. */
        public void corner(int corner, Vector3f position, Vector3f normal, float u, float v)
        {
            this.run.corner(corner, position, normal, u, v);
        }

        /** Where the quad that was set is. */
        public Place place()
        {
            return new Place(this.run.positions);
        }

        /** @return the blocks of the quad that was set, in the order they are left out */
        public HolePicture picture()
        {
            return HolePicture.of(new GeometryMesh(GeometryQuads.this.topology, this.run.positions, this.run.normals, this.run.uvs, true), this.order(), 1, this.box, this.run.shell);
        }

        /** Gives the quad that was set as its shape leaves it, whole. */
        public void write(QuadSink sink)
        {
            this.run.note(new Quad(this.run.positions.clone(), this.run.normals.clone(), this.run.uvs.clone()));

            if (this.shape != null)
            {
                System.arraycopy(this.run.positions, 0, this.shape.positions, 0, this.run.positions.length);
                System.arraycopy(this.run.normals, 0, this.shape.normals, 0, this.run.normals.length);
                System.arraycopy(this.run.uvs, 0, this.shape.uvs, 0, this.run.uvs.length);
                this.shape.write(sink);

                return;
            }

            for (int i = 0; i < 4; i++)
            {
                float[] weights = new float[4];
                int at = CORNERS[i] * 3;

                weights[i] = 1F;
                sink.corner(
                    this.run.positions[at], this.run.positions[at + 1], this.run.positions[at + 2],
                    this.run.normals[at], this.run.normals[at + 1], this.run.normals[at + 2], weights
                );
            }
        }
    }

    /** What is done to them in one draw. */
    public final class Run
    {
        private final GeometryDriver.Chains chains;
        private final BoneDeform deform;
        private final ShellSpace shell;
        private final float[] positions = new float[18];
        private final float[] normals = new float[18];
        private final float[] uvs = new float[12];
        /** The ones of this draw: an enchanted armor is drawn again, with the very same quads. */
        private final Map<Quad, GeometryDriver.Moved> moved = new HashMap<>();
        /** The ones that were drawn with their holes apart, until somebody asks where they are. */
        private final Set<Quad> waiting = new LinkedHashSet<>();

        private Run(BoneDeform deform, ShellSpace shell)
        {
            this.deform = deform;
            this.shell = shell;
            this.chains = GeometryDriver.Chains.of(GeometryQuads.this.topology.names, (bone) -> deform);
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

        /** @return the same for a draw that leaves out the holes by itself, or {@code null} when nothing is left out, or that cannot be told apart */
        public Apart apart()
        {
            HoledFaces holed = HoledFaces.ofBent(this.deform);

            return holed == null ? null : new Apart(holed, this, 0);
        }

        private void note(Quad quad)
        {
            this.waiting.add(quad);
        }

        private GeometryDriver.Moved move(Quad quad)
        {
            return GeometryDriver.run(new GeometryMesh(GeometryQuads.this.topology, quad.positions(), quad.normals(), quad.uvs(), true), this.chains, this.shell);
        }

        /** Gives what is left of the quad as quads. One with three corners repeats the last one. */
        public void write(QuadSink sink)
        {
            Quad quad = new Quad(this.positions, this.normals, this.uvs);
            GeometryDriver.Moved moved = this.moved.get(quad);

            if (moved == null)
            {
                moved = this.move(quad);
                this.moved.put(new Quad(this.positions.clone(), this.normals.clone(), this.uvs.clone()), moved);
            }

            moved.writeQuads(sink);
        }

        /**
         * @return where all the quads that were written were and are, with nothing left out, or {@code null} when there is none. It is not for drawing
         */
        public DeformedMesh faces()
        {
            this.waiting.forEach((quad) -> this.moved.computeIfAbsent(quad, this::move));
            this.waiting.clear();

            List<DeformedMesh> meshes = this.moved.values().stream().map((moved) -> moved.write().whole()).toList();
            int corners = meshes.stream().mapToInt(DeformedMesh::corners).sum();
            float[] positions = new float[corners * 3];
            float[] rest = new float[corners * 3];
            int[] sources = new int[corners / 3];
            boolean[] drawn = new boolean[sources.length];
            GeometryBlock[] blocks = new GeometryBlock[sources.length];
            int at = 0;

            for (int i = 0; i < meshes.size(); i++)
            {
                DeformedMesh mesh = meshes.get(i);

                System.arraycopy(mesh.positions(), 0, positions, at * 3, mesh.positions().length);
                System.arraycopy(mesh.rest(), 0, rest, at * 3, mesh.rest().length);
                /* A quad is one face */
                Arrays.fill(sources, at / 3, (at + mesh.corners()) / 3, i);
                Arrays.fill(drawn, at / 3, (at + mesh.corners()) / 3, true);

                if (mesh.drawn() != null)
                {
                    System.arraycopy(mesh.drawn(), 0, drawn, at / 3, mesh.drawn().length);
                }

                if (mesh.blocks() != null)
                {
                    System.arraycopy(mesh.blocks(), 0, blocks, at / 3, mesh.blocks().length);
                }

                at += mesh.corners();
            }

            return corners == 0 ? null : DeformedMesh.surface(positions, rest, sources, drawn, blocks);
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

    /** The ones of the same, for who leaves the holes out when it draws them. */
    public HolePictures pictures()
    {
        return this.pictures;
    }

    public SheetHoles.Known holes()
    {
        return this.holes;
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
