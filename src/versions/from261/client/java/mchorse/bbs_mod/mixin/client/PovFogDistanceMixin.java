package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovFog;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The recorded blindness and darkness, after {@link SkyFogMixin}: they are over any fog. Before Sodium reads it for the terrain. */
@Mixin(value = FogRenderer.class, priority = 950)
public abstract class PovFogDistanceMixin
{
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void bbs$recordedFog(CallbackInfoReturnable<FogData> info)
    {
        PovFog fog = PovFog.current();

        if (fog == null)
        {
            return;
        }

        FogData data = info.getReturnValue();

        data.color.mul(fog.brightness(), fog.brightness(), fog.brightness(), 1F);
        data.environmentalStart = fog.start();
        data.environmentalEnd = fog.end();
        data.renderDistanceStart = fog.start();
        data.renderDistanceEnd = fog.end();
        data.skyEnd = fog.skyEnd();
        data.cloudEnd = fog.skyEnd();
    }
}
