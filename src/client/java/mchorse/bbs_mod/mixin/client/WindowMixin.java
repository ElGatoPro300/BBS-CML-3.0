package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.framework.WindowCloseGuard;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.platform.Window;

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

    @ModifyVariable(method = "setGuiScale", at = @At("HEAD"), argsOnly = true)
    private int bbs$applyUIScreenScale(int scaleFactor)
    {
        Minecraft client = Minecraft.getInstance();

        if (client != null && client.getWindow() == (Object) this && client.gui != null && client.gui.screen() instanceof UIScreen uiScreen)
        {
            double override = uiScreen.getScaleOverride();

            if (override > 0D)
            {
                return Math.max(1, (int) Math.ceil(override));
            }
        }

        return scaleFactor;
    }

    @Inject(method = "setGuiScale", at = @At("TAIL"))
    private void bbs$applyFractionalScaledDimensions(int scaleFactor, CallbackInfo ci)
    {
        Minecraft client = Minecraft.getInstance();

        if (client != null && client.getWindow() == (Object) this && client.gui != null && client.gui.screen() instanceof UIScreen uiScreen)
        {
            double override = uiScreen.getScaleOverride();

            if (override > 0D)
            {
                this.guiScaledWidth = UIScreenScale.scaledDimension(this.framebufferWidth, override);
                this.guiScaledHeight = UIScreenScale.scaledDimension(this.framebufferHeight, override);
            }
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

    @Inject(method = "shouldClose", at = @At("HEAD"), cancellable = true)
    public void onShouldClose(CallbackInfoReturnable<Boolean> info)
    {
        Window window = (Window) (Object) this;
        Minecraft client = Minecraft.getInstance();

        if (client != null && client.getWindow() == window && WindowCloseGuard.interceptClose(window.handle()))
        {
            info.setReturnValue(false);
        }
    }
}
