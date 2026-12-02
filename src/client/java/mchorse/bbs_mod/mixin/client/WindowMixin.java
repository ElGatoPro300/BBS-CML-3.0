package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.framework.WindowCloseGuard;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.platform.Window;

import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Event;

@Mixin(Window.class)
public class WindowMixin
{
    @Shadow
    private int width;

    @Shadow
    private int height;

    @Shadow
    private int framebufferWidth;

    @Shadow
    private int framebufferHeight;

    @Shadow
    private int guiScaledWidth;

    @Shadow
    private int guiScaledHeight;

    @Shadow
    private int guiScale;

    @Inject(method = "getScreenWidth", at = @At("HEAD"), cancellable = true)
    public void onGetWidth(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getNativeWidth());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue(BBSRendering.getVideoWidth());
        }
    }

    @Inject(method = "getScreenHeight", at = @At("HEAD"), cancellable = true)
    public void onGetHeight(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getNativeHeight());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue(BBSRendering.getVideoHeight());
        }
    }

    @Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
    public void onGetFramebufferWidth(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getViewport().pixelWidth());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue((int) (BBSRendering.getVideoWidth() * BBSModClient.getOriginalFramebufferScale()));
        }
    }

    @Inject(method = "getHeight", at = @At("HEAD"), cancellable = true)
    public void onGetFramebufferHeight(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getViewport().pixelHeight());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue((int) (BBSRendering.getVideoHeight() * BBSModClient.getOriginalFramebufferScale()));
        }
    }

    @Inject(method = "getGuiScaledWidth", at = @At("HEAD"), cancellable = true)
    public void onGetScaledWidth(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getViewport().width());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue((int) (BBSRendering.getVideoWidth() / this.guiScale * BBSModClient.getOriginalFramebufferScale()));
        }
    }

    @Inject(method = "getGuiScaledHeight", at = @At("HEAD"), cancellable = true)
    public void onGetScaledHeight(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(window.getViewport().height());

            return;
        }

        if (BBSRendering.canReplaceFramebuffer())
        {
            info.setReturnValue((int) (BBSRendering.getVideoHeight() / this.guiScale * BBSModClient.getOriginalFramebufferScale()));
        }
    }

    @Inject(method = "getGuiScale", at = @At("HEAD"), cancellable = true)
    public void onGetScaleFactor(CallbackInfoReturnable<Integer> info)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();

        if (window != null)
        {
            info.setReturnValue(Math.max(1, (int) Math.round(window.getViewport().scale())));
        }
    }

    @Inject(method = "requestClose", at = @At("HEAD"), cancellable = true)
    private void bbs$confirmWindowClose(CallbackInfo info)
    {
        Window window = (Window) (Object) this;
        Minecraft client = Minecraft.getInstance();

        /* Cancel before the engine sets its flag or starts the shutdown watchdog. */
        if (client != null && client.getWindow() == window && WindowCloseGuard.interceptClose())
        {
            info.cancel();
        }
    }

    @Inject(method = "handleEvent", at = @At("HEAD"), cancellable = true)
    private void bbs$ignoreDetachedWindowEvents(SDL_Event event, CallbackInfo info)
    {
        int type = event.type();

        /* SDL3 shares one event queue; keep secondary detached window events off Minecraft's main window. */
        if (type >= SDLEvents.SDL_EVENT_WINDOW_FIRST && type <= SDLEvents.SDL_EVENT_WINDOW_LAST
            && event.window().windowID() != SDLVideo.SDL_GetWindowID(((Window) (Object) this).handle()))
        {
            info.cancel();
        }
    }
}
