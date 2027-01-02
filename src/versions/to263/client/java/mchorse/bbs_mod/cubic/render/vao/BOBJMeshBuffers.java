package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/** What a skinned mesh has in the graphics card, for some number of vertices: the ones of the file, or the ones there are once its faces are cut. */
final class BOBJMeshBuffers
{
    private final int vao;
    private final int positions;
    private final int normals;
    private final int picking;
    private final int texCoords;
    private final int tangents;
    private final int colors;
    /** The rest-pose positions as UV (the Form mapping of the glint under a shader pack), uploaded on first use. */
    private int formUv;
    /** Where the vertices are on the picture of the holes, made the first time there are some, and the ones there are now. */
    private int spots;
    private int[] spotValues;
    private boolean hasFormUv;

    private int count;
    private float[] uvs;
    private float[] tangentValues = new float[0];
    private ByteBuffer colorBytes;
    private final float[] lastColor = new float[4];
    /** The version of the alphas the colors were made with, or -1 when there are none. */
    private int lastAlphas = -1;

    private static byte toByte(float value)
    {
        return (byte) Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** Runs something that binds a buffer, and leaves the one there was. */
    private static void keepBuffer(Runnable upload)
    {
        int previous = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        try
        {
            upload.run();
        }
        finally
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previous);
        }
    }

    private static void upload(int buffer, float[] values, int usage)
    {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, values, usage);
    }

    private static int attribute(int index, int size)
    {
        int buffer = GL15.glGenBuffers();

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glVertexAttribPointer(index, size, GL11.GL_FLOAT, false, 0, 0);

        return buffer;
    }

    BOBJMeshBuffers()
    {
        int previousVAO = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(this.vao);

        this.positions = attribute(Attributes.POSITION, 3);
        this.normals = attribute(Attributes.NORMAL, 3);
        this.tangents = attribute(IrisVertexAttributes.TANGENTS, 4);
        this.texCoords = attribute(Attributes.TEXTURE_UV, 2);
        GL20.glVertexAttribPointer(IrisVertexAttributes.MID_TEXTURE_UV, 2, GL11.GL_FLOAT, false, 0, 0);

        this.picking = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.picking);
        GL30.glVertexAttribIPointer(Attributes.LIGHTMAP_UV, 2, GL11.GL_INT, 0, 0);

        /* The color array is only enabled for a draw with translucent bones; otherwise the color is a constant */
        this.colors = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colors);
        this.pointToColors();

        GL30.glBindVertexArray(previousVAO);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
    }

    private void pointToColors()
    {
        GL20.glVertexAttribPointer(Attributes.COLOR, 4, GL11.GL_UNSIGNED_BYTE, true, 0, 0);
    }

    /** Puts in the vertices what does not go with the pose. */
    void fill(float[] uvs, int[] picking)
    {
        this.count = uvs.length / 2;
        this.uvs = uvs;
        this.hasFormUv = false;
        this.lastAlphas = -1;
        this.spotValues = null;

        keepBuffer(() ->
        {
            upload(this.texCoords, uvs, GL15.GL_STATIC_DRAW);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.picking);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, picking, GL15.GL_STATIC_DRAW);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.tangents);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) this.count * 4 * Float.BYTES, GL15.GL_DYNAMIC_DRAW);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colors);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) this.count * 4, GL15.GL_DYNAMIC_DRAW);
        });
    }

    /** The storage is a new one each time, so nobody waits for the draws of the actors before. */
    void uploadPose(float[] positions, float[] normals)
    {
        keepBuffer(() ->
        {
            upload(this.positions, positions, GL15.GL_DYNAMIC_DRAW);
            upload(this.normals, normals, GL15.GL_DYNAMIC_DRAW);
        });
    }

    void uploadTangents(float[] positions, float[] normals)
    {
        if (this.tangentValues.length != this.count * 4)
        {
            this.tangentValues = new float[this.count * 4];
        }

        BBSRendering.calculateTangents(this.tangentValues, positions, normals, this.uvs);
        keepBuffer(() -> upload(this.tangents, this.tangentValues, GL15.GL_DYNAMIC_DRAW));
    }

    /**
     * The color of every vertex: the tint of the draw, with the alpha of the draw times the alpha of the vertex.
     *
     * @param version it changes when the alphas do
     */
    void uploadColors(float r, float g, float b, float a, float[] alphas, int version)
    {
        if (this.colorBytes == null || this.colorBytes.capacity() != this.count * 4)
        {
            this.colorBytes = BufferUtils.createByteBuffer(this.count * 4);
        }

        byte red = toByte(r);
        byte green = toByte(g);
        byte blue = toByte(b);

        this.colorBytes.clear();

        for (int vertex = 0; vertex < this.count; vertex++)
        {
            this.colorBytes.put(red).put(green).put(blue).put(toByte(a * alphas[vertex]));
        }

        this.colorBytes.flip();

        keepBuffer(() ->
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colors);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.colorBytes, GL15.GL_DYNAMIC_DRAW);
        });

        this.lastColor[0] = r;
        this.lastColor[1] = g;
        this.lastColor[2] = b;
        this.lastColor[3] = a;
        this.lastAlphas = version;
    }

    /** Whether the colors there are now are these. */
    boolean hasColors(float r, float g, float b, float a, int version)
    {
        return this.lastAlphas == version && this.lastColor[0] == r && this.lastColor[1] == g && this.lastColor[2] == b && this.lastColor[3] == a;
    }

    boolean hasFormUv()
    {
        return this.hasFormUv;
    }

    void uploadFormUv(float[] values)
    {
        this.formUv = this.formUv == 0 ? GL15.glGenBuffers() : this.formUv;
        this.hasFormUv = true;

        keepBuffer(() -> upload(this.formUv, values, GL15.GL_STATIC_DRAW));
    }

    /** The same ones are not sent again. The slot of the overlay, or the one that is only for them, reads them while it is enabled. */
    void uploadSpots(int[] values)
    {
        if (this.spotValues == values)
        {
            return;
        }

        int previous = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.spots = this.spots == 0 ? GL15.glGenBuffers() : this.spots;
        this.spotValues = values;

        keepBuffer(() ->
        {
            GL30.glBindVertexArray(this.vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.spots);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, values, GL15.GL_DYNAMIC_DRAW);
            GL30.glVertexAttribIPointer(Attributes.OVERLAY_UV, 2, GL11.GL_UNSIGNED_SHORT, 0, 0);
            GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, 0, 0);
            GL30.glBindVertexArray(previous);
        });
    }

    /** Makes the slot of the color read texture coordinates, for a program that has none, with the VAO bound. It leaves another buffer bound. */
    void texCoordsAsColor(boolean form)
    {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, form ? this.formUv : this.texCoords);
        GL20.glVertexAttribPointer(Attributes.COLOR, 2, GL11.GL_FLOAT, false, 0, 0);
    }

    /** Puts the slot of the color back to its own buffer. */
    void colorsAsColor()
    {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colors);
        this.pointToColors();
    }

    /** The texture coordinates the mesh has. They are read and never changed. */
    float[] uvs()
    {
        return this.uvs;
    }

    /** Draws with other texture coordinates, and puts back the ones there were. */
    void withTexCoords(float[] uvs, Runnable draw)
    {
        try
        {
            keepBuffer(() -> upload(this.texCoords, uvs, GL15.GL_DYNAMIC_DRAW));
            draw.run();
        }
        finally
        {
            keepBuffer(() -> upload(this.texCoords, this.uvs, GL15.GL_STATIC_DRAW));
        }
    }

    int vao()
    {
        return this.vao;
    }

    int count()
    {
        return this.count;
    }

    int positions()
    {
        return this.positions;
    }

    int normals()
    {
        return this.normals;
    }

    void delete()
    {
        GL30.glDeleteVertexArrays(this.vao);

        for (int buffer : new int[] {this.positions, this.normals, this.picking, this.texCoords, this.tangents, this.colors, this.formUv, this.spots})
        {
            if (buffer != 0)
            {
                GL15.glDeleteBuffers(buffer);
            }
        }
    }
}
