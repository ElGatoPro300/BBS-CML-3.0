package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.lwjgl.glfw.GLFW;

@Mixin(Screen.class)
public abstract class PovGuiScreenMixin
{
    @Inject(method = "applyBlur", at = @At("HEAD"), cancellable = true)
    private void bbs$keepGuiReplaySurface(float delta, CallbackInfo info)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.isOnThread() && client.player instanceof PovGuiPlayer)
        {
            info.cancel();
        }
    }

    @Inject(method = "hasControlDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$nativeControl(CallbackInfoReturnable<Boolean> cir)
    {
        bbs$modifier(cir, MinecraftClient.IS_SYSTEM_MAC ? GLFW.GLFW_KEY_LEFT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL,
            MinecraftClient.IS_SYSTEM_MAC ? GLFW.GLFW_KEY_RIGHT_SUPER : GLFW.GLFW_KEY_RIGHT_CONTROL);
    }

    @Inject(method = "hasShiftDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$nativeShift(CallbackInfoReturnable<Boolean> cir)
    {
        bbs$modifier(cir, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    @Inject(method = "hasAltDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$nativeAlt(CallbackInfoReturnable<Boolean> cir)
    {
        bbs$modifier(cir, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT);
    }

    private static void bbs$modifier(CallbackInfoReturnable<Boolean> cir, int left, int right)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();

        if (window != null)
        {
            cir.setReturnValue(window.isKeyPressed(left) || window.isKeyPressed(right));

            return;
        }

        long handle = BBSModClient.getWindows().inputHandle();

        if (handle != 0L)
        {
            cir.setReturnValue(GLFW.glfwGetKey(handle, left) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, right) == GLFW.GLFW_PRESS);
        }
    }
}
