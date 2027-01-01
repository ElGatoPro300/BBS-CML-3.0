package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.particle.ElderGuardianParticleGroup;
import net.minecraft.client.particle.ItemPickupParticleGroup;
import net.minecraft.client.particle.Particle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import java.util.stream.Stream;

/** The particles that are models leave a picture with no background as the flat ones do. */
@Mixin({ElderGuardianParticleGroup.class, ItemPickupParticleGroup.class})
public abstract class MatteParticlesMixin
{
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/Queue;stream()Ljava/util/stream/Stream;"))
    private Stream<Particle> bbs$hideParticles(Stream<Particle> particles)
    {
        return particles.filter((particle) -> !MatteWorld.hidesNow((ManagedVanillaParticle) particle));
    }
}
