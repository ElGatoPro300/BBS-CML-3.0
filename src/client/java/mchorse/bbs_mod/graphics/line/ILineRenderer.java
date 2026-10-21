package mchorse.bbs_mod.graphics.line;

import net.minecraft.client.render.VertexConsumer;

public interface ILineRenderer <T>
{
    public void render(VertexConsumer builder, LinePoint<T> point);
}
