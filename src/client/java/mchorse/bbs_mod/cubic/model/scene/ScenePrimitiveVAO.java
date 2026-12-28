package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.bobj.BOBJMeshPart;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import java.util.List;
import java.util.Map;

/** Applies actor morphs to the bind geometry before the common CPU skinning pass. */
final class ScenePrimitiveVAO extends BOBJModelVAO
{
    private final SceneMeshCompiler.Mesh mesh;
    /** The meshes of the scene, this one included: what is one surface may be several, with a material each. */
    private final List<ScenePrimitiveVAO> scene;
    /** The mesh with no pose. */
    private final BOBJMeshPart part;
    private final float[] units;
    private final float[] residentWeights;
    private int shapeVersion;

    public ScenePrimitiveVAO(SceneMeshCompiler.Mesh mesh, BOBJMeshPart part, List<ScenePrimitiveVAO> scene)
    {
        super(mesh.data());
        this.mesh = mesh;
        this.scene = scene;
        this.part = part;
        this.units = part.units();
        this.residentWeights = new float[mesh.morphs().size()];
    }

    /** How many times the shape keys changed the mesh. */
    int getShapeVersion()
    {
        return this.shapeVersion;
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
        this.shapeVersion += 1;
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
    protected void processData(float[] newVertices, float[] newNormals)
    {
        /* Imported FBX/glTF scenes often carry centimetre-to-metre root/node scales (e.g. 0.01 or 100);
         * normalizing deformed normals keeps Iris shader lighting and tangent computation unit-length. */
        for (int offset = 0; offset + 2 < newNormals.length; offset += 3)
        {
            float nx = newNormals[offset];
            float ny = newNormals[offset + 1];
            float nz = newNormals[offset + 2];
            float lenSq = nx * nx + ny * ny + nz * nz;

            if (lenSq > 1E-12F)
            {
                float invLen = (float) (1D / Math.sqrt(lenSq));

                newNormals[offset] = nx * invLen;
                newNormals[offset + 1] = ny * invLen;
                newNormals[offset + 2] = nz * invLen;
            }
        }
    }

    @Override
    protected int facesToCut()
    {
        int faces = 0;

        for (ScenePrimitiveVAO each : this.scene)
        {
            faces += each.ownFacesToCut();
        }

        return faces;
    }

    private int ownFacesToCut()
    {
        return super.facesToCut();
    }

    /** The shape keys are written over the mesh. */
    @Override
    protected float[] bindPositions()
    {
        return this.mesh.bindPositions();
    }

    @Override
    protected float[] bindNormals()
    {
        return this.mesh.bindNormals();
    }

    @Override
    protected float[] placedPositions()
    {
        return this.part.sized().positions();
    }

    @Override
    protected float[] units()
    {
        return this.units;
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
