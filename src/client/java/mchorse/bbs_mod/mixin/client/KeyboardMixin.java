package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovPlaybackInput;
import mchorse.bbs_mod.graphics.window.AltGrControl;

import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.glfw.GLFW;

@Mixin(Keyboard.class)
public class KeyboardMixin
{
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    public void onOnKey(long window, int action, KeyInput input, CallbackInfo info)
    {
        BBSRendering.lastAction = action;
        AltGrControl.onKey(input.key(), action);
        if (action == GLFW.GLFW_PRESS && BBSModClient.stopPovClipTake(window, input.key(), input.scancode()))
        {
            info.cancel();
            return;
        }

        if (action != GLFW.GLFW_RELEASE && PovPlaybackInput.isLocked() && !PovPlaybackInput.allowsKey(input.key(), input.scancode()))
        {
            info.cancel();
        }
    }

    @Inject(method = "onChar", at = @At("HEAD"), cancellable = true)
    private void bbs$blockPlaybackText(CallbackInfo info)
    {
        if (PovPlaybackInput.isLocked())
        {
            info.cancel();
        }
    }

    @Inject(method = "onKey", at = @At("TAIL"))
    public void onOnEndKey(long window, int action, KeyInput input, CallbackInfo info)
    {
        BBSModClient.onEndKey(window, input.key(), input.scancode(), action, input.modifiers(), info);
    }
}
