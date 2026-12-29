package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeInterpolator;
import net.minecraft.world.attribute.EnvironmentAttributes;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The colors that a film gives to the sky and the clouds, and how high the clouds are. */
@Mixin(EnvironmentAttributeInterpolator.class)
public class SkyColorsMixin
{
    @Inject(method = "get", at = @At("RETURN"), cancellable = true)
    private void bbs$replaceSky(EnvironmentAttribute<?> attribute, float delta, CallbackInfoReturnable<Object> info)
    {
        if (attribute == EnvironmentAttributes.SKY_COLOR_VISUAL)
        {
            Integer argb = BBSRendering.getSkyColor(SkyCurves.SKY_COLOR);

            if (argb != null)
            {
                info.setReturnValue(argb | Colors.A100);
            }
        }
        else if (attribute == EnvironmentAttributes.CLOUD_COLOR_VISUAL)
        {
            Integer argb = BBSRendering.getSkyColor(SkyCurves.CLOUDS_COLOR);

            /* How much is seen through them stays: a dimension without clouds has them invisible */
            if (argb != null)
            {
                info.setReturnValue(argb & Colors.RGB | (Integer) info.getReturnValue() & Colors.A100);
            }
        }
        else if (attribute == EnvironmentAttributes.CLOUD_HEIGHT_VISUAL)
        {
            Double height = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_HEIGHT);

            if (height != null)
            {
                info.setReturnValue(height.floatValue());
            }
        }
    }
}
