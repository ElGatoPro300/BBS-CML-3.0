package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.blaze3d.platform.Window;

import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_Event;

@Mixin(SDLEventHandler.class)
public abstract class SDLEventHandlerMixin
{
    @Shadow
    @Final
    private Window window;

    @Inject(method = "pollEvents", at = @At("HEAD"))
    private void bbs$updateTouch(CallbackInfo info)
    {
        BBSModClient.getTouch().update();
    }

    @Inject(method = "flushInputEvents", at = @At("TAIL"))
    private void bbs$cancelTouch(CallbackInfo info)
    {
        BBSModClient.getTouch().cancel();
    }

    @WrapOperation(method = "pollEvents", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLEvents;SDL_PollEvent(Lorg/lwjgl/sdl/SDL_Event;)Z"))
    private boolean bbs$routeDetachedWindowEvents(SDL_Event event, Operation<Boolean> original)
    {
        while (original.call(event))
        {
            if (BBSModClient.getTouch().take(event))
            {
                continue;
            }

            BBSModClient.getPen().follow(event);

            long handle = SDLEvents.SDL_GetWindowFromEvent(event);

            if (handle != 0L && handle != this.window.handle()
                && BBSModClient.getWindows() != null
                && BBSModClient.getWindows().dispatchNativeEvent(handle, event))
            {
                continue;
            }

            return true;
        }

        return false;
    }
}
