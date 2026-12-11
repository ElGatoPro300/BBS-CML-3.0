package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.window.AltGrControl;

import net.minecraft.client.util.InputUtil;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.lwjgl.glfw.GLFW;

/** Every reading of a held key goes through here: the Control that AltGr leaves behind is not one. */
@Mixin(InputUtil.class)
public class AltGrControlMixin
{
    @Inject(method = "isKeyPressed", at = @At("HEAD"), cancellable = true)
    private static void bbs$dropFakeControl(long handle, int code, CallbackInfoReturnable<Boolean> info)
    {
        if (code == GLFW.GLFW_KEY_LEFT_CONTROL && AltGrControl.isFake())
        {
            info.setReturnValue(false);
        }
    }
}
