package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackInput;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scripted POV presentation cannot execute the real player's attack or use actions. */
@Mixin(Minecraft.class)
public class PovClientInputMixin
{
    @Inject(method = "tick", at = @At("HEAD"))
    private void bbs$detachLiveUse(CallbackInfo info)
    {
        PovPlaybackInput.clearLiveUse();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void bbs$blockAttack(CallbackInfoReturnable<Boolean> info)
    {
        if (PovPlaybackInput.isLocked())
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void bbs$blockUse(CallbackInfo info)
    {
        if (PovPlaybackInput.isLocked())
        {
            info.cancel();
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void bbs$blockBreaking(boolean breaking, CallbackInfo info)
    {
        if (PovPlaybackInput.isLocked())
        {
            info.cancel();
        }
    }
}
