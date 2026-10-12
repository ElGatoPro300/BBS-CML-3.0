package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;

import net.minecraft.client.particle.ElderGuardianParticle;
import net.minecraft.client.render.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(targets = "net.minecraft.client.particle.ElderGuardianParticleRenderer$State")
public abstract class ElderGuardianParticleStateMixin
{
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static float bbs$transition(float transition, ElderGuardianParticle particle, Camera camera, float originalTransition)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        return emitter == null ? transition : emitter.getTransition(transition);
    }
}
