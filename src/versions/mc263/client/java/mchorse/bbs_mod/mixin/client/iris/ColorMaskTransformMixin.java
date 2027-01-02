package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.effects.color.render.iris.IrisColorMaskAdapter;
import mchorse.bbs_mod.rendering.soft.PackAlphaCutPatch;
import mchorse.bbs_mod.utils.iris.MaterialShaderTransformer;
import mchorse.bbs_mod.utils.iris.PackHolePrograms;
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

import org.slf4j.LoggerFactory;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;

import java.util.EnumMap;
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
        Map<PatchShaderType, String> after = before;

        /* Each patch is optional: a pack that one of them cannot handle keeps the program as it was (and the other patch still applies) and never stops the game */
        try
        {
            after = IrisColorMaskAdapter.patch(name, after);
        }
        catch (Exception | StackOverflowError e)
        {
            LoggerFactory.getLogger("BBS/ColorMask").warn("Color patch skipped for the program {}: {}", name, String.valueOf(e));
        }

        try
        {
            after = MaterialShaderTransformer.patch(name, after);
        }
        catch (Exception | StackOverflowError e)
        {
            LoggerFactory.getLogger("BBS/Material").warn("Material patch skipped for the program {}: {}", name, String.valueOf(e));
        }

        try
        {
            after = PackHolePrograms.patch(name, after);
        }
        catch (Exception | StackOverflowError e)
        {
            LoggerFactory.getLogger("BBS/Holes").warn("Holes of a dissolve skipped for the program {}: {}", name, String.valueOf(e));
        }

        try
        {
            String cut = after == null ? null : after.get(PatchShaderType.FRAGMENT);
            String faded = PackAlphaCutPatch.patch(name, cut);

            if (faded != null && !faded.equals(cut))
            {
                after = new EnumMap<>(after);
                after.put(PatchShaderType.FRAGMENT, faded);
            }
        }
        catch (Exception | StackOverflowError e)
        {
            LoggerFactory.getLogger("BBS/Fade").warn("The limit of the opacity stays in the program {}: {}", name, String.valueOf(e));
        }

        try
        {
            PackPatchReport.report(name, before, after);
        }
        catch (Exception | StackOverflowError e)
        {
            LoggerFactory.getLogger("BBS/ColorMask").warn("Patch report skipped for the program {}: {}", name, String.valueOf(e));
        }

        info.setReturnValue(after);
    }
}
