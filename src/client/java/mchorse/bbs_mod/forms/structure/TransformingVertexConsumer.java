package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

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
    public VertexConsumer vertex(float x, float y, float z)
    {
        this.position.set(x + this.offsetX, y + this.offsetY, z + this.offsetZ, 1F);
        this.positionMatrix.transform(this.position);
        this.delegate.vertex(this.position.x, this.position.y, this.position.z);

        return this;
    }

    @Override
    public VertexConsumer vertex(Matrix4fc matrix, float x, float y, float z)
    {
        return this.delegate.vertex(matrix, x + this.offsetX, y + this.offsetY, z + this.offsetZ);
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        this.delegate.color(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer color(int argb)
    {
        this.delegate.color(argb);

        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        this.delegate.texture(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        this.delegate.overlay(u, v);

        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        this.delegate.light(u, v);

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
    public VertexConsumer lineWidth(float width)
    {
        this.delegate.lineWidth(width);

        return this;
    }
}
