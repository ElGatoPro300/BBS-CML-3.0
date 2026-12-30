package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.CollectionUtils;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The faces of a limb at rest as the triangles that are drawn, in the space of the limb. Whatever needs them (its buffer, the geometry modifiers) takes them
 * from here, so a modifier that makes other faces has one place to do it.
 *
 * @param positions three for each corner, in blocks
 * @param uvs       two for each corner
 * @param pieces    the first corner and the number of corners of each cube that has any, and of the meshes together
 */
public record LimbTriangles(float[] positions, float[] normals, float[] uvs, List<int[]> pieces)
{
    /** Gathers them, one corner after the other. */
    private static final class Gatherer
    {
        private final List<Float> positions = new ArrayList<>();
        private final List<Float> normals = new ArrayList<>();
        private final List<Float> uvs = new ArrayList<>();
        private final List<int[]> pieces = new ArrayList<>();
        private final MatrixStack stack = new MatrixStack();

        private void cube(ModelCube cube)
        {
            this.turn(cube.pivot, cube.rotate);

            for (ModelQuad quad : cube.quads)
            {
                if (quad.vertices.size() == 4)
                {
                    for (int corner : new int[] {0, 1, 2, 0, 2, 3})
                    {
                        this.corner(quad.vertices.get(corner), quad.normalOf(quad.vertices.get(corner)));
                    }
                }
            }

            this.stack.pop();
        }

        private void mesh(ModelMesh mesh, Model model, ShapeKeys keys)
        {
            Vector3f position = new Vector3f();
            Vector3f normal = new Vector3f();
            Vector2f uv = new Vector2f();
            ModelVertex vertex = new ModelVertex();

            this.turn(mesh.origin, mesh.rotate);

            for (int i = 0, c = mesh.baseData.vertices.size() / 3 * 3; i < c; i++)
            {
                mesh.readVertex(i, keys, position, normal, uv);
                vertex.set(position, uv, model);
                this.corner(vertex, normal);
            }

            this.stack.pop();
        }

        private void turn(Vector3f pivot, Vector3f rotate)
        {
            this.stack.push();
            CubicCubeRenderer.moveToPivot(this.stack, pivot);
            CubicCubeRenderer.rotate(this.stack, rotate);
            CubicCubeRenderer.moveBackFromPivot(this.stack, pivot);
        }

        private void corner(ModelVertex vertex, Vector3f normal)
        {
            Vector3f at = this.stack.peek().getPositionMatrix().transformPosition(vertex.vertex, new Vector3f());
            Vector3f turned = this.stack.peek().getNormalMatrix().transform(normal, new Vector3f());

            for (int axis = 0; axis < 3; axis++)
            {
                this.positions.add(at.get(axis));
                this.normals.add(turned.get(axis));
            }

            this.uvs.add(vertex.uv.x);
            this.uvs.add(vertex.uv.y);
        }

        /** What was gathered since the last piece is one. */
        private void piece()
        {
            int[] last = this.pieces.isEmpty() ? new int[2] : this.pieces.get(this.pieces.size() - 1);
            int first = last[0] + last[1];
            int count = this.positions.size() / 3 - first;

            if (count > 0)
            {
                this.pieces.add(new int[] {first, count});
            }
        }
    }

    /** @param keys the shape keys the meshes are read with, or {@code null} */
    public static LimbTriangles of(ModelGroup group, Model model, ShapeKeys keys)
    {
        Gatherer gatherer = new Gatherer();

        for (ModelCube cube : group.cubes)
        {
            gatherer.cube(cube);
            gatherer.piece();
        }

        for (ModelMesh mesh : group.meshes)
        {
            gatherer.mesh(mesh, model, keys);
        }

        gatherer.piece();

        return new LimbTriangles(
            CollectionUtils.toArray(gatherer.positions), CollectionUtils.toArray(gatherer.normals), CollectionUtils.toArray(gatherer.uvs), gatherer.pieces
        );
    }

    /** @return the values of the triangles that are kept, or the same ones when {@code kept} is {@code null} */
    static float[] pick(float[] values, boolean[] kept)
    {
        if (kept == null || kept.length == 0)
        {
            return values;
        }

        int size = values.length / kept.length;
        float[] picked = new float[values.length];
        int count = 0;

        for (int i = 0; i < kept.length; i++)
        {
            if (kept[i])
            {
                System.arraycopy(values, i * size, picked, count, size);
                count += size;
            }
        }

        return Arrays.copyOf(picked, count);
    }

    /**
     * @param kept for each triangle whether it stays, or {@code null} for all of them
     * @return the same without the others. The pieces are as many: one can have nothing left
     */
    LimbTriangles only(boolean[] kept)
    {
        if (kept == null)
        {
            return this;
        }

        List<int[]> pieces = new ArrayList<>();
        int first = 0;

        for (int[] piece : this.pieces)
        {
            int count = 0;

            for (int i = piece[0] / 3; i < (piece[0] + piece[1]) / 3; i++)
            {
                count += kept[i] ? 3 : 0;
            }

            pieces.add(new int[] {first, count});
            first += count;
        }

        return new LimbTriangles(pick(this.positions, kept), pick(this.normals, kept), pick(this.uvs, kept), pieces);
    }

    public boolean isEmpty()
    {
        return this.positions.length == 0;
    }
}
