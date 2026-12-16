package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisExternalResources;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(TransformPatcher.class)
public abstract class IrisProgramLayoutMixin
{
    @Inject(method = "patchProgram", at = @At("RETURN"), cancellable = true, remap = false)
    private static void bbs$filterPatchedLayout(String name, Map<PatchShaderType, String> sources,
        ProgramSamplers samplers, DrawUniforms uniforms, ColorAttachmentPlan.Program outputs,
        CallbackInfoReturnable<PatchedShader> info)
    {
        PatchedShader filtered = IrisExternalResources.filterPatched(info.getReturnValue(), samplers);

        if (filtered != info.getReturnValue())
        {
            info.setReturnValue(filtered);
        }
    }
}
