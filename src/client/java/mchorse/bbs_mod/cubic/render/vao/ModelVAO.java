package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;

import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL30;

import java.util.function.Consumer;

public class ModelVAO implements IModelVAO
{
    private final Vector3f minimum = new Vector3f();
    private final Vector3f maximum = new Vector3f();
    private int vao;
    private int vao2;
    private final int[] buffers = new int[5];
    private int count;
    /* Vertex ranges of the pieces of the limb (a cube each, then the meshes together) and their centers, in limb space. */
    private int[] pieceFirst = new int[0];
    private int[] pieceCount = new int[0];
    private float[] pieceCenters = new float[0];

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
    }

    public void collectBounds(Matrix4f matrix, Consumer<Vector3fc> consumer)
    {
        for (int corner = 0; corner < 8; corner++)
        {
            consumer.accept(new Vector3f(
                (corner & 1) == 0 ? this.minimum.x : this.maximum.x,
                (corner & 2) == 0 ? this.minimum.y : this.maximum.y,
                (corner & 4) == 0 ? this.minimum.z : this.maximum.z).mulPosition(matrix));
        }
    }

    public void upload(ModelVAOData data)
    {
        this.delete();
        this.minimum.set(Float.POSITIVE_INFINITY);
        this.maximum.set(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();
        for (int i = 0; i < data.vertices().length; i += 3)
        {
            point.set(data.vertices()[i], data.vertices()[i + 1], data.vertices()[i + 2]);
            this.minimum.min(point);
            this.maximum.max(point);
        }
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
        int vao = hasShaders || format == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL ? this.vao : this.vao2;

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

        if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);
        else GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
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
