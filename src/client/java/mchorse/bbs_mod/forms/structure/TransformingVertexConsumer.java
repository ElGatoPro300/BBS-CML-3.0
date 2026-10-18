package mchorse.bbs_mod.forms.structure;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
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
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.position.set(x + this.offsetX, y + this.offsetY, z + this.offsetZ, 1F);
        this.positionMatrix.transform(this.position);
        this.delegate.addVertex(this.position.x, this.position.y, this.position.z);

        return this;
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z)
    {
        return this.delegate.addVertex(matrix, x + this.offsetX, y + this.offsetY, z + this.offsetZ);
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        this.delegate.setColor(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        this.delegate.setColor(argb);

        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.delegate.setUv(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.delegate.setUv1(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.delegate.setUv2(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        this.delegate.setUv3(u, v);

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.normal.set(x, y, z);
        this.normalMatrix.transform(this.normal);
        this.delegate.setNormal(this.normal.x, this.normal.y, this.normal.z);

        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        this.delegate.setLineWidth(width);

        return this;
    }
}
