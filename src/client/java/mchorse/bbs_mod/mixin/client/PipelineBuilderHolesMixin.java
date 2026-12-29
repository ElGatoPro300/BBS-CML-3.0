package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;

/** The last place that knows the pipeline and the one that says where each attribute of its program ended up. */
@Mixin(PipelineBuilder.class)
public class PipelineBuilderHolesMixin
{
    @ModifyReturnValue(method = "generateBackendCreateInfo", at = @At("RETURN"))
    private BackendRenderPipeline.CreateInfo bbs$makeRoomForHoles(BackendRenderPipeline.CreateInfo info, @Local(argsOnly = true) RenderPipeline pipeline)
    {
        return info == null ? null : HoleSources.prepare(pipeline, info);
    }
}
