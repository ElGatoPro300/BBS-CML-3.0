package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.effects.color.render.iris.IrisColorMaskAdapter;
import mchorse.bbs_mod.utils.iris.MaterialShaderTransformer;
import mchorse.bbs_mod.utils.iris.PackPatchReport;

import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.shaderpack.texture.TextureStage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;

import java.util.Map;
import java.util.Set;

@Mixin(TransformPatcher.class)
public class ColorMaskTransformMixin
{
    @Inject(method = "patchVanilla", at = @At("RETURN"), cancellable = true, remap = false)
    private static void patchColorMask(String name, String vertex, String geometry, String tessControl,
        String tessEval, String fragment, AlphaTest alphaTest, boolean lines, boolean chunkOffset, boolean isShadow,
        ShaderAttributeInputs inputs, Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textures,
        Set<?> extraInputs, CallbackInfoReturnable<Map<PatchShaderType, String>> info)
    {
        Map<PatchShaderType, String> before = info.getReturnValue();
        Map<PatchShaderType, String> after = MaterialShaderTransformer.patch(name, IrisColorMaskAdapter.patch(name, before));

        PackPatchReport.report(name, before, after);
        info.setReturnValue(after);
    }
}
