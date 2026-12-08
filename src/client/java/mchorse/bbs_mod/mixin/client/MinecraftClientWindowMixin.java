package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native editor window lifetime, render targets and focus. */
@Mixin(Minecraft.class)
public abstract class MinecraftClientWindowMixin
{
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void bbs$restoreWindowsBeforeDisconnect(CallbackInfo ci)
    {
        BBSModClient.getWindows().closeAll();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("RETURN"))
    private void bbs$leaveWorld(CallbackInfo ci)
    {
        BBSModClient.onWorldLeft();
    }
    @Inject(method = "isWindowActive", at = @At("HEAD"), cancellable = true)
    private void bbs$editorWindowFocus(CallbackInfoReturnable<Boolean> cir)
    {
        if (BBSModClient.getWindows().inputHandle() != 0L) cir.setReturnValue(true);
    }
}
