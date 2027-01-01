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
        ShaderInstance program = (ShaderInstance) (Object) this;

        /* These leave the blending to who draws with them, as all of them do from 1.21 on */
        if (program != BBSShaders.getEnchantGlint() && program != BBSShaders.getSoftArmorGlint() && program != BBSShaders.getParticleMaskProgram())
        {
            blendState.apply();
        }
    }
}
