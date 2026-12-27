package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Faces at rest, before any deform: the only thing the engine is given, whatever they come from. A modifier that makes new faces (a bevel) goes before this,
 * and gives another mesh. It never changes, so who keeps something made of it compares the mesh itself. Zero-UI.
 */
public final class GeometryMesh
{
    /** The most parts an edge is cut into. */
    public static final int MAX_PARTS = 16;
    /** The most cells the faces of something big are cut into, about: past it they are cut in fewer parts. */
    private static final int MAX_CELLS = 32768;

    private final MeshTopology topology;
    private final float[] positions;
    private final float[] normals;
    private final float[] uvs;
    /** Whether its edges are measured as they are here, and not as they were when the faces were found. */
    private final boolean measured;
    private List<GeometryEdge> edges;
    private GeometryKey placesKey;
    /** The rest of the last cuts that were asked for, from the one used last to the one used longest ago. */
    private final List<CutRest> rests = new ArrayList<>();

    /**
     * The triangles of one bone, as a buffer has them. Two that follow each other and make a parallelogram are one face.
     *
     * @param positions three for each corner, in blocks
     * @param pieces    the first corner and the number of corners of each piece, in their order
     * @param rest      the positions without joints nor shape keys, which the cuts are chosen by: they do not change while a limb bends or a face smiles
     */
    public static GeometryMesh ofTriangles(String bone, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, float[] rest)
    {
        return ofTriangles(bone, positions, normals, uvs, pieces, rest, 0, 0);
    }

    /** @param textureWidth the texels of the whole texture as the model counts them, and how many it has from top to bottom; 0 when they are not known */
    public static GeometryMesh ofTriangles(String bone, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, float[] rest, int textureWidth, int textureHeight)
    {
        String[] bones = new String[positions.length / 3];

        Arrays.fill(bones, bone);

        return ofTriangles(bones, positions, normals, uvs, pieces, rest, textureWidth, textureHeight);
    }

    /** @param bones the bone of each corner; a point between two of them goes with both */
    public static GeometryMesh ofTriangles(String[] bones, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, float[] rest)
    {
        return ofTriangles(bones, positions, normals, uvs, pieces, rest, 0, 0);
    }

    private static GeometryMesh ofTriangles(String[] bones, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, float[] rest, int textureWidth, int textureHeight)
    {
        return new GeometryMesh(new MeshTopology(bones, positions, normals, uvs, pieces, rest, textureWidth, textureHeight), positions, normals, uvs);
    }

    /**
     * @param maxCuts   how many of its last cuts are kept
     * @param mostParts the most parts to cut an edge into
     */
    static GeometryMesh ofFaces(String[] bones, float[] positions, float[] normals, float[] uvs, List<int[]> pieces, int maxCuts, int mostParts)
    {
        return new GeometryMesh(new MeshTopology(bones, positions, normals, uvs, pieces, positions, 0, 0, maxCuts, mostParts), positions, normals, uvs);
    }

    private GeometryMesh(MeshTopology topology, float[] positions, float[] normals, float[] uvs)
    {
        this(topology, positions, normals, uvs, false);
    }

    /** @param measured whether its edges are measured as they are here: for faces that are only alike in how they are joined */
    GeometryMesh(MeshTopology topology, float[] positions, float[] normals, float[] uvs, boolean measured)
    {
        this.measured = measured;
        this.topology = topology;
        /* Who gives them may write another shape on them */
        this.positions = positions.clone();
        this.normals = normals.clone();
        this.uvs = uvs.clone();
    }

    /**
     * The same faces with their corners at another place, which is much faster than finding them again.
     *
     * @param rest as in {@link #ofTriangles}
     * @return {@code null} when they are not the same faces any more, as two corners that were one are apart
     */
    public GeometryMesh reshape(float[] positions, float[] normals, float[] uvs, float[] rest)
    {
        return this.topology.fits(positions, normals, uvs, rest) ? new GeometryMesh(this.topology, positions, normals, uvs) : null;
    }

    /** @return the most parts to cut each edge into when there are that many faces: a power of 2, {@link #MAX_PARTS} for something of a usual size */
    public static int partsFor(int faces)
    {
        int most = GeometryDetail.cells(MAX_CELLS);
        int parts = MAX_PARTS;

        while (parts > 1 && (long) faces * parts * parts > most)
        {
            parts /= 2;
        }

        return parts;
    }

