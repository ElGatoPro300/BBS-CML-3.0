package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.platform.VertexSink;
import mchorse.bbs_mod.platform.Vertices;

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
public class TransformingVertexConsumer extends VertexSink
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
    protected VertexConsumer forwardsTo()
    {
        return this.delegate;
    }

    @Override
    protected void onPosition(float x, float y, float z)
    {
        this.position.set(x + this.offsetX, y + this.offsetY, z + this.offsetZ, 1F);
        this.positionMatrix.transform(this.position);
        Vertices.position(this.delegate, this.position.x, this.position.y, this.position.z);
    }

    @Override
    protected void onColor(int red, int green, int blue, int alpha)
    {
        Vertices.color(this.delegate, red, green, blue, alpha);
    }

    @Override
    protected void onTexture(float u, float v)
    {
        Vertices.texture(this.delegate, u, v);
    }

    @Override
    protected void onGlintTexture(float u, float v)
    {
        Vertices.glintTexture(this.delegate, u, v);
    }

    @Override
    protected void onOverlay(int u, int v)
    {
        Vertices.overlay(this.delegate, u, v);
    }

    @Override
    protected void onLight(int u, int v)
    {
        Vertices.light(this.delegate, u, v);
    }

    @Override
    protected void onNormal(float x, float y, float z)
    {
        this.normal.set(x, y, z);
        this.normalMatrix.transform(this.normal);
        Vertices.normal(this.delegate, this.normal.x, this.normal.y, this.normal.z);
    }
}
