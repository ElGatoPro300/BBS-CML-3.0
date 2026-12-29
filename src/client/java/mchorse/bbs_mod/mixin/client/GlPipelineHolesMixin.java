package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Gives the holes of a dissolve to the programs that draw forms. The sources are the ones that the engine wrote again for OpenGL, so they can have values of their own out of any block.
 */
@Mixin(GlPipelineRecompiler.class)
public class GlPipelineHolesMixin
{
    @WrapMethod(method = "compileProgram")
    private GlProgram bbs$compileWithHoles(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> sources, Operation<GlProgram> original)
    {
        Map<BackendRenderPipeline.CreateInfo.Shader, String> patched = HoleSources.patch(info, sources);

        if (patched == sources)
        {
            return original.call(info, sources);
        }

        GlProgram program = original.call(info, patched);

        if (program != null)
        {
            return program;
        }

        /* One written in a way of its own, by a resource pack or another mod, stays as it was. If it is broken by itself, it says so again */
        LoggerFactory.getLogger("BBS/Holes").warn("The program of {} is loaded without the holes of a dissolve", info.name());

        return original.call(info, sources);
    }
}
