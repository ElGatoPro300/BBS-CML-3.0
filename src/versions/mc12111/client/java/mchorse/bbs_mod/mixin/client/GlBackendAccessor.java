package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;

@Mixin(GlDevice.class)
public interface GlBackendAccessor
{
    @Invoker("getOrCompilePipeline")
    GlRenderPipeline bbs$compilePipelineCached(RenderPipeline pipeline);
}
