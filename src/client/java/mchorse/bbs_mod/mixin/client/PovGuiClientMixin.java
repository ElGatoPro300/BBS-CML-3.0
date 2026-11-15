package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.graphics.window.EngineApi;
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

@Mixin(MinecraftClient.class)
public abstract class PovGuiClientMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayNavigation(Screen screen, CallbackInfo info)
    {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (client.isOnThread() && client.player instanceof PovGuiPlayer player)
        {
            player.blockScreen();
            info.cancel();

            return;
        }

        if (EngineApi.currentScreen() != screen)
        {
            BBSModClient.getWindows().closeAll();
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;Z)V", at = @At("HEAD"))
    private void bbs$restorePanelsBeforeDisconnect(Screen screen, boolean transferring, CallbackInfo ci)
    {
        BBSModClient.getWindows().closeAll();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;Z)V", at = @At("RETURN"))
    private void bbs$releaseTweenAfterDisconnect(Screen screen, boolean transferring, CallbackInfo ci)
    {
        /* Disconnect renders waiting frames after the networking event, which can recreate tween textures. */
        TextureTweenManager.get().invalidateAll();
    }

    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void bbs$activeFramebuffer(CallbackInfoReturnable<Framebuffer> cir)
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

            if (target != null)
            {
                cir.setReturnValue(target);
            }
        }
    }

    @Inject(method = "isWindowFocused", at = @At("HEAD"), cancellable = true)
    private void bbs$keepEditorActive(CallbackInfoReturnable<Boolean> cir)
    {
        if (BBSModClient.getWindows().inputHandle() != 0L)
        {
            cir.setReturnValue(true);
        }
    }
}
