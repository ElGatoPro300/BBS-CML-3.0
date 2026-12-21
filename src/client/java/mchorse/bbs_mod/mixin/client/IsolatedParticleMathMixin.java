package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Vanilla particle subclasses also use Math.random; scope only their native call sites. */
@Mixin(targets = {
    "net.minecraft.client.particle.RisingParticle",
    "net.minecraft.client.particle.FallingDustParticle",
    "net.minecraft.client.particle.DripParticle",
    "net.minecraft.client.particle.DripParticle$FallingParticle",
    "net.minecraft.client.particle.DripParticle$DripLandParticle",
    "net.minecraft.client.particle.BubbleColumnUpParticle",
    "net.minecraft.client.particle.PlayerCloudParticle",
    "net.minecraft.client.particle.FlyTowardsPositionParticle",
    "net.minecraft.client.particle.WaterCurrentDownParticle",
    "net.minecraft.client.particle.CritParticle",
    "net.minecraft.client.particle.DustPlumeParticle",
    "net.minecraft.client.particle.ExplodeParticle",
    "net.minecraft.client.particle.WakeParticle",
    "net.minecraft.client.particle.LavaParticle",
    "net.minecraft.client.particle.FlyStraightTowardsParticle",
    "net.minecraft.client.particle.PortalParticle",
    "net.minecraft.client.particle.WaterDropParticle",
    "net.minecraft.client.particle.ReversePortalParticle",
    "net.minecraft.client.particle.SnowflakeParticle",
    "net.minecraft.client.particle.SpellParticle",
    "net.minecraft.client.particle.SquidInkParticle",
    "net.minecraft.client.particle.SuspendedTownParticle",
    "net.minecraft.client.particle.BubbleParticle",
    "net.minecraft.client.particle.SuspendedParticle"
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
