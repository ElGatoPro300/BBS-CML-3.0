package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.input.GamepadPointer;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mouse.class)
public class MouseMixin
{
    @Inject(method = "getX", at = @At("HEAD"), cancellable = true)
    private void bbs$nativeCursorX(CallbackInfoReturnable<Double> cir)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        if (pointer.isInWindow(window))
        {
            cir.setReturnValue(pointer.getWindowX());
        }
        else if (window != null)
        {
            cir.setReturnValue(window.getCursorX());
        }
    }

    @Inject(method = "getY", at = @At("HEAD"), cancellable = true)
    private void bbs$nativeCursorY(CallbackInfoReturnable<Double> cir)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        if (pointer.isInWindow(window))
        {
            cir.setReturnValue(pointer.getWindowY());
        }
        else if (window != null)
        {
            cir.setReturnValue(window.getCursorY());
        }
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"))
    public void mouseScroll(long window, double horizontal, double vertical, CallbackInfo ci)
    {
        if (window == Window.getWindow())
        {
            Window.setVerticalScroll((int) vertical);
        }

        if (MinecraftClient.getInstance().currentScreen instanceof UIScreen screen)
        {
            screen.setHorizontal(horizontal);
        }
    }
}
