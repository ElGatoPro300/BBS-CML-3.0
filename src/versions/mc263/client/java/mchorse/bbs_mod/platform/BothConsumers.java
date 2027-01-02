package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Writes each vertex in two buffers, such as the one of a model and the one of its glint. The game no longer has one of its own since 26.2. */
record BothConsumers(VertexConsumer first, VertexConsumer second) implements VertexConsumer
{
    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.first.addVertex(x, y, z);
        this.second.addVertex(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        this.first.setColor(red, green, blue, alpha);
        this.second.setColor(red, green, blue, alpha);

        return this;
    }

    @Override
    public VertexConsumer setColor(int color)
    {
        this.first.setColor(color);
        this.second.setColor(color);

        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.first.setUv(u, v);
        this.second.setUv(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.first.setUv1(u, v);
        this.second.setUv1(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.first.setUv2(u, v);
        this.second.setUv2(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        this.first.setUv3(u, v);
        this.second.setUv3(u, v);

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.first.setNormal(x, y, z);
        this.second.setNormal(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        this.first.setLineWidth(width);
        this.second.setLineWidth(width);

        return this;
    }
}
