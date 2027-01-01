package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The particles that an entity of a film makes in its tick are of the film too. */
@Mixin(ClientLevel.class)
public class ClientWorldFilmParticlesMixin
{
    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void bbs$tickFilmEntity(Entity entity, Operation<Void> original)
    {
        try (FilmParticleScope scope = FilmParticleScope.of(entity))
        {
            original.call(entity);
        }
    }

    @WrapOperation(method = "tickPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void bbs$tickFilmPassenger(Entity entity, Operation<Void> original)
    {
        try (FilmParticleScope scope = FilmParticleScope.of(entity))
        {
            original.call(entity);
        }
    }
}
