package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.BillboardParticleRenderer;
import net.minecraft.client.particle.BillboardParticleSubmittable;
import net.minecraft.client.render.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(BillboardParticleRenderer.class)
public abstract class BillboardParticleRendererFormMixin
{
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/BillboardParticle;render(Lnet/minecraft/client/particle/BillboardParticleSubmittable;Lnet/minecraft/client/render/Camera;F)V"))
    private void bbs$renderOwned(BillboardParticle particle, BillboardParticleSubmittable batch, Camera camera, float transition, Operation<Void> original)
    {
        if (MatteWorld.hidesNow((ManagedVanillaParticle) particle))
        {
            return;
        }

        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        original.call(particle, batch, camera, emitter == null ? transition : emitter.getTransition(transition));
    }
}
