package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

        /** Gives what is left of the quad as quads. One with three corners repeats the last one. */
        public void write(QuadSink sink)
        {
            Quad quad = new Quad(this.positions, this.normals, this.uvs);
            GeometryDriver.Moved moved = this.moved.get(quad);

            if (moved == null)
            {
                moved = GeometryDriver.run(new GeometryMesh(GeometryQuads.this.topology, this.positions, this.normals, this.uvs, true), this.chains, this.shell);
                this.moved.put(new Quad(this.positions.clone(), this.normals.clone(), this.uvs.clone()), moved);
            }

            moved.writeQuads(sink);
        }

        /**
         * @return where all the quads that were written were and are, with nothing left out, or {@code null} when there is none. It is not for drawing
         */
        public DeformedMesh faces()
        {
            List<DeformedMesh> meshes = this.moved.values().stream().map((moved) -> moved.write().whole()).toList();
            int corners = meshes.stream().mapToInt(DeformedMesh::corners).sum();
            float[] positions = new float[corners * 3];
            float[] rest = new float[corners * 3];
            int[] sources = new int[corners / 3];
            boolean[] drawn = new boolean[sources.length];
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

                at += mesh.corners();
            }

            return corners == 0 ? null : DeformedMesh.surface(positions, rest, sources, drawn);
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
