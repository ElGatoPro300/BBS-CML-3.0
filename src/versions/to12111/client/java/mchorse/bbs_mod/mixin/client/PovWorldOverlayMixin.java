package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovScreenEffects;

import net.minecraft.client.renderer.ScreenEffectRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class PovWorldOverlayMixin
{
    @Inject(method = "renderScreenEffect", at = @At("HEAD"), cancellable = true)
    private static void bbs$ignoreLiveOverlays(CallbackInfo info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.cancel();
        }
    }
}
