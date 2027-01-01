package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.renderer.ShaderInstance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mojang.blaze3d.shaders.BlendMode;

@Mixin(ShaderInstance.class)
public class ShaderProgramBlendMixin
{
    @Redirect(
        method = "apply",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/BlendMode;apply()V")
    )
    private void bbs$preserveCallerBlend(BlendMode blendState)
    {
        if (!BBSShaders.keepsCallerBlend((ShaderInstance) (Object) this))
        {
            blendState.apply();
        }
    }
}
