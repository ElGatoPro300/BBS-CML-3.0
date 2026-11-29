package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gl.GlBlendState;
import net.minecraft.client.gl.ShaderProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ShaderProgram.class)
public class ShaderProgramBlendMixin
{
    @Redirect(
        method = "bind",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/GlBlendState;enable()V")
    )
    private void bbs$preserveCallerBlend(GlBlendState blendState)
    {
        if (!BBSShaders.keepsCallerBlend((ShaderProgram) (Object) this))
        {
            blendState.enable();
        }
    }
}
