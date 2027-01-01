package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.renderer.DimensionSpecialEffects;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DimensionSpecialEffects.class)
public class CloudsHeightMixin
{
    @Inject(method = "getCloudHeight", at = @At("RETURN"), cancellable = true)
    private void bbs$getCloudsHeight(CallbackInfoReturnable<Float> info)
    {
        Double height = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_HEIGHT);

        /* A dimension without clouds has none */
        if (height != null && !Float.isNaN(info.getReturnValue()))
        {
            info.setReturnValue(height.floatValue());
        }
    }
}
