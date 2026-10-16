package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import java.util.Map;

/** Applies actor morphs to the bind geometry before the common CPU skinning pass. */
final class ScenePrimitiveVAO extends BOBJModelVAO
{
    private final SceneMeshCompiler.Mesh mesh;
    private final float[] residentWeights;

    public ScenePrimitiveVAO(SceneMeshCompiler.Mesh mesh)
    {
        super(mesh.data());
        this.mesh = mesh;
        this.residentWeights = new float[mesh.morphs().size()];
    }

    public void morph(ShapeKeys keys, float[] animated)
    {
        boolean changed = false;
        int index = 0;

        for (String name : this.mesh.morphs().keySet())
        {
            float weight = keys != null && keys.shapeKeys.containsKey(name) ? keys.shapeKeys.get(name) : index < animated.length ? animated[index] : 0F;
            changed |= this.residentWeights[index] != weight;
            this.residentWeights[index++] = weight;
        }

        if (!changed) return;
        System.arraycopy(this.mesh.bindPositions(), 0, this.data.posData, 0, this.data.posData.length);
        System.arraycopy(this.mesh.bindNormals(), 0, this.data.normData, 0, this.data.normData.length);
        index = 0;

        for (Map.Entry<String, ModelScene.Morph> entry : this.mesh.morphs().entrySet())
        {
            float weight = this.residentWeights[index++];
            ModelScene.Morph morph = entry.getValue();

            for (int component = 0; component < this.data.posData.length; component++)
            {
                this.data.posData[component] += morph.positions()[component] * weight;
                this.data.normData[component] += morph.normals()[component] * weight;
            }
        }

        if (this.mesh.source().normals().length == 0)
        {
            float[] normals = SceneMeshCompiler.normals(this.data.posData);
            System.arraycopy(normals, 0, this.data.normData, 0, normals.length);
        }

        this.invalidateGeometry();
    }

    @Override
    protected boolean supportsPoseReuse()
    {
        return true;
    }

    @Override
    protected boolean supportsGpuSkinning()
    {
        return this.mesh.morphs().isEmpty();
    }
}
