package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.VertexBuffer;

@Mixin(VertexBuffer.class)
public interface VertexBufferAccessor
{
    @Accessor("vertexBuffer")
    GpuBuffer bbs$vertices();
}
