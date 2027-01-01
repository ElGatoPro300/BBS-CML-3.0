package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.vertex.VertexBuffer;

@Mixin(VertexBuffer.class)
public interface VertexBufferAccessor
{
    @Accessor("vertexBufferId")
    int bbs$id();

    @Accessor("indexCount")
    int bbs$getIndexCount();

    @Accessor("indexCount")
    void bbs$setIndexCount(int count);
}
