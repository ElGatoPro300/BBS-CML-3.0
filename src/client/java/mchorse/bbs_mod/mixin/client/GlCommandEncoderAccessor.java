package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;

@Mixin(GlCommandEncoder.class)
public interface GlCommandEncoderAccessor
{
    @Accessor("lastPipeline")
    void bbs$setCurrentPipeline(GlRenderPipeline pipeline);
}
