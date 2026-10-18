package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.renderpearl.backend.opengl.GlBuffer;

@Mixin(GlBuffer.class)
public interface GlGpuBufferAccessor
{
    @Accessor("handle")
    int bbs$getId();
}
