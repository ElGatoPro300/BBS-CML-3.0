package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Route vanilla modifier queries to the editor window receiving input. */
@Mixin(Screen.class)
public abstract class ScreenWindowInputMixin
{
    @Inject(method = "hasControlDown", at = @At("HEAD"), cancellable = true)
    private static void bbs$windowControl(CallbackInfoReturnable<Boolean> cir)
    {
        boolean isMac = Util.getPlatform() == Util.OS.OSX;
        bbs$modifier(cir, isMac ? InputCodes.KEY_LEFT_SUPER : InputCodes.KEY_LEFT_CONTROL,
            isMac ? InputCodes.KEY_RIGHT_SUPER : InputCodes.KEY_RIGHT_CONTROL);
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

    private static void bbs$modifier(CallbackInfoReturnable<Boolean> cir, int left, int right)
    {
        DetachedWindow window = BBSModClient.getWindows().getInputWindow();
        if (window != null)
        {
            cir.setReturnValue(window.isKeyPressed(left) || window.isKeyPressed(right));
        }
    }
}
