package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gl.VertexBuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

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
