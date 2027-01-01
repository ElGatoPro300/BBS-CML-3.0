package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.particle.Particle;
import net.minecraft.util.RandomSource;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(Particle.class)
public class IsolatedParticleRandomMixin
{
    @Shadow @Final protected RandomSource random;

    @WrapOperation(method = "<init>(Lnet/minecraft/client/multiplayer/ClientLevel;DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;"))
    private static RandomSource bbs$seededConstruction(Operation<RandomSource> original)
    {
        Long seed = VanillaParticleScope.seed();
        return seed == null ? original.call() : RandomSource.create(seed);
    }

    @WrapOperation(method = "<init>(Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDD)V", at = @At(value = "INVOKE", target = "Ljava/lang/Math;random()D"))
    private double bbs$seededInitialVelocity(Operation<Double> original)
    {
        return VanillaParticleScope.seed() == null ? original.call() : this.random.nextDouble();
    }
}
