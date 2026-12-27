package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;

import java.util.List;

/** The geometry of a limb when it is not the one it has at rest, with the buffer it is drawn from (made on the first draw that needs it). */
public abstract class LimbMesh
{
    protected float[] positions = new float[0];
    protected float[] normals = new float[0];
    protected float[] uvs = new float[0];
    private float[] box;
    private ModelVAO vao;
    /** The middles the buffer has. */
    private float[] middles;
    /** Whether the buffer still has a former shape, and whether it has other UVs too. */
    private boolean stale;
    private boolean staleUvs;
    /** Whether the buffer has the tangents of the shape: only a shader pack reads them, and they take as long as the shape itself. */
    private boolean tangents;

    /** Two for each corner: the middle on the texture of the whole face it is of. */
    protected abstract float[] getMiddles();

    /** The first corner and the number of corners of each piece. */
    protected abstract List<int[]> getPieces();

    /** What is left out of it when it is drawn, or {@code null} for nothing. */
    public Holes getHoles()
    {
        return null;
    }

    /** Where each corner is on the picture of the holes. */
    public int[] getSpots()
    {
        return null;
    }

    /**
     * @param deform all that the geometry modifiers do to it
     * @return its faces for what is stuck to them, or {@code null} when nothing is done to it
     */
    public GeometrySurface.Faces getFaces(BoneDeform deform)
    {
        return null;
    }

    /** The geometry is another one now. */
    protected final void change()
    {
        this.change(true);
    }

    /** @param uvs whether the UVs are others as well */
    protected final void change(boolean uvs)
    {
        this.box = null;
        this.stale = true;
        this.staleUvs |= uvs;
    }

    public final int getVertexCount()
    {
        return this.positions.length / 3;
    }

    /** Three per vertex, in the space of the vertices of the model (blocks). */
    public final float[] getPositions()
    {
        return this.positions;
    }

    public final float[] getNormals()
    {
        return this.normals;
    }

    public final float[] getUvs()
    {
        return this.uvs;
    }

    /** The box around the limb as min x, y, z then max x, y, z, in the space of its vertices; {@code null} when nothing of it is drawn. */
    public final float[] getBox()
    {
        if (this.box == null && this.positions.length > 0)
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
    public final ModelVAO getVao()
    {
        boolean packed = BBSRendering.isIrisShadersEnabled();

        if (this.vao == null || this.stale || packed && !this.tangents)
        {
            float[] tangents = packed ? BBSRendering.calculateTangents(this.positions, this.normals, this.uvs) : new float[this.getVertexCount() * 4];

            if (this.vao == null)
            {
                this.vao = new ModelVAO(new ModelVAOData(this.positions, this.normals, tangents, this.uvs));
            }
            else
            {
                this.vao.updateGeometry(this.positions, this.normals, tangents);

                if (this.staleUvs)
                {
                    this.vao.setTexCoords(this.uvs);
                }
            }

            if (this.middles != this.getMiddles())
            {
                this.middles = this.getMiddles();
                this.vao.setMidTexCoords(this.middles);
            }

            CubicVAOBuilderRenderer.setPieces(this.vao, this.getPieces(), this.positions);

            this.tangents = packed;
            this.stale = false;
            this.staleUvs = false;
        }

        this.vao.setHoles(this.getHoles(), this.getSpots());

        return this.vao;
    }

    private void deleteVao()
    {
        if (this.vao != null)
        {
            this.vao.delete();
            this.vao = null;
            this.middles = null;
        }
    }

    void delete()
    {
        this.deleteVao();
        this.change();
    }
}
