package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.GlBackend;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.pipeline.RenderPipeline;

@Mixin(GlBackend.class)
public interface GlBackendAccessor
{
    @Invoker("compilePipelineCached")
    CompiledShaderPipeline bbs$compilePipelineCached(RenderPipeline pipeline);
}
