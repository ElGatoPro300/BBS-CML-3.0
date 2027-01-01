package mchorse.bbs_mod.forms.structure;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * TransformingVertexConsumer
 *
 * Applies position and normal matrix transformations along with per-block chunk offsets
 * to incoming vertices for vanilla fluid rendering.
 */
public class TransformingVertexConsumer implements VertexConsumer
{
    private final Matrix4f positionMatrix;
    private final Matrix3f normalMatrix;
    private final Vector4f position = new Vector4f();
    private final Vector3f normal = new Vector3f();

    private VertexConsumer delegate;
    private float offsetX;
    private float offsetY;
    private float offsetZ;

    public TransformingVertexConsumer(Matrix4f positionMatrix, Matrix3f normalMatrix)
    {
        this.positionMatrix = positionMatrix;
        this.normalMatrix = normalMatrix;
    }

    public TransformingVertexConsumer target(VertexConsumer delegate, float offsetX, float offsetY, float offsetZ)
    {
        this.delegate = delegate;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;

        return this;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.position.set((float) (x + this.offsetX), (float) (y + this.offsetY), (float) (z + this.offsetZ), 1F);
        this.positionMatrix.transform(this.position);
        this.delegate.vertex(this.position.x, this.position.y, this.position.z);

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        this.delegate.color(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        this.delegate.uv(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        this.delegate.overlayCoords(u, v);

        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        this.delegate.uv2(u, v);

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.normal.set(x, y, z);
        this.normalMatrix.transform(this.normal);
        this.delegate.normal(this.normal.x, this.normal.y, this.normal.z);

        return this;
    }

    @Override
    public void endVertex()
    {
        this.delegate.endVertex();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {
        this.delegate.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor()
    {
        this.delegate.unsetDefaultColor();
    }
}
