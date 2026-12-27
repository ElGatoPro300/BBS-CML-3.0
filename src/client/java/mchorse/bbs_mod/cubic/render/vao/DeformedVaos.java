package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDriver;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleOrder;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoledFaces;
import mchorse.bbs_mod.modifiers.geometry.mesh.ShellSpace;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The versions of a VAO made around a limb (the shells of its outline) that follow the points of the limb when a geometry modifier moves them. The VAO owns
 * them and deletes them with itself, and it can be one that {@link BentVaos} made. The last shapes are kept, as for the limb. Render thread only.
 */
public final class DeformedVaos
{
    private static final int MAX_SHAPES = 8;
    /** Parts of each side of a flat bone that say by themselves which side of it is seen. */
    private static final int REGIONS = 4;

    private final ModelVAO source;
    private final List<Shape> shapes = new ArrayList<>();
    private final HolePictures pictures = new HolePictures();
    private GeometryMesh faces;
    /** The triangles of the source in the order they are given to the engine, so each piece is together. */
    private int[] order;
    /** The first corner and the number of corners of each piece, the piece of the source it is a part of, and its middle at rest. */
    private List<int[]> pieces;
    private int[] pieceSource;
    private Vector3f[] middles;

    private static final class Shape
    {
        private GeometryKey key;
        private ModelVAO vao;
        private DeformedMesh mesh;
    }

    /** What is known of one nothing is done to. */
    private static final GeometryKey STILL = new GeometryKey();

    /**
     * @param deform what is done to the limb, or {@code null}
     * @param shell  where the VAO is, around the limb as it is posed, or {@code null} when it is the limb itself
     * @return the VAO as it goes around the limb now: itself when nothing is asked of the faces of the limb, or when it does not keep its data. A shell has what it loses apart, for the program that
     *         draws it to leave it out, when that is possible
     */
    public static ModelVAO of(ModelVAO vao, String bone, BoneDeform deform, ShellSpace shell)
    {
        if (vao == null || vao.getData() == null || deform == null)
        {
            return vao;
        }

        HoledFaces holed = shell == null || !Holes.areSupportedByBlocks() ? null : HoledFaces.ofBent(deform);
        ModelVAO apart = holed == null ? null : vao.getDeformed().getHoled(bone, holed, shell, shell.key(deform));

        return apart == null ? vao.getDeformed().get(bone, deform, shell) : apart;
    }

    /**
     * The same with what it loses told apart, to be drawn right away with a program that knows of the holes: all the copies of a form can share it.
     *
     * @return {@code null} when it loses nothing, or that cannot be told
     */
    public static ModelVAO holed(ModelVAO vao, String bone, BoneDeform deform)
    {
        HoledFaces holed = vao == null || vao.getData() == null ? null : HoledFaces.of(deform);

        return holed == null ? null : vao.getDeformed().getHoled(bone, holed, null, null);
    }

    private static float[] reorder(float[] values, int[] order, int perTriangle)
    {
        float[] ordered = new float[values.length];

        for (int i = 0; i < order.length; i++)
        {
            System.arraycopy(values, order[i] * perTriangle, ordered, i * perTriangle, perTriangle);
        }

        return ordered;
    }

    private static float[] restNormals(DeformedMesh mesh, ModelVAOData data, int[] order)
    {
        float[] normals = new float[mesh.normals().length];

        for (int i = 0; i < normals.length; i++)
        {
            normals[i] = data.normals()[order[mesh.sources()[i / 9]] * 9 + i % 3];
        }

        return normals;
    }

    DeformedVaos(ModelVAO source)
    {
        this.source = source;
    }

