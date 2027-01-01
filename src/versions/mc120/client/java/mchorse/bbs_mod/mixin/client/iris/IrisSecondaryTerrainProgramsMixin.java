package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.irisshaders.iris.compat.sodium.impl.shader_overrides.IrisChunkProgramOverrides;
import net.irisshaders.iris.compat.sodium.impl.shader_overrides.IrisChunkShaderInterface;

import me.jellysquid.mods.sodium.client.gl.shader.GlProgram;
import me.jellysquid.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = IrisChunkProgramOverrides.class, remap = false)
public class IrisSecondaryTerrainProgramsMixin
{
    @Inject(method = "getProgramOverride", at = @At("HEAD"), cancellable = true)
    private void bbs$useSecondaryTerrainPrograms(TerrainRenderPass pass, ChunkVertexType vertexType, CallbackInfoReturnable<GlProgram<IrisChunkShaderInterface>> cir)
    {
        Object active = SecondarySceneRenderer.get().getActiveTerrainPrograms();

        if (active instanceof IrisChunkProgramOverrides programs && active != this)
        {
            cir.setReturnValue(programs.getProgramOverride(pass, vertexType));
        }
    }
}
