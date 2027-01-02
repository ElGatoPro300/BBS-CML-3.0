package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.window.AltGrControl;
import mchorse.bbs_mod.ui.input.VirtualInputState;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;

/** Route vanilla modifier queries to the editor window receiving input. */
@Mixin(Screen.class)
public abstract class ScreenWindowInputMixin
{
    @Inject(method = "hasControlDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$windowControl(CallbackInfoReturnable<Boolean> cir)
    {
        if (bbs$isHeldByGamepad(InputCodes.KEY_LEFT_CONTROL, InputCodes.KEY_RIGHT_CONTROL))
        {
            cir.setReturnValue(true);

            return;
        }

        /* The Control that AltGr leaves behind is not one: only the right one counts then */
        if (AltGrControl.isFake() && BBSModClient.getWindows().getInputWindow() == null)
        {
            cir.setReturnValue(InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), InputCodes.KEY_RIGHT_CONTROL));

            return;
        }

        bbs$modifier(cir, Minecraft.ON_OSX ? InputCodes.KEY_LEFT_SUPER : InputCodes.KEY_LEFT_CONTROL,
            Minecraft.ON_OSX ? InputCodes.KEY_RIGHT_SUPER : InputCodes.KEY_RIGHT_CONTROL);
    }

    @Inject(method = "hasShiftDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$windowShift(CallbackInfoReturnable<Boolean> cir)
    {
        bbs$modifier(cir, InputCodes.KEY_LEFT_SHIFT, InputCodes.KEY_RIGHT_SHIFT);
    }

    @Inject(method = "hasAltDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$windowAlt(CallbackInfoReturnable<Boolean> cir)
    {
        bbs$modifier(cir, InputCodes.KEY_LEFT_ALT, InputCodes.KEY_RIGHT_ALT);
    }

    private static boolean bbs$isHeldByGamepad(int left, int right)
    {
        VirtualInputState state = BBSModClient.getGamepad().getState();

        return state.isKeyHeld(left) || state.isKeyHeld(right);
    }

    private static void bbs$modifier(CallbackInfoReturnable<Boolean> cir, int left, int right)
    {
        if (bbs$isHeldByGamepad(left, right))
        {
            cir.setReturnValue(true);

            return;
        }

        DetachedWindow window = BBSModClient.getWindows().getInputWindow();
        if (window != null)
        {
            cir.setReturnValue(window.isKeyPressed(left) || window.isKeyPressed(right));
            return;
        }
        long handle = BBSModClient.getWindows().inputHandle();
        if (handle != 0L)
        {
            cir.setReturnValue(GLFW.glfwGetKey(handle, left) == InputCodes.PRESS
                || GLFW.glfwGetKey(handle, right) == InputCodes.PRESS);
        }
    }
}
