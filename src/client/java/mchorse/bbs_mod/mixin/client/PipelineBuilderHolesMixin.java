package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;

/** Makes the sources of the programs that leave out the holes of a dissolve from the ones they are copies of. */
@Mixin(PipelineBuilder.class)
public class PipelineBuilderHolesMixin
{
    @WrapMethod(method = "loadShaderSource")
    private static String bbs$loadWithHoles(Identifier shader, ShaderType type, ShaderSource sources, Operation<String> original)
    {
        Identifier whole = HoleSources.wholeOf(shader);

        return whole == null ? original.call(shader, type, sources) : HoleSources.patch(shader, type, original.call(whole, type, sources));
    }
}
