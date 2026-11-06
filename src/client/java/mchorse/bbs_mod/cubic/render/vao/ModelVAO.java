package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;

import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Vector3f;

import org.lwjgl.opengl.GL30;

public class ModelVAO implements IModelVAO
{
    private int vao;
    private int vao2;
    private final int[] buffers = new int[5];
    private int count;
    /* Vertex ranges of the pieces of the limb (a cube each, then the meshes together) and their centers, in limb space. */
    private int[] pieceFirst = new int[0];
    private int[] pieceCount = new int[0];
    private float[] pieceCenters = new float[0];
    /* The geometry with its positions as UV (the Form mapping of the glint under a shader pack), made on first use for the VAOs that keep their data */
    private ModelVAOData formUvSource;
    private ModelVAO formUv;

    public ModelVAO(ModelVAOData data)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.upload(data);

        GL30.glBindVertexArray(currentVAO);
    }

    public void delete()
    {
        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
            this.vao = 0;
        }

        if (this.vao2 != 0)
        {
            GL30.glDeleteVertexArrays(this.vao2);
            this.vao2 = 0;
        }

        for (int i = 0; i < this.buffers.length; i++)
        {
            if (this.buffers[i] != 0)
            {
                GL30.glDeleteBuffers(this.buffers[i]);
                this.buffers[i] = 0;
            }
        }

        this.count = 0;

        if (this.formUv != null)
        {
            this.formUv.delete();
            this.formUv = null;
        }
    }

    public void upload(ModelVAOData data)
    {
        this.delete();
        this.vao = GL30.glGenVertexArrays();
        this.vao2 = GL30.glGenVertexArrays();

        GL30.glBindVertexArray(this.vao);

        int vertexBuffer = this.buffers[0] = GL30.glGenBuffers();
        int normalBuffer = this.buffers[1] = GL30.glGenBuffers();
        int tangentsBuffer = this.buffers[2] = GL30.glGenBuffers();
        int texCoordBuffer = this.buffers[3] = GL30.glGenBuffers();
        int midTexCoordBuffer = this.buffers[4] = GL30.glGenBuffers();

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, vertexBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data.vertices(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.POSITION, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, normalBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data.normals(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.NORMAL, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, texCoordBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data.texCoords(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, tangentsBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data.tangents(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(IrisVertexAttributes.TANGENTS, 4, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, midTexCoordBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data.texCoords(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(IrisVertexAttributes.MID_TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glEnableVertexAttribArray(Attributes.POSITION);
        GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
        GL30.glEnableVertexAttribArray(Attributes.NORMAL);

        GL30.glDisableVertexAttribArray(Attributes.COLOR);
        GL30.glDisableVertexAttribArray(Attributes.OVERLAY_UV);
        GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
        GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
        GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        /* VertexFormats.POSITION_TEXTURE_LIGHT_COLOR */
        GL30.glBindVertexArray(this.vao2);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, vertexBuffer);
        GL30.glVertexAttribPointer(0, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, texCoordBuffer);
        GL30.glVertexAttribPointer(1, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glEnableVertexAttribArray(0);
        GL30.glEnableVertexAttribArray(1);
        GL30.glDisableVertexAttribArray(2);
        GL30.glDisableVertexAttribArray(3);

        this.count = data.vertices().length / 3;
    }

    /** Replaces the positions and the normals of the VAO (the same number of vertices), for a mesh that changes every frame. */
    public void updateGeometry(float[] vertices, float[] normals)
    {
        int previous = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.buffers[0]);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, vertices, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.buffers[1]);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, normals, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previous);
    }

    /** Keeps the data this VAO was made from, so {@link #formUv()} can make the variant with the Form mapping of the glint. */
    public ModelVAO keepFormUvSource(ModelVAOData data)
    {
        this.formUvSource = data;

        return this;
    }

    /** @return the VAO with the positions as UV (the Form mapping of the glint), or this one when it keeps no data */
    public ModelVAO formUv()
    {
        if (this.formUvSource == null)
        {
            return this;
        }

        if (this.formUv == null)
        {
            this.formUv = new ModelVAO(this.formUvSource.withFormUv());
        }

        return this.formUv;
    }

    public void setPieces(int[] first, int[] count, float[] centers)
    {
        this.pieceFirst = first;
        this.pieceCount = count;
        this.pieceCenters = centers;
    }

    public int getPieceCount()
    {
        return this.pieceFirst.length;
    }

    /** Writes the center of a piece, in the space of the limb, into {@code out}. */
    public Vector3f getPieceCenter(int piece, Vector3f out)
    {
        return out.set(this.pieceCenters[piece * 3], this.pieceCenters[piece * 3 + 1], this.pieceCenters[piece * 3 + 2]);
    }

    @Override
    public void render(VertexFormat format, float r, float g, float b, float a, int light, int overlay)
    {
        this.render(format, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the piece to draw, or -1 for the whole limb */
    public void render(VertexFormat format, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        boolean hasShaders = isShadersEnabled();
        /* A program that takes position and texture only (the glint) has its own layout, with or without a shader pack */
        boolean positionTexture = format == VertexFormats.POSITION_TEXTURE;
        int vao = !positionTexture && (hasShaders || format == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL) ? this.vao : this.vao2;

        GL30.glBindVertexArray(vao);

        if (vao == this.vao)
        {
            GL30.glVertexAttrib4f(Attributes.COLOR, r, g, b, a);
            GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, overlay & '\uffff', overlay >> 16 & '\uffff');
            GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, light & '\uffff', light >> 16 & '\uffff');
        }
        else
        {
            GL30.glVertexAttribI2i(2, light & '\uffff', light >> 16 & '\uffff');
            GL30.glVertexAttrib4f(3, r, g, b, a);
        }

        /* Only the entity layout has the buffers of these two attributes */
        boolean irisAttributes = hasShaders && vao == this.vao;

        if (irisAttributes) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);
        else GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        if (irisAttributes) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
        else GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);

        if (piece >= 0 && piece < this.pieceFirst.length)
        {
            GL30.glDrawArrays(GL30.GL_TRIANGLES, this.pieceFirst[piece], this.pieceCount[piece]);
        }
        else
        {
            GL30.glDrawArrays(GL30.GL_TRIANGLES, 0, this.count);
        }

        GL30.glBindVertexArray(0);
    }

    public static boolean isShadersEnabled()
    {
        return BBSRendering.isIrisShadersEnabled();
    }
}
