package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The boxes around the faces of the limbs of a model at rest, without shape keys, in the space they are drawn in (blocks). Made once for each limb.
 */
public final class LimbBoxes
{
    private final Map<ModelGroup, AABB> boxes = new HashMap<>();

    /** @return the box, or {@code null} for a limb without faces */
    public AABB get(ModelGroup group)
    {
        /* A limb without faces is remembered too */
        if (!this.boxes.containsKey(group))
        {
            this.boxes.put(group, compute(group));
        }

        return this.boxes.get(group);
    }

    public void clear()
    {
        this.boxes.clear();
    }

    private static AABB compute(ModelGroup group)
    {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (ModelCube cube : group.cubes)
        {
            MatrixStack stack = turned(cube.pivot, cube.rotate);

            for (ModelQuad quad : cube.quads)
            {
                for (ModelVertex vertex : quad.vertices)
                {
                    grow(stack, vertex.vertex, min, max);
                }
            }
        }

        for (ModelMesh mesh : group.meshes)
        {
            MatrixStack stack = turned(mesh.origin, mesh.rotate);

            for (Vector3f vertex : mesh.baseData.vertices)
            {
                grow(stack, new Vector3f(vertex).div(16F), min, max);
            }
        }

        return min.x > max.x ? null : AABB.fromTwoPoints(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    private static MatrixStack turned(Vector3f pivot, Vector3f rotate)
    {
        MatrixStack stack = new MatrixStack();

        CubicCubeRenderer.moveToPivot(stack, pivot);
        CubicCubeRenderer.rotate(stack, rotate);
        CubicCubeRenderer.moveBackFromPivot(stack, pivot);

        return stack;
    }

    private static void grow(MatrixStack stack, Vector3f vertex, Vector3f min, Vector3f max)
    {
        Vector3f point = stack.peek().getPositionMatrix().transformPosition(vertex, new Vector3f());

        min.min(point);
        max.max(point);
    }
}
