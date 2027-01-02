package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderSetup;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.function.Function;

@Mixin(RenderSetup.class)
public interface RenderSetupPipelineAccessor
{
    @Accessor("pipelineProvider")
    Function<OitStage, RenderPipeline> bbs$getPipelineProvider();
}
