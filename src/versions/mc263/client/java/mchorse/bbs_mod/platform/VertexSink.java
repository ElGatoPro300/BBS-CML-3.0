package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** What takes the vertices something draws instead of a buffer. Its methods are told each piece of a vertex, whatever the version of the game calls them. */
public abstract class VertexSink implements VertexConsumer
{
    private final Vector3f placed = new Vector3f();

    protected abstract void onPosition(float x, float y, float z);

    protected void onPosition(Matrix4f matrix, float x, float y, float z)
    {
        matrix.transformPosition(x, y, z, this.placed);
        this.onPosition(this.placed.x, this.placed.y, this.placed.z);
    }

    protected abstract void onColor(int red, int green, int blue, int alpha);

    protected abstract void onTexture(float u, float v);

    /** Where the vertex is on the texture of the glint, which only 26.3 and later write with the rest of the vertex. */
    protected void onGlintTexture(float u, float v)
    {}

    protected abstract void onOverlay(int u, int v);

    protected abstract void onLight(int u, int v);

    protected abstract void onNormal(float x, float y, float z);

    /** The consumer that is given what this one is, which then also gets the ends of the vertices and the fixed color; {@code null} when there is none. */
    protected VertexConsumer forwardsTo()
    {
        return null;
    }

    /** After the normal, which is the last thing the game says of a vertex. The ones of a text have no normal, so they only end with the next one. */
    protected void onEnd()
    {}

    /** A color for all that comes next, which only the versions before 1.21 can ask for. */
    protected void onFixedColor(int red, int green, int blue, int alpha)
    {}

    /** The end of {@link #onFixedColor}. */
    protected void onFixedColorEnd()
    {}

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.onPosition(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z)
    {
        this.onPosition(matrix instanceof Matrix4f known ? known : new Matrix4f(matrix), x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        this.onColor(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer setColor(int color)
    {
        this.onColor(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24);

        return this;
    }

    /** What takes the vertices draws no lines. */
    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.onTexture(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.onOverlay(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.onLight(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        this.onGlintTexture(u, v);

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.onNormal(x, y, z);
        this.onEnd();

        return this;
    }
}