    /** How many cells there are when every edge is cut into parts of a size, in blocks at rest. */
    long cells(float size)
    {
        int[] parts = new int[this.topology.edgeLengths.size()];
        long cells = 0L;

        for (int i = 0; i < parts.length; i++)
        {
            parts[i] = GeometryGrain.cuts(this.topology.edgeLengths.get(i), size, this.topology.mostParts);
        }

        for (int[] edges : this.topology.faceEdges)
        {
            FaceGrid grid = FaceGrid.of(Arrays.stream(edges).map((edge) -> parts[edge]).toArray());

            cells += (long) grid.rows() * grid.columns();
        }

        return cells;
    }

    /** The most parts one of its edges is cut into. */
    int mostParts()
    {
        return this.topology.mostParts;
    }

    /** What the faces are in, in the order they are drawn; one can be left with no faces. */
    public int pieces()
    {
        return this.topology.pieces;
    }

    public List<GeometryFace> faces()
    {
        return Collections.unmodifiableList(this.topology.faces);
    }

    /** The bones that move some corner. */
    public List<String> bones()
    {
        return this.topology.names;
    }

    /** The edge that leaves each corner of a face, in {@link #edges}. */
    int[] edgesOf(int face)
    {
        return this.topology.faceEdges.get(face);
    }

    /** Every edge, once. */
    public List<GeometryEdge> edges()
    {
        if (this.edges == null)
        {
            this.edges = new ArrayList<>(this.topology.edgePlaces.size());

            for (int i = 0; i < this.topology.edgePlaces.size(); i++)
            {
                int a = this.topology.placeCorners.get(this.topology.edgePlaces.get(i)[0]);
                int b = this.topology.placeCorners.get(this.topology.edgePlaces.get(i)[1]);

                Vector3f from = this.position(a);
                Vector3f to = this.position(b);

                float length = this.measured ? from.distance(to) : this.topology.edgeLengths.get(i);

                this.edges.add(new GeometryEdge(this.bone(a), this.bone(b), from, to, length, GeometryEdge.texelsOf(length, this.measured ? 0F : this.topology.edgeTexels.get(i))));
            }
        }

        return this.edges;
    }

    String bone(int corner)
    {
        return this.topology.bones[corner];
    }

    private Vector3f position(int corner)
    {
        return new Vector3f(this.positions[corner * 3], this.positions[corner * 3 + 1], this.positions[corner * 3 + 2]);
    }

    /** Three for each corner. */
    float[] positions()
    {
        return this.positions;
    }

    float[] normals()
    {
        return this.normals;
    }

    /** Two for each corner. */
    float[] uvs()
    {
        return this.uvs;
    }

    /** Where the corners of the faces are. */
    GeometryKey placesKey()
    {
        if (this.placesKey == null)
        {
            GeometryKey places = new GeometryKey();

            for (float position : this.positions)
            {
                places.add(position);
            }

            /* A long list, for something that is asked about over and over */
            this.placesKey = new GeometryKey().add(places.hashCode()).add(this.positions.length);
        }

        return this.placesKey;
    }

    /** What does not change while a joint bends the faces or a shape key moves them: with the same one, a picture of their holes serves for both. */
    public Object joins()
    {
        return this.topology;
    }

    /**
     * @param fromRest from the space of the positions the faces were found with, without joints nor shape keys, to the one of these faces
     * @param last     another one of these faces, or {@code null}
     * @return the blocks of the faces in the order they are left out, with a tile for each face, or {@code null} when there are too many for a picture. It is not kept here
     */
    public HolePicture picture(HoleOrder order, Matrix4f fromRest, HolePicture last)
    {
        return HolePicture.again(this.straight(fromRest), order, null, last);
    }

    /** @return the same faces with no joint and no shape key, with their blocks as the {@link #picture} has them */
    GeometryMesh straight(Matrix4f fromRest)
    {
        float[] rest = this.topology.rest().clone();

        GeometryDriver.transform(rest, fromRest);

        return new GeometryMesh(this.topology, rest, this.normals, this.uvs);
    }

    /** The same for a shell that goes around a bone. */
    public HolePicture picture(HoleOrder order, ShellSpace shell, HolePicture last)
    {
        return HolePicture.again(this, order, shell, last);
    }

    /**
     * @param parts how many parts each edge is cut into, {@link #MAX_PARTS} at most
     * @param split whether each cell has points of its own
     */
    CutRest cut(int[] parts, boolean split)
    {
        CutMesh cut = this.topology.cut(parts, split);

        for (int i = 0; i < this.rests.size(); i++)
        {
            if (this.rests.get(i).cut() == cut)
            {
                this.rests.add(0, this.rests.remove(i));

                return this.rests.get(0);
            }
        }

        this.rests.add(0, new CutRest(this, cut));

        if (this.rests.size() > this.topology.maxCuts)
        {
            this.rests.remove(this.topology.maxCuts);
        }

        return this.rests.get(0);
    }
}
