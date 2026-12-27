package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.renderer.culling.Frustum;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Frustum.class)
public class FrustumMixin
{
    /** It moves the frustum back until it is wide enough, which a parallel one never gets. */
    @Inject(method = "offsetToFullyIncludeCameraCube", at = @At("HEAD"), cancellable = true)
    private void bbs$keepParallel(int size, CallbackInfoReturnable<Frustum> cir)
    {
        if (SecondarySceneRenderer.get().isFlat())
        {
            cir.setReturnValue((Frustum) (Object) this);
        }
    }
}
