package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The bent versions of a VAO that was made from a limb (the shells of its outline). The VAO owns them and deletes them with
 * itself. The last angles are kept, as for the limb. Render thread only.
 */
public final class BentVaos
{
    private static final int MAX_SHAPES = 8;

    private final ModelVAO source;
    private final List<Shape> shapes = new ArrayList<>();
    private BoneBend joint;
    private BendMesh mesh;
    /** The triangles of the mesh in the order they are drawn, so each piece is together. */
    private int[] order;
    private byte[] sides;
    private int[] pieceFirst;
    private int[] pieceCount;
    /** The piece of the source each piece was cut from, and its place along the limb. */
    private int[] pieceSource;
    private float[] piecePosition;

    private static final class Shape
    {
        private final Vector3f angle = new Vector3f();
        private float[] positions;
        private ModelVAO vao;
    }

    /** @return the VAO as the limb is bent now: itself when the limb is straight, or when it does not keep its data */
    public static ModelVAO of(ModelVAO vao, ModelGroup group)
    {
        BendDeformer deformer = vao == null || vao.getData() == null ? null : group.createDeformer();

        return deformer == null ? vao : vao.getBent().get(group, deformer);
    }

    BentVaos(ModelVAO source)
    {
        this.source = source;
    }

    private ModelVAO get(ModelGroup group, BendDeformer deformer)
    {
        BoneBend joint = group.getLimb().joint;
        Vector3f angle = group.getBendAngle(new Vector3f());

        if (!joint.equals(this.joint))
        {
            this.delete();
            this.joint = joint.copy();
            this.cut(group);
        }

        for (int i = 0; i < this.shapes.size(); i++)
        {
            Shape shape = this.shapes.get(i);

            if (shape.angle.equals(angle))
            {
                this.shapes.add(0, this.shapes.remove(i));

                return shape.vao;
            }
        }

        Shape shape = this.shapes.size() < MAX_SHAPES ? new Shape() : this.shapes.remove(this.shapes.size() - 1);

        shape.angle.set(angle);
        this.bend(shape, group, deformer);
        this.shapes.add(0, shape);

        return shape.vao;
    }

    private void cut(ModelGroup group)
    {
        ModelVAOData data = this.source.getData();

        this.mesh = new BendMesh(group, this.joint, data.vertices(), data.normals(), data.texCoords());

        int triangles = this.mesh.getVertexCount() / 3;
        int[] pieces = new int[triangles];
        int[] slices = new int[triangles];

        for (int i = 0; i < triangles; i++)
        {
            pieces[i] = this.source.getPieceOf(this.mesh.getSources()[i] * 3);

            /* A wall is seen from one side of its face, and each slice of a bent face has a side of its own */
            if (this.source.getPlanes() != null)
            {
                float slice = ((this.mesh.getPosition(i) - this.joint.offset) / this.joint.getSpan() + 0.5F) * BendMesh.SLICES;

                slices[i] = Math.max(-1, Math.min(BendMesh.SLICES, (int) Math.floor(slice)));
            }
        }

        this.order = IntStream.range(0, triangles).boxed()
            .sorted(Comparator.<Integer>comparingInt((i) -> pieces[i]).thenComparingInt((i) -> slices[i]))
            .mapToInt(Integer::intValue).toArray();
        this.setPieces(pieces, slices);

        byte[] sides = this.source.getSides();

        this.sides = sides == null ? null : new byte[triangles * 3];

        for (int i = 0; sides != null && i < triangles; i++)
        {
            for (int j = 0; j < 3; j++)
            {
                this.sides[i * 3 + j] = sides[this.mesh.getSources()[this.order[i]] * 3];
            }
        }
    }

    private void setPieces(int[] pieces, int[] slices)
    {
        List<int[]> ranges = new ArrayList<>();

        for (int i = 0; i < this.order.length; i++)
        {
            int triangle = this.order[i];
            int[] last = ranges.isEmpty() ? null : ranges.get(ranges.size() - 1);

            if (last == null || last[2] != pieces[triangle] || last[3] != slices[triangle])
            {
                ranges.add(new int[] {i * 3, 3, pieces[triangle], slices[triangle]});
            }
            else
            {
                last[1] += 3;
            }
        }

        this.pieceFirst = ranges.stream().mapToInt((range) -> range[0]).toArray();
        this.pieceCount = ranges.stream().mapToInt((range) -> range[1]).toArray();
        this.pieceSource = ranges.stream().mapToInt((range) -> range[2]).toArray();
        this.piecePosition = new float[ranges.size()];

        for (int i = 0; i < this.piecePosition.length; i++)
        {
            this.piecePosition[i] = this.joint.offset + this.joint.getSpan() * ((ranges.get(i)[3] + 0.5F) / BendMesh.SLICES - 0.5F);
        }
    }

    private float[] reorder(float[] values, int perTriangle)
    {
        float[] ordered = new float[values.length];

        for (int i = 0; i < this.order.length; i++)
        {
            System.arraycopy(values, this.order[i] * perTriangle, ordered, i * perTriangle, perTriangle);
        }

        return ordered;
    }

    private void bend(Shape shape, ModelGroup group, BendDeformer deformer)
    {
        float[] positions = new float[this.mesh.getVertexCount() * 3];
        float[] normals = new float[positions.length];

        float[] uvs = new float[this.mesh.getVertexCount() * 2];

        this.mesh.deform(deformer, positions, normals, uvs);
        shape.positions = this.reorder(positions, 9);
        normals = this.reorder(normals, 9);
        uvs = this.reorder(uvs, 6);

        if (shape.vao == null)
        {
            shape.vao = new ModelVAO(new ModelVAOData(shape.positions, normals, new float[this.mesh.getVertexCount() * 4], uvs)).setSides(this.sides);
            shape.vao.setPieces(this.pieceFirst, this.pieceCount, new float[this.pieceFirst.length * 3]);
        }
        else
        {
            shape.vao.updateGeometry(shape.positions, normals);
            shape.vao.setTexCoords(uvs);
        }

        shape.vao.setPositions(shape.positions);
        /* What moves the points of the limb goes on from here */
        shape.vao.setData(new ModelVAOData(shape.positions, normals, null, uvs));

        if (this.source.getPlanes() != null)
        {
            shape.vao.setPlanes(this.bendPlanes(group.getLimb().initial.pivot, deformer));
        }
    }

    private float[] bendPlanes(Vector3f pivot, BendDeformer deformer)
    {
        float[] rest = this.source.getPlanes();
        float[] planes = new float[this.pieceFirst.length * 4];
        Quaternionf toLimb = this.joint.frame.conjugate(new Quaternionf());

        for (int i = 0; i < this.pieceFirst.length; i++)
        {
            int from = this.pieceSource[i] * 4;
            Vector3f normal = new Vector3f(rest[from], rest[from + 1], rest[from + 2]);
            Vector3f point = new Vector3f(normal).mul(rest[from + 3] * 16F).sub(pivot);
            Matrix4f turn = deformer.getMatrix(this.piecePosition[i], new Matrix4f()).rotate(toLimb);

            turn.transformPosition(point).add(pivot).div(16F);
            turn.transformDirection(normal);

            planes[i * 4] = normal.x;
            planes[i * 4 + 1] = normal.y;
            planes[i * 4 + 2] = normal.z;
            planes[i * 4 + 3] = normal.dot(point);
        }

        return planes;
    }

    void delete()
    {
        for (Shape shape : this.shapes)
        {
            shape.vao.delete();
        }

        this.shapes.clear();
        this.joint = null;
    }
}
