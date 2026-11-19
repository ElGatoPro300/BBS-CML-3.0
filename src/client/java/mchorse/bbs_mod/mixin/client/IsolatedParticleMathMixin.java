package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Vanilla particle subclasses also use Math.random; scope only their native call sites. */
@Mixin(targets = {
    "net.minecraft.client.particle.AbstractSlowingParticle",
    "net.minecraft.client.particle.BlockFallingDustParticle",
    "net.minecraft.client.particle.BlockLeakParticle",
    "net.minecraft.client.particle.BlockLeakParticle$Falling",
    "net.minecraft.client.particle.BlockLeakParticle$Landing",
    "net.minecraft.client.particle.BubbleColumnUpParticle",
    "net.minecraft.client.particle.CloudParticle",
    "net.minecraft.client.particle.ConnectionParticle",
    "net.minecraft.client.particle.CurrentDownParticle",
    "net.minecraft.client.particle.DamageParticle",
    "net.minecraft.client.particle.DustPlumeParticle",
    "net.minecraft.client.particle.ExplosionSmokeParticle",
    "net.minecraft.client.particle.FishingParticle",
    "net.minecraft.client.particle.LavaEmberParticle",
    "net.minecraft.client.particle.OminousSpawningParticle",
    "net.minecraft.client.particle.PortalParticle",
    "net.minecraft.client.particle.RainSplashParticle",
    "net.minecraft.client.particle.ReversePortalParticle",
    "net.minecraft.client.particle.SnowflakeParticle",
    "net.minecraft.client.particle.SpellParticle",
    "net.minecraft.client.particle.SquidInkParticle",
    "net.minecraft.client.particle.SuspendParticle",
    "net.minecraft.client.particle.WaterBubbleParticle",
    "net.minecraft.client.particle.WaterSuspendParticle"
})
public class IsolatedParticleMathMixin
{
    @WrapOperation(method = {"*", "<init>*"}, at = @At(value = "INVOKE", target = "Ljava/lang/Math;random()D"), require = 0)
    private static double bbs$scopedMath(Operation<Double> original)
    {
        Double value = VanillaParticleScope.random();
        return value == null ? original.call() : value;
    }
}
