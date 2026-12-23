package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.spike.ShaderSpike;

import net.minecraft.client.gl.GlProgramManager;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramSetupView;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Temporary, see {@link ShaderSpike}: declares the capture of the clip positions before a program is linked. */
@Mixin(GlProgramManager.class)
public class GlProgramManagerSpikeMixin
{
    private static final String LINK = "Lcom/mojang/blaze3d/platform/GlStateManager;glLinkProgram(I)V";

    @Inject(method = "linkProgram(Lnet/minecraft/client/gl/ShaderProgramSetupView;)V", at = @At(value = "INVOKE", target = LINK, remap = false))
    private static void bbs$beforeLink(ShaderProgramSetupView program, CallbackInfo info)
    {
        if (ShaderSpike.ON)
        {
            ShaderSpike.beforeLink(program.getGlRef());
        }
    }

    @Inject(method = "linkProgram(Lnet/minecraft/client/gl/ShaderProgramSetupView;)V", at = @At(value = "INVOKE", target = LINK, remap = false, shift = At.Shift.AFTER))
    private static void bbs$afterLink(ShaderProgramSetupView program, CallbackInfo info)
    {
        if (ShaderSpike.ON)
        {
            ShaderSpike.afterLink(program.getGlRef(), program instanceof ShaderProgram shader ? shader.getName() : "?");
        }
    }
}
