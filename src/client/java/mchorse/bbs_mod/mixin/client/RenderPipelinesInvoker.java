package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.pipeline.RenderPipelines;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

@Mixin(RenderPipelines.class)
public interface RenderPipelinesInvoker
{
    @Invoker("precompiled")
    static RenderPipeline bbs$precompiled(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, RenderPassLayout.Subpass... additional)
    {
        throw new AssertionError();
    }
}
