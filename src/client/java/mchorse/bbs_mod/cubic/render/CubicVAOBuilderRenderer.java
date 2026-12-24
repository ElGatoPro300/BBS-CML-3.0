package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import java.util.List;
import java.util.Map;

public class CubicVAOBuilderRenderer implements ICubicRenderer
{
    private Map<ModelGroup, ModelVAO> model;

    /** Stores the vertex range of every piece and the center of the box around its vertices. */
    static void setPieces(ModelVAO limb, List<int[]> pieces, float[] vertices)
    {
        int[] first = new int[pieces.size()];
        int[] count = new int[pieces.size()];
        float[] centers = new float[pieces.size() * 3];

        for (int i = 0; i < pieces.size(); i++)
        {
            float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
            float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

            first[i] = pieces.get(i)[0];
            count[i] = pieces.get(i)[1];

            for (int v = first[i]; v < first[i] + count[i]; v++)
            {
                for (int axis = 0; axis < 3; axis++)
                {
                    float value = vertices[v * 3 + axis];

                    min[axis] = Math.min(min[axis], value);
                    max[axis] = Math.max(max[axis], value);
                }
            }

            for (int axis = 0; axis < 3; axis++)
            {
                centers[i * 3 + axis] = (min[axis] + max[axis]) / 2F;
            }
        }

        limb.setPieces(first, count, centers);
    }

    public CubicVAOBuilderRenderer(Map<ModelGroup, ModelVAO> model)
    {
        this.model = model;
    }

    @Override
    public void applyParentBend(MatrixStack stack, ModelGroup group)
    {}

    @Override
    public void applyGroupTransformations(MatrixStack stack, ModelGroup group)
    {}

    @Override
    public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
    {
        LimbTriangles triangles = LimbTriangles.of(group, model, null);

        if (!triangles.isEmpty())
        {
            float[] tangents = BBSRendering.calculateTangents(triangles.positions(), triangles.normals(), triangles.uvs());
            ModelVAO limb = new ModelVAO(new ModelVAOData(triangles.positions(), triangles.normals(), tangents, triangles.uvs()));

            setPieces(limb, triangles.pieces(), triangles.positions());
            this.model.put(group, limb);
        }

        return false;
    }
}
