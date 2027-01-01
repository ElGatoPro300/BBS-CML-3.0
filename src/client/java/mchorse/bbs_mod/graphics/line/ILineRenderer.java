package mchorse.bbs_mod.graphics.line;

import com.mojang.blaze3d.vertex.VertexConsumer;

public interface ILineRenderer <T>
{
    public void render(VertexConsumer builder, LinePoint<T> point);
}
