package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/** The colors that a film gives to the sky and the clouds, and how high the clouds are. */
@Mixin(EnvironmentAttributeProbe.class)
public class SkyColorsMixin
{
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true)
    private void bbs$replaceSky(EnvironmentAttribute<?> attribute, float delta, CallbackInfoReturnable<Object> info)
    {
        if (attribute == EnvironmentAttributes.SKY_COLOR)
        {
            Integer argb = BBSRendering.getSkyColor(SkyCurves.SKY_COLOR);

            if (argb != null)
            {
                info.setReturnValue(new Vector3f((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F));
            }
        }
        else if (attribute == EnvironmentAttributes.CLOUD_COLOR)
        {
            Integer argb = BBSRendering.getSkyColor(SkyCurves.CLOUDS_COLOR);

            /* How much is seen through them stays: a dimension without clouds has them invisible */
            if (argb != null)
            {
                info.setReturnValue(new Vector4f((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, ((Vector4fc) info.getReturnValue()).w()));
            }
        }
        else if (attribute == EnvironmentAttributes.CLOUD_HEIGHT)
        {
            Double height = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_HEIGHT);

            if (height != null)
            {
                info.setReturnValue(height.floatValue());
            }
        }
    }
}
