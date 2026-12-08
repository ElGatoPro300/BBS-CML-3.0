package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.screen.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native editor window lifetime, render targets and focus. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientWindowMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void bbs$restoreWindowsOnScreenChange(Screen screen, CallbackInfo ci)
    {
        MinecraftClient client = (MinecraftClient) (Object) this;
        /* A virtual POV GUI may attempt navigation while only painting its snapshot. */
        if (client.isOnThread() && client.player instanceof PovGuiPlayer) return;
        if (SceneRenderBackend.currentScreen() != screen) BBSModClient.getWindows().closeAll();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;Z)V", at = @At("HEAD"))
    private void bbs$restoreWindowsBeforeDisconnect(Screen screen, boolean transferring, CallbackInfo ci)
    {
        BBSModClient.getWindows().closeAll();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;Z)V", at = @At("RETURN"))
    private void bbs$leaveWorld(Screen screen, boolean transferring, CallbackInfo ci)
    {
        BBSModClient.onWorldLeft();
    }

    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void bbs$windowFramebuffer(CallbackInfoReturnable<Framebuffer> cir)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();
        if (window != null && BBSModClient.getWindows().isRendering() && window.getRenderer().getFramebuffer() != null)
        {
            cir.setReturnValue(window.getRenderer().getFramebuffer());
            return;
        }
        if (MinecraftClient.getInstance().gameRenderer instanceof SecondarySceneRenderer.Host)
        {
            Framebuffer target = SecondarySceneRenderer.get().getActiveTarget();
            if (target != null) cir.setReturnValue(target);
        }
    }

    @Inject(method = "isWindowFocused", at = @At("HEAD"), cancellable = true)
    private void bbs$editorWindowFocus(CallbackInfoReturnable<Boolean> cir)
    {
        if (BBSModClient.getWindows().inputHandle() != 0L) cir.setReturnValue(true);
    }
}
