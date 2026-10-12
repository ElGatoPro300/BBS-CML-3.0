package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory
{
    @WrapOperation(method = "renderParticles(Lnet/minecraft/client/render/Camera;FLnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/particle/ParticleTextureSheet;Ljava/util/Queue;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;render(Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/Camera;F)V"))
    private static void bbs$renderOwned(Particle particle, VertexConsumer vertices, Camera camera, float transition, Operation<Void> original)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        original.call(particle, vertices, camera, emitter == null ? transition : emitter.getTransition(transition));
    }

    @WrapOperation(method = "renderCustomParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;renderCustom(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/render/Camera;F)V"))
    private static void bbs$renderCustomOwned(Particle particle, MatrixStack matrices, VertexConsumerProvider consumers, Camera camera, float transition, Operation<Void> original)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        original.call(particle, matrices, consumers, camera, emitter == null ? transition : emitter.getTransition(transition));
    }

    @Invoker("createParticle")
    public abstract Particle bbs$createParticle(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz);

    @WrapOperation(method = "tickParticle", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;tick()V"))
    private void bbs$tickOwned(Particle particle, Operation<Void> original)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        if (emitter == null || emitter.shouldTick(particle))
        {
            if (emitter != null)
            {
                ((ManagedVanillaParticle) particle).bbs$restoreColor();
            }

            original.call(particle);

            if (emitter != null)
            {
                ((ManagedVanillaParticle) particle).bbs$saveColor();
                emitter.applyColor(particle);
            }
        }
    }
}
