package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.rendering.shadow.ShadowDitherSource;

import net.irisshaders.iris.opengl.GlLooseUniforms;
import net.irisshaders.iris.pipeline.transform.Std140Type;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.Set;

/**
 * Prevents Iris's loose uniform uploader from zeroing BBS-managed per-draw uniforms injected into
 * shader pack programs, while still letting Iris upload Iris-managed BBS uniforms such as
 * {@code bbsCelestialYaw} and {@code bbs_*} shader-curve uniforms.
 */
@Mixin(GlLooseUniforms.class)
public abstract class IrisGlLooseUniformsMixin
{
    @Unique
    private static final Set<String> BBS_MANAGED_UNIFORMS = Set.of(
        "bbsEmission",
        "bbsFormOn",
        "bbsFxLate",
        "bbsMaskOn",
        "bbsMaskedOpacity",
        "bbsMaterialActive",
        "bbsMaterialIntensity",
        "bbsPaintTint",
        "bbsSurfaceMode",
        "bbsToForm",
        "bbsUseMask",
        HoleSourcePatch.HOLES,
        HoleSourcePatch.AMOUNTS,
        HoleSourcePatch.ENDS,
        HoleSourcePatch.REST,
        ShadowDitherSource.UNIFORM
    );

    @Inject(method = "upload(Ljava/lang/String;Lnet/irisshaders/iris/pipeline/transform/Std140Type;IILjava/nio/ByteBuffer;Lorg/lwjgl/system/MemoryStack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$skipBbsUniforms(String name, Std140Type type, int arrayIndex, int offset, ByteBuffer data, MemoryStack stack, CallbackInfo info)
    {
        if (name != null && BBS_MANAGED_UNIFORMS.contains(name))
        {
            info.cancel();
        }
    }
}
