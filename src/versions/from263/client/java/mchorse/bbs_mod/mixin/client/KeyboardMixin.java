package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovPlaybackInput;
import mchorse.bbs_mod.graphics.window.AltGrControl;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardMixin
{
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    public void onOnKey(long window, int action, KeyEvent input, CallbackInfo info)
    {
        BBSRendering.lastAction = SdlInput.toAction(action);
        AltGrControl.onKey(SdlInput.toKey(input.key()), BBSRendering.lastAction);
        if (BBSRendering.lastAction == InputCodes.PRESS && BBSModClient.stopPovClipTake(window, SdlInput.toKey(input.key()), 0))
        {
            info.cancel();
            return;
        }

        if (BBSRendering.lastAction != InputCodes.RELEASE && PovPlaybackInput.isLocked() && !PovPlaybackInput.allowsKey(SdlInput.toKey(input.key()), 0))
        {
            info.cancel();
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void bbs$blockPlaybackText(long window, CharacterEvent event, CallbackInfo info)
    {
        if (PovPlaybackInput.isLocked())
        {
            info.cancel();
        }
    }

    @Inject(method = "keyPress", at = @At("TAIL"))
    public void onOnEndKey(long window, int action, KeyEvent input, CallbackInfo info)
    {
        BBSModClient.onEndKey(window, SdlInput.toKey(input.key()), input.key(), SdlInput.toAction(action), SdlInput.toModifiers(input.modifiers()), info);
    }
}
