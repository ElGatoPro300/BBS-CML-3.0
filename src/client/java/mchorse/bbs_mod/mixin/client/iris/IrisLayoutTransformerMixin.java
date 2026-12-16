package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisVertexLayout;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.transformer.LayoutTransformer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;

/**
 * Reserves canonical entity/UI vertex attribute locations on OpenGL shaders before Iris 1.12's
 * {@link LayoutTransformer} assigns arbitrary alphabetical locations.
 */
@Mixin(value = LayoutTransformer.class, remap = false)
public abstract class IrisLayoutTransformerMixin
{
    @Inject(method = "transformGrouped", at = @At("HEAD"), remap = false)
    private static void bbs$assignCanonicalVertexLocations(
        ASTParser parser,
        Map<PatchShaderType, TranslationUnit> trees,
        boolean vulkan,
        CallbackInfo ci
    )
    {
        IrisVertexLayout.assignCanonicalLocations(trees, vulkan);
    }
}
