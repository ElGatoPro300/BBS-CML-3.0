package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The particles that an entity of a film makes in its tick are of the film too. */
@Mixin(ClientWorld.class)
public class ClientWorldFilmParticlesMixin
{
    @WrapOperation(method = "tickEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;tick()V"))
    private void bbs$tickFilmEntity(Entity entity, Operation<Void> original)
    {
        try (FilmParticleScope scope = FilmParticleScope.of(entity))
        {
            original.call(entity);
        }
    }

    @WrapOperation(method = "tickPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;tickRiding()V"))
    private void bbs$tickFilmPassenger(Entity entity, Operation<Void> original)
    {
        try (FilmParticleScope scope = FilmParticleScope.of(entity))
        {
            original.call(entity);
        }
    }
}
