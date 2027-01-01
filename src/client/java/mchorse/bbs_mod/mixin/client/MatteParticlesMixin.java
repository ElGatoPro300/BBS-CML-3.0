package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.particle.ElderGuardianParticleRenderer;
import net.minecraft.client.particle.ItemPickupParticleRenderer;
import net.minecraft.client.particle.Particle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import java.util.stream.Stream;

/** The particles that are models leave a picture with no background as the flat ones do. */
@Mixin({ElderGuardianParticleRenderer.class, ItemPickupParticleRenderer.class})
public abstract class MatteParticlesMixin
{
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/Queue;stream()Ljava/util/stream/Stream;"))
    private Stream<Particle> bbs$hideParticles(Stream<Particle> particles)
    {
        return particles.filter((particle) -> !MatteWorld.hidesNow((ManagedVanillaParticle) particle));
    }
}
