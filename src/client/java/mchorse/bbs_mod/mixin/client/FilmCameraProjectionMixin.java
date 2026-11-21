package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Keeps the film camera's aspect ratio independent of Iris render target allocation. */
@Mixin(Camera.class)
public abstract class FilmCameraProjectionMixin
{
    @ModifyArgs(method = "setupPerspective", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
    private void bbs$filmAspect(Args args)
    {
        if (BBSRendering.isCustomSize() && !SecondarySceneRenderer.get().isRendering())
        {
            args.set(3, (float) BBSRendering.getVideoWidth());
            args.set(4, (float) BBSRendering.getVideoHeight());
        }
    }
}
