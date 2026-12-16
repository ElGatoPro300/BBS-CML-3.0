package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.opengl.GlLooseUniforms;
import net.irisshaders.iris.pipeline.transform.Std140Type;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

/**
 * Prevents Iris's loose uniform uploader from zeroing BBS-managed uniforms injected into shader
 * pack programs ({@code bbsMaterialActive}, {@code bbsEmission}, {@code bbsMaskOn}, etc.).
 */
@Mixin(GlLooseUniforms.class)
public abstract class IrisGlLooseUniformsMixin
{
    @Inject(method = "upload(Ljava/lang/String;Lnet/irisshaders/iris/pipeline/transform/Std140Type;IILjava/nio/ByteBuffer;Lorg/lwjgl/system/MemoryStack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$skipBbsUniforms(String name, Std140Type type, int arrayIndex, int offset, ByteBuffer data, MemoryStack stack, CallbackInfo info)
    {
        if (name != null && name.length() > 3 && name.startsWith("bbs") && Character.isUpperCase(name.charAt(3)))
        {
            info.cancel();
        }
    }
}