    /** @param around what the blocks of the shell depend on, or {@code null} with no shell */
    private ModelVAO getHoled(String bone, HoledFaces holed, ShellSpace shell, GeometryKey around)
    {
        if (this.faces == null)
        {
            this.gather(bone);
        }

        HoleOrder order = holed.order();
        HolePicture picture = this.pictures.get(around == null ? order.key() : new GeometryKey().add(order.key()).add(around), (last) -> shell == null ? this.faces.picture(order, new Matrix4f(), last) : this.faces.picture(order, shell, last));

        if (picture == null)
        {
            return null;
        }

        BoneDeform deform = holed.shape() != null && holed.shape().moves() ? holed.shape() : null;
        Shape shape = this.shapeOf(bone, deform, deform == null ? STILL : deform.key(), shell);

        shape.vao.setHoles(new Holes(HoleTextures.of(picture), order.amounts(picture.box())), shape.mesh.spots().apply(picture));

        return shape.vao;
    }

    private ModelVAO get(String bone, BoneDeform deform, ShellSpace shell)
    {
        if (this.faces == null)
        {
            this.gather(bone);
        }

        Shape shape = this.shapeOf(bone, deform, deform.key(), shell);

        /* It may have been one with its holes apart before */
        shape.vao.setHoles(null, null);

        return shape.vao;
    }

    private Shape shapeOf(String bone, BoneDeform deform, GeometryKey key, ShellSpace shell)
    {
        for (int i = 0; i < this.shapes.size(); i++)
        {
            Shape shape = this.shapes.get(i);

            if (shape.key.equals(key))
            {
                this.shapes.add(0, this.shapes.remove(i));

                return shape;
            }
        }

        Shape shape = this.shapes.size() < MAX_SHAPES ? new Shape() : this.shapes.remove(this.shapes.size() - 1);

        shape.key = key;
        this.deform(shape, bone, deform, shell);
        this.shapes.add(0, shape);

        return shape;
    }

    private void gather(String bone)
    {
        ModelVAOData data = this.source.getData();
        int triangles = data.vertices().length / 9;
        int[] groups = new int[triangles];

        for (int i = 0; i < triangles; i++)
        {
            groups[i] = this.source.getPieceOf(i * 3) * REGIONS * REGIONS + (this.source.getPlanes() == null ? 0 : this.region(data.vertices(), i));
        }

        /* The order inside of a piece is kept: the last one drawn is on top */
        this.order = IntStream.range(0, triangles).boxed().sorted(Comparator.comparingInt((i) -> groups[i])).mapToInt(Integer::intValue).toArray();
        this.pieces = new ArrayList<>();

        List<Integer> sources = new ArrayList<>();
        float[] positions = reorder(data.vertices(), this.order, 9);

        for (int i = 0; i < triangles; i++)
        {
            int group = groups[this.order[i]];

            if (i == 0 || group != groups[this.order[i - 1]])
            {
                this.pieces.add(new int[] {i * 3, 0});
                sources.add(group / REGIONS / REGIONS);
            }

            this.pieces.get(this.pieces.size() - 1)[1] += 3;
        }

        this.pieceSource = sources.stream().mapToInt(Integer::intValue).toArray();
        this.middles = this.pieces.stream().map((piece) -> middleOf(positions, piece[0], piece[1])).toArray(Vector3f[]::new);
        this.faces = GeometryMesh.ofTriangles(bone, positions, reorder(data.normals(), this.order, 9), reorder(data.texCoords(), this.order, 6), this.pieces, positions);
    }

    /** The part of its flat bone a triangle is in: once the bone is not flat, each part is seen from a side of its own. */
    private int region(float[] positions, int triangle)
    {
        int piece = this.source.getPieceOf(triangle * 3);
        int first = this.source.getPieceFirst(piece) * 3;
        int end = this.source.getPieceEnd(piece) * 3;
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        Vector3f corner = new Vector3f();

        for (int i = first; i < end; i += 3)
        {
            corner.set(positions[i], positions[i + 1], positions[i + 2]);
            min.min(corner);
            max.max(corner);
        }

        Vector3f size = max.sub(min);
        Vector3f at = middleOf(positions, triangle * 3, 3).sub(min);
        float[] planes = this.source.getPlanes();
        int across = new Vector3f(planes[piece * 4], planes[piece * 4 + 1], planes[piece * 4 + 2]).maxComponent();
        int region = 0;

        for (int axis = 0; axis < 3; axis++)
        {
            if (axis != across && size.get(axis) > 0F)
            {
                region = region * REGIONS + Math.max(0, Math.min(REGIONS - 1, (int) (at.get(axis) / size.get(axis) * REGIONS)));
            }
        }

        return region;
    }

