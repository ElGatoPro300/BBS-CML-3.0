package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;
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

    /** The vertex is whole. */
    protected void onEnd()
    {
        VertexConsumer target = this.forwardsTo();

        if (target != null)
        {
            target.endVertex();
        }
    }

    /** A color for all that comes next, which only the versions before 1.21 can ask for. */
    protected void onFixedColor(int red, int green, int blue, int alpha)
    {
        VertexConsumer target = this.forwardsTo();

        if (target != null)
        {
            target.defaultColor(red, green, blue, alpha);
        }
    }

    /** The end of {@link #onFixedColor}. */
    protected void onFixedColorEnd()
    {
        VertexConsumer target = this.forwardsTo();

        if (target != null)
        {
            target.unsetDefaultColor();
        }
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.onPosition((float) x, (float) y, (float) z);

        return this;
    }

    @Override
    public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z)
    {
        this.onPosition(matrix, x, y, z);

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        this.onColor(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        this.onTexture(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        this.onOverlay(u, v);

        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        this.onLight(u, v);

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.onNormal(x, y, z);

        return this;
    }

    @Override
    public void endVertex()
    {
        this.onEnd();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {
        this.onFixedColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor()
    {
        this.onFixedColorEnd();
    }
}
