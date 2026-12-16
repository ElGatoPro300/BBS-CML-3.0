package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisShaderBridge;

import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.targets.WorldRenderTargets;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Map;

/**
 * Supplies BBS uniform blocks (injected into Iris shaders by {@code ColorMaskTransformMixin})
 * to {@link ExtendedShader#apply} so Iris validates and binds them natively for vanilla draws.
 */
@Mixin(ExtendedShader.class)
public abstract class IrisExtendedShaderMixin
{
    @Shadow(remap = false)
    private Map<WorldRenderTargets.Phase, ExtendedShader.Variant> variants;

    @ModifyVariable(method = "apply", at = @At("HEAD"), argsOnly = true, remap = false)
    private Map<String, Object> bbs$supplyUniformBlocks(Map<String, Object> drawResources)
    {
        if (this.variants == null || this.variants.isEmpty())
        {
            return drawResources;
        }

        ExtendedShader.Variant first = this.variants.values().iterator().next();
        ShaderResourceLayout layout = ((ExtendedShaderVariantAccessor) (Object) first).bbs$layout();

        if (layout == null)
        {
            return drawResources;
        }

        return IrisShaderBridge.supplyBbsUniformBlocks(drawResources, layout);
    }
}
