package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovScreenEffects;

import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The blindness and the darkness of who watches a first person replay are not seen in it, only the recorded ones. */
@Mixin(MobEffectFogEnvironment.class)
public abstract class PovEffectFogMixin
{
    @Inject(method = "isApplicable", at = @At("HEAD"), cancellable = true)
    private void bbs$ignoreLiveEffects(CallbackInfoReturnable<Boolean> info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.setReturnValue(false);
        }
    }
}