    private static Vector3f middleOf(float[] positions, int first, int count)
    {
        Vector3f middle = new Vector3f();

        for (int i = first; i < first + count; i++)
        {
            middle.add(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]);
        }

        return middle.div(count);
    }

    private void deform(Shape shape, String bone, BoneDeform deform, ShellSpace shell)
    {
        DeformedMesh mesh = GeometryDriver.runShell(this.faces, deform, shell);

        shape.mesh = mesh;

        /* A shell has no relief of a shader pack and no glint of its own; a form that is only a VAO (an extruded image) has both */
        boolean whole = this.source.hasFormUv();
        float[] tangents = whole ? BBSRendering.calculateTangents(mesh.positions(), mesh.normals(), mesh.uvs()) : new float[mesh.corners() * 4];
        ModelVAOData data = new ModelVAOData(mesh.positions(), mesh.normals(), tangents, mesh.uvs());

        if (shape.vao == null)
        {
            shape.vao = new ModelVAO(data);
        }
        else
        {
            shape.vao.updateGeometry(mesh.positions(), mesh.normals(), tangents);
            shape.vao.setTexCoords(mesh.uvs());
        }

        if (whole)
        {
            /* The pattern stays on the form while it moves */
            shape.vao.keepFormUvSource(() -> new ModelVAOData(mesh.positions(), mesh.normals(), tangents, ModelVAOData.formUv(mesh.rest(), restNormals(mesh, this.source.getData(), this.order))));
        }

        shape.vao.setMidTexCoords(mesh.middles());
        shape.vao.setSides(this.sidesOf(mesh));
        shape.vao.setPieces(mesh.first(), mesh.count(), new float[mesh.first().length * 3]);
        /* The colors of a gradient are measured at rest, or it would slide over the limb */
        shape.vao.setPositions(mesh.rest());

        if (this.source.getPlanes() != null && deform != null)
        {
            shape.vao.setPlanes(this.planesOf(bone, deform));
        }
    }

    private byte[] sidesOf(DeformedMesh mesh)
    {
        byte[] sides = this.source.getSides();

        if (sides == null)
        {
            return null;
        }

        byte[] deformed = new byte[mesh.corners()];

        for (int i = 0; i < deformed.length; i++)
        {
            deformed[i] = sides[this.order[mesh.sources()[i / 3]] * 3];
        }

        return deformed;
    }

    private float[] planesOf(String bone, BoneDeform deform)
    {
        float[] rest = this.source.getPlanes();
        float[] planes = new float[this.pieces.size() * 4];

        for (int i = 0; i < this.pieceSource.length; i++)
        {
            int from = this.pieceSource[i] * 4;
            Vector3f normal = new Vector3f(rest[from], rest[from + 1], rest[from + 2]);
            Vector3f point = new Vector3f(this.middles[i]);

            /* The middle of the walls, on the face they stand on */
            point.sub(new Vector3f(normal).mul(normal.dot(point) - rest[from + 3]));

            Matrix4f near = GeometryDriver.near(bone, deform, point);

            near.transformPosition(point);
            near.normal(new Matrix3f()).transform(normal).normalize();

            planes[i * 4] = normal.x;
            planes[i * 4 + 1] = normal.y;
            planes[i * 4 + 2] = normal.z;
            planes[i * 4 + 3] = normal.dot(point);
        }

        return planes;
    }

    void delete()
    {
        this.shapes.forEach((shape) -> shape.vao.delete());
        this.shapes.clear();
        this.faces = null;
    }
}
