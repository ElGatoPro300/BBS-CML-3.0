package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Supplier;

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
    private Supplier<ModelVAOData> formUvSource;
    private ModelVAO formUv;
    /* The side (0 to 5) each vertex belongs to, for the shells that are colored by side; null for any other VAO */
    private byte[] sides;
    private final Vector3f minimum = new Vector3f();
    private final Vector3f maximum = new Vector3f();
    private int colorBuffer;
    private ByteBuffer colorBytes;
    private float[] colorFaces;
    /* The positions of the vertices, for the shells whose colors depend on where a vertex is; null for any other VAO */
    private float[] positions;
    /** The walls of a shell (a flat bone), drawn after it with the visibility of each wall by the side it is seen from; see {@link #getPlanes()}. */
    private ModelVAO walls;
    private float[] planes;
    private byte[] vertexColorKey;
    private int uvBuffer;
    private float[] uvKey;
    /* Where each vertex is on the picture of the holes of the limb, and what they are in the next draw; null when it has none */
    private int spotBuffer;
    private int[] spots;
    private Holes holes;
    /* The data of a VAO made from a limb, and its versions bent with it */
    private ModelVAOData data;
    private BentVaos bent;
    private DeformedVaos deformed;

    public ModelVAO(ModelVAOData data)
    {
        this.upload(data);
    }

    public void delete()
    {
        if (this.walls != null)
        {
            this.walls.delete();
            this.walls = null;
        }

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

        if (this.uvBuffer != 0)
        {
            GL30.glDeleteBuffers(this.uvBuffer);
            this.uvBuffer = 0;
            this.uvKey = null;
        }

        if (this.spotBuffer != 0)
        {
            GL30.glDeleteBuffers(this.spotBuffer);
            this.spotBuffer = 0;
            this.spots = null;
            this.holes = null;
        }

        if (this.colorBuffer != 0)
        {
            GL30.glDeleteBuffers(this.colorBuffer);
            this.colorBuffer = 0;
            this.colorBytes = null;
            this.colorFaces = null;
        }

        if (this.bent != null)
        {
            this.bent.delete();
            this.bent = null;
        }

        if (this.deformed != null)
        {
            this.deformed.delete();
            this.deformed = null;
        }

        if (this.formUv != null)
        {
            this.formUv.delete();
            this.formUv = null;
        }
    }

    /** Says the corners of the box around the limb. */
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

        /* Minecraft remembers which one it left bound: with another one it would draw without indices, which the driver may not survive */
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        this.measure(data.vertices());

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
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, computeMidTexCoords(data.vertices(), data.texCoords()), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(IrisVertexAttributes.MID_TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glEnableVertexAttribArray(Attributes.POSITION);
        GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
        GL30.glEnableVertexAttribArray(Attributes.NORMAL);

        GL30.glDisableVertexAttribArray(Attributes.COLOR);
        GL30.glDisableVertexAttribArray(Attributes.OVERLAY_UV);
        GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
        GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
        GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        /* VertexFormats.POSITION_TEXTURE_LIGHT_COLOR, and the ones that have less than it */
        GL30.glBindVertexArray(this.vao2);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, vertexBuffer);
        GL30.glVertexAttribPointer(0, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, texCoordBuffer);
        GL30.glVertexAttribPointer(1, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glEnableVertexAttribArray(0);
        GL30.glEnableVertexAttribArray(1);
        GL30.glDisableVertexAttribArray(2);
        GL30.glDisableVertexAttribArray(3);

        GL30.glBindVertexArray(currentVAO);

        this.count = data.vertices().length / 3;
    }

    private void measure(float[] vertices)
    {
        this.minimum.set(Float.POSITIVE_INFINITY);
        this.maximum.set(Float.NEGATIVE_INFINITY);

        Vector3f point = new Vector3f();

        for (int i = 0; i < vertices.length; i += 3)
        {
            point.set(vertices[i], vertices[i + 1], vertices[i + 2]);
            this.minimum.min(point);
            this.maximum.max(point);
        }
    }

    /** Keeps the data the VAO has now, so it can follow the limb it was made from (see {@link BentVaos} and {@link DeformedVaos}). */
    public ModelVAO setData(ModelVAOData data)
    {
        if (this.bent != null)
        {
            this.bent.delete();
        }

        if (this.deformed != null)
        {
            this.deformed.delete();
        }

        this.data = data;

        return this;
    }

    /** Whether it can also be drawn with its positions as UV, see {@link #formUv()}. */
    boolean hasFormUv()
    {
        return this.formUvSource != null;
    }

    ModelVAOData getData()
    {
        return this.data;
    }

    BentVaos getBent()
    {
        if (this.bent == null)
        {
            this.bent = new BentVaos(this);
        }

        return this.bent;
    }

    DeformedVaos getDeformed()
    {
        if (this.deformed == null)
        {
            this.deformed = new DeformedVaos(this);
        }

        return this.deformed;
    }

    /** Keeps the positions of the vertices (three floats each), so a color can be given to a vertex by where it is. */
    public ModelVAO setPositions(float[] positions)
    {
        this.positions = positions;

        return this;
    }

    /** Gives the shell its walls: a VAO of its own, made of pieces (see {@link #setPieces}), each with a plane (see {@link #setPlanes}). */
    public ModelVAO setWalls(ModelVAO walls)
    {
        this.walls = walls;

        return this;
    }

    /** @return the walls of the shell, or {@code null} */
    public ModelVAO getWalls()
    {
        return this.walls;
    }

    /**
     * Gives every piece of the walls the plane of the face of the flat bone it was made for, four floats each ({@code n . x = d}): a wall is seen from the side across that face (the
     * silhouette it follows is the one of the texture on that side), so the piece is drawn only while the viewer is on that side.
     */
    public ModelVAO setPlanes(float[] planes)
    {
        this.planes = planes;

        return this;
    }

    /** @return the planes of the pieces, or {@code null} */
    public float[] getPlanes()
    {
        return this.planes;
    }

    /** @return the positions the VAO was made from, or {@code null} when it keeps none */
    public float[] getPositions()
    {
        return this.positions;
    }

    /**
     * Gives every vertex its own color (four bytes each, red to alpha) in place of the one color a draw sets, for a program that only
     * reads the color of the vertices. Stays on until {@link #clearFaceColors()}. Does nothing for colors of another length.
     */
    public void useVertexColors(byte[] rgba)
    {
        if (rgba == null || rgba.length != this.count * 4 || this.vao == 0)
        {
            return;
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindVertexArray(this.vao);

        if (this.colorBuffer == 0)
        {
            this.colorBuffer = GL30.glGenBuffers();
            this.colorFaces = null;
            this.vertexColorKey = null;
        }

        this.prepareColors();

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.colorBuffer);

        /* Only what changed is sent again: the colors of a shell that does not move are the same frame after frame */
        if (!Arrays.equals(rgba, this.vertexColorKey))
        {
            this.colorBytes.clear();
            this.colorBytes.put(rgba);
            this.colorBytes.rewind();
            GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.colorBytes, GL30.GL_DYNAMIC_DRAW);
            this.vertexColorKey = rgba.clone();
            this.colorFaces = null;
        }

        GL30.glVertexAttribPointer(Attributes.COLOR, 4, GL30.GL_UNSIGNED_BYTE, true, 0, 0);
        GL30.glEnableVertexAttribArray(Attributes.COLOR);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previousBuffer);
        GL30.glBindVertexArray(previousVao);
    }

    /** Makes room for a color for each vertex. */
    private void prepareColors()
    {
        if (this.colorBytes == null)
        {
            this.colorBytes = ByteBuffer.allocateDirect(this.count * 4).order(ByteOrder.nativeOrder());
        }
    }

    /** @return the side of every vertex, or {@code null} */
    public byte[] getSides()
    {
        return this.sides;
    }

    /** Tells which side (0 to 5, the order of the faces of a cube) every vertex belongs to, one entry per vertex. */
    public ModelVAO setSides(byte[] sides)
    {
        this.sides = sides;
        /* The colors that were sent are of other sides */
        this.colorFaces = null;

        return this;
    }

    /**
     * Gives every vertex the color of its side (four floats a side, red to alpha, 0 to 1) in place of the one color a draw sets, which
     * is what a program that only reads the color of the vertices (the vanilla ones of a shader pack) needs for a shell colored by
     * side. Stays on until {@link #clearFaceColors()}. Does nothing for a VAO without sides.
     */
    public void useFaceColors(float[] faces)
    {
        if (this.sides == null || this.sides.length != this.count || this.vao == 0)
        {
            return;
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindVertexArray(this.vao);

        if (this.colorBuffer == 0)
        {
            this.colorBuffer = GL30.glGenBuffers();
            this.colorFaces = null;
        }

        this.prepareColors();

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.colorBuffer);

        if (!Arrays.equals(faces, this.colorFaces))
        {
            for (int i = 0; i < this.count; i++)
            {
                int side = this.sides[i] * 4;

                for (int channel = 0; channel < 4; channel++)
                {
                    this.colorBytes.put(i * 4 + channel, (byte) Math.round(Math.max(0F, Math.min(1F, faces[side + channel])) * 255F));
                }
            }

            this.colorBytes.rewind();
            GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.colorBytes, GL30.GL_DYNAMIC_DRAW);
            this.colorFaces = faces.clone();
            this.vertexColorKey = null;
        }

        GL30.glVertexAttribPointer(Attributes.COLOR, 4, GL30.GL_UNSIGNED_BYTE, true, 0, 0);
        GL30.glEnableVertexAttribArray(Attributes.COLOR);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previousBuffer);
        GL30.glBindVertexArray(previousVao);
    }

    /** Gives every vertex its own UV (two floats each) in place of the ones it was made with. Stays on until {@link #clearVertexUv()}. */
    public void useVertexUv(float[] uv)
    {
        if (uv == null || uv.length != this.count * 2 || this.vao == 0)
        {
            return;
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindVertexArray(this.vao);

        if (this.uvBuffer == 0)
        {
            this.uvBuffer = GL30.glGenBuffers();
            this.uvKey = null;
        }

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.uvBuffer);

        if (!Arrays.equals(uv, this.uvKey))
        {
            GL30.glBufferData(GL30.GL_ARRAY_BUFFER, uv, GL30.GL_DYNAMIC_DRAW);
            this.uvKey = uv.clone();
        }

        GL30.glVertexAttribPointer(Attributes.TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previousBuffer);
        GL30.glBindVertexArray(previousVao);
    }

    /** Goes back to the UV the VAO was made with. */
    public void clearVertexUv()
    {
        if (this.uvBuffer == 0 || this.vao == 0)
        {
            return;
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindVertexArray(this.vao);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.buffers[3]);
        GL30.glVertexAttribPointer(Attributes.TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previousBuffer);
        GL30.glBindVertexArray(previousVao);
    }

    /** Goes back to the one color a draw sets. */
    public void clearFaceColors()
    {
        if (this.colorBuffer == 0 || this.vao == 0)
        {
            return;
        }

        int previousVao = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        GL30.glBindVertexArray(this.vao);
        GL30.glDisableVertexAttribArray(Attributes.COLOR);
        GL30.glBindVertexArray(previousVao);
    }

    /**
     * Replaces the positions and the normals of the VAO, for a mesh that changes every frame. When there are more or fewer vertices, the rest of what it has of
     * each vertex has to be replaced too.
     */
    public void updateGeometry(float[] vertices, float[] normals)
    {
        int previous = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.buffers[0]);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, vertices, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.buffers[1]);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, normals, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previous);

        if (vertices.length / 3 != this.count)
        {
            this.count = vertices.length / 3;
            this.colorBytes = null;
            this.colorFaces = null;
            this.vertexColorKey = null;
        }
    }

    /** Same, with the tangents of the new shape. */
    public void updateGeometry(float[] vertices, float[] normals, float[] tangents)
    {
        this.updateGeometry(vertices, normals);
        this.replaceBuffer(this.buffers[2], tangents);
    }

    /**
     * Gives it the holes of the next draws, which are left out when a program that knows them draws it ({@link Holes}).
     *
     * @param spots where each vertex is on their picture, or {@code null} for no holes. The same ones are not sent again
     */
    public void setHoles(Holes holes, int[] spots)
    {
        this.holes = spots == null ? null : holes;

        if (spots == null || spots == this.spots)
        {
            return;
        }

        int previous = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        this.spotBuffer = this.spotBuffer == 0 ? GL30.glGenBuffers() : this.spotBuffer;
        this.spots = spots;
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.spotBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, spots, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previous);
    }

    public Holes getHoles()
    {
        return this.holes;
    }

    /** Replaces the UV of the vertices (two floats each). */
    public void setTexCoords(float[] texCoords)
    {
        this.replaceBuffer(this.buffers[3], texCoords);
    }

    /** Replaces the middle of the UV of the face of each vertex (two floats each), for faces that are cut into more triangles. */
    public void setMidTexCoords(float[] midTexCoords)
    {
        this.replaceBuffer(this.buffers[4], midTexCoords);
    }

    private void replaceBuffer(int buffer, float[] data)
    {
        int previous = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, buffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, data, GL30.GL_DYNAMIC_DRAW);
        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previous);
    }

    /** Keeps the data this VAO was made from, so {@link #formUv()} can make the variant with the Form mapping of the glint. */
    public ModelVAO keepFormUvSource(ModelVAOData data)
    {
        return this.keepFormUvSource(data::withFormUv);
    }

    /** @param source gives the variant itself, when somebody asks for it */
    ModelVAO keepFormUvSource(Supplier<ModelVAOData> source)
    {
        this.formUvSource = source;

        if (this.formUv != null)
        {
            this.formUv.delete();
            this.formUv = null;
        }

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
            this.formUv = new ModelVAO(this.formUvSource.get());
        }

        this.formUv.setHoles(this.holes, this.spots);

        return this.formUv;
    }

    public void setPieces(int[] first, int[] count, float[] centers)
    {
        this.pieceFirst = first;
        this.pieceCount = count;
        this.pieceCenters = centers;
    }

    public int getVertexCount()
    {
        return this.count;
    }

    /** @return the first vertex of a piece, or 0 when there is no such piece */
    int getPieceFirst(int piece)
    {
        return piece < this.pieceFirst.length ? this.pieceFirst[piece] : 0;
    }

    /** @return the vertices up to the end of a piece, or 0 when there is no such piece */
    public int getPieceEnd(int piece)
    {
        return piece < this.pieceFirst.length ? this.pieceFirst[piece] + this.pieceCount[piece] : 0;
    }

    /** @return the piece a vertex is in, or 0 when the VAO has none */
    int getPieceOf(int vertex)
    {
        for (int i = 0; i < this.pieceFirst.length; i++)
        {
            if (vertex >= this.pieceFirst[i] && vertex < this.pieceFirst[i] + this.pieceCount[i])
            {
                return i;
            }
        }

        return 0;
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
        if (piece >= 0 && piece < this.pieceFirst.length)
        {
            this.renderRange(format, r, g, b, a, light, overlay, this.pieceFirst[piece], this.pieceCount[piece]);
        }
        else
        {
            this.renderRange(format, r, g, b, a, light, overlay, 0, this.count);
        }
    }

    /** Draws a run of vertices, whatever the pieces are: the hull of a mesh joins the pieces that are drawn alike into one draw. */
    public void renderRange(VertexFormat format, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        this.draw(format, r, g, b, a, light, overlay, () -> GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count));
    }

    /** Draws all the pieces in some order, in one draw. */
    public void renderOrdered(VertexFormat format, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        int[] first = new int[order.length];
        int[] count = new int[order.length];

        for (int i = 0; i < order.length; i++)
        {
            first[i] = this.pieceFirst[order[i]];
            count[i] = this.pieceCount[order[i]];
        }

        this.draw(format, r, g, b, a, light, overlay, () -> GL30.glMultiDrawArrays(GL30.GL_TRIANGLES, first, count));
    }

    private void draw(VertexFormat format, float r, float g, float b, float a, int light, int overlay, Runnable arrays)
    {
        boolean hasShaders = isShadersEnabled();
        /* A program that takes no normal (the glint, an image with no light) has its own layout, with or without a shader pack */
        boolean colored = format == DefaultVertexFormat.POSITION_TEX_COLOR;
        boolean flat = colored || format == DefaultVertexFormat.POSITION_TEX || format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        int vao = !flat && (hasShaders || format == DefaultVertexFormat.NEW_ENTITY) ? this.vao : this.vao2;

        GL30.glBindVertexArray(vao);

        boolean holed = this.holes != null && this.holes.areDrawn();
        int slot = holed ? Holes.slotOf(this.holes.program()) : -1;

        /* The other layout has the light where this one has the overlay */
        holed &= vao == this.vao || slot != Attributes.OVERLAY_UV;

        if (vao == this.vao)
        {
            GL30.glVertexAttrib4f(Attributes.COLOR, r, g, b, a);
            GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, overlay & '\uffff', overlay >> 16 & '\uffff');
            GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, light & '\uffff', light >> 16 & '\uffff');
        }
        else if (colored)
        {
            /* With no light, the color takes its place */
            GL30.glVertexAttrib4f(2, r, g, b, a);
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

        if (holed)
        {
            /* The place on the picture usually takes the one of the overlay, which goes to the program by itself */
            int previous = GL30.glGetInteger(GL30.GL_ARRAY_BUFFER_BINDING);

            GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.spotBuffer);
            GL30.glVertexAttribIPointer(slot, 2, GL30.GL_UNSIGNED_SHORT, 0, 0);
            GL30.glEnableVertexAttribArray(slot);
            GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, previous);
        }

        int[] glintBlend = GlintModelPass.beforeDraw();

        arrays.run();
        GlintModelPass.afterDraw(glintBlend);

        if (holed)
        {
            GL30.glDisableVertexAttribArray(slot);
        }

        GL30.glBindVertexArray(0);
    }

    public static boolean isShadersEnabled()
    {
        return BBSRendering.isIrisShadersEnabled();
    }

    /**
     * Computes per-face center UVs for Iris's {@code mc_midTexCoord} attribute.
     * Detects paired cube quad triangles {@code (0,1,2) + (0,2,3)} so both halves share one exact
     * quad midpoint (avoiding POM diagonal seams); falls back to triangle centroid for meshes.
     */
    private static float[] computeMidTexCoords(float[] vertices, float[] texCoords)
    {
        int vertexCount = texCoords.length / 2;
        float[] mid = new float[texCoords.length];

        for (int v = 0; v + 2 < vertexCount; )
        {
            if (v + 5 < vertexCount && sameVertex(vertices, v, v + 3) && sameVertex(vertices, v + 2, v + 4))
            {
                float mu = (texCoords[v * 2] + texCoords[(v + 1) * 2] + texCoords[(v + 2) * 2] + texCoords[(v + 5) * 2]) * 0.25F;
                float mv = (texCoords[v * 2 + 1] + texCoords[(v + 1) * 2 + 1] + texCoords[(v + 2) * 2 + 1] + texCoords[(v + 5) * 2 + 1]) * 0.25F;

                for (int k = 0; k < 6; k++)
                {
                    mid[(v + k) * 2] = mu;
                    mid[(v + k) * 2 + 1] = mv;
                }

                v += 6;
            }
            else
            {
                float mu = (texCoords[v * 2] + texCoords[(v + 1) * 2] + texCoords[(v + 2) * 2]) / 3F;
                float mv = (texCoords[v * 2 + 1] + texCoords[(v + 1) * 2 + 1] + texCoords[(v + 2) * 2 + 1]) / 3F;

                for (int k = 0; k < 3; k++)
                {
                    mid[(v + k) * 2] = mu;
                    mid[(v + k) * 2 + 1] = mv;
                }

                v += 3;
            }
        }

        return mid;
    }

    private static boolean sameVertex(float[] vertices, int a, int b)
    {
        int ia = a * 3;
        int ib = b * 3;

        if (ia + 2 >= vertices.length || ib + 2 >= vertices.length)
        {
            return false;
        }

        return vertices[ia] == vertices[ib] && vertices[ia + 1] == vertices[ib + 1] && vertices[ia + 2] == vertices[ib + 2];
    }
}
