package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import org.joml.Vector3f;

/** The geometry of a limb bent by one angle, with the buffer it is drawn from (made on the first draw that needs it). */
public final class BentLimb
{
    private final Vector3f angle = new Vector3f();
    private ShapeKeys keys;
    private BendMesh mesh;
    private float[] positions = new float[0];
    private float[] normals = new float[0];
    private float[] uvs = new float[0];
    private float[] box;
    private ModelVAO vao;
    /** Whether the buffer still has the shape of a former angle. */
    private boolean stale;

    boolean matches(Vector3f angle, ShapeKeys keys)
    {
        return this.mesh != null && this.angle.equals(angle) && (keys == null ? this.keys == null : keys.equals(this.keys));
    }

    void bend(BendMesh mesh, BendDeformer deformer, Vector3f angle, ShapeKeys keys)
    {
        if (this.mesh != mesh)
        {
            this.delete();
            this.mesh = mesh;
            this.positions = new float[mesh.getVertexCount() * 3];
            this.normals = new float[mesh.getVertexCount() * 3];
            this.uvs = new float[mesh.getVertexCount() * 2];
        }

        this.angle.set(angle);
        this.keys = keys == null ? null : keys.copy();
        this.stale = true;
        this.box = null;

        mesh.deform(deformer, this.positions, this.normals, this.uvs);
    }

    public int getVertexCount()
    {
        return this.mesh.getVertexCount();
    }

    /** Three per vertex, in the space of the vertices of the model (blocks). */
    public float[] getPositions()
    {
        return this.positions;
    }

    public float[] getNormals()
    {
        return this.normals;
    }

    public float[] getUvs()
    {
        return this.uvs;
    }

    /** The box around the limb as min x, y, z then max x, y, z, in the space of its vertices. */
    public float[] getBox()
    {
        if (this.box == null)
        {
            this.box = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

            for (int i = 0; i < this.positions.length; i++)
            {
                this.box[i % 3] = Math.min(this.box[i % 3], this.positions[i]);
                this.box[i % 3 + 3] = Math.max(this.box[i % 3 + 3], this.positions[i]);
            }
        }

        return this.box;
    }

    /** Render thread only. */
    public ModelVAO getVao()
    {
        if (this.vao == null || this.stale)
        {
            float[] tangents = BBSRendering.calculateTangents(this.positions, this.normals, this.uvs);

            if (this.vao == null)
            {
                this.vao = new ModelVAO(new ModelVAOData(this.positions, this.normals, tangents, this.uvs));
                this.vao.setMidTexCoords(this.mesh.getMiddles());
            }
            else
            {
                this.vao.updateGeometry(this.positions, this.normals, tangents);
                this.vao.setTexCoords(this.uvs);
            }

            CubicVAOBuilderRenderer.setPieces(this.vao, this.mesh.getPieces(), this.positions);

            this.stale = false;
        }

        return this.vao;
    }

    void delete()
    {
        if (this.vao != null)
        {
            this.vao.delete();
            this.vao = null;
        }

        this.mesh = null;
        this.keys = null;
    }
}
