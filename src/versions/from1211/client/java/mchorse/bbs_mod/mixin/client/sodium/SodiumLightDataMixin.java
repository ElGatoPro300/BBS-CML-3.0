package mchorse.bbs_mod.mixin.client.sodium;

import mchorse.bbs_mod.client.lighting.BBSDynamicLights;

import net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LightDataAccess.class, remap = false)
public class SodiumLightDataMixin
{
    @Inject(method = "compute", at = @At("RETURN"), cancellable = true, remap = false)
    private void bbs$applyDynamicLight(int x, int y, int z, CallbackInfoReturnable<Integer> cir)
    {
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToSodiumLightWord(original, x, y, z);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
}
