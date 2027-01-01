package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory, IsolatedParticleHost
{
    @Shadow @Final @Mutable private Map<ParticleTextureSheet, Queue<Particle>> particles;
    @Unique private VanillaParticleScope bbs$particleScope;
    @Unique private int bbs$filmDepth;

    @Shadow
    public abstract void renderParticles(MatrixStack matrices, VertexConsumerProvider.Immediate consumers, LightmapTextureManager lightmap, Camera camera, float transition);

    @Override
    public VanillaParticleScope bbs$getParticleScope()
    {
        return this.bbs$particleScope;
    }

    @Override
    public void bbs$setParticleScope(VanillaParticleScope scope)
    {
        this.bbs$particleScope = scope;
    }

    @Override
    public boolean bbs$isInFilm()
    {
        return this.bbs$filmDepth > 0;
    }

    @Override
    public void bbs$moveFilmDepth(int change)
    {
        this.bbs$filmDepth += change;
    }

    @Override
    public void bbs$renderIsolated(List<Particle> particles, LightmapTextureManager lightmap, Camera camera, float transition, boolean translucent)
    {
        Map<ParticleTextureSheet, Queue<Particle>> saved = this.particles;
        Map<ParticleTextureSheet, Queue<Particle>> isolated = new IdentityHashMap<>();
        for (Particle particle : particles)
        {
            if (particle.isAlive())
            {
                isolated.computeIfAbsent(particle.getType(), type -> new ArrayDeque<>()).add(particle);
            }
        }
        try (RenderPassState state = new RenderPassState(); VanillaParticleScope scope = VanillaParticleScope.isolated(translucent))
        {
            this.particles = isolated;
            try
            {
                this.renderParticles(new MatrixStack(), MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers(),
                    lightmap, camera, transition);
            }
            finally
            {
                this.particles = saved;
            }
        }
    }

    @WrapOperation(method = "renderParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleTextureSheet;begin(Lnet/minecraft/client/render/BufferBuilder;Lnet/minecraft/client/texture/TextureManager;)V"))
    private void bbs$isolatedOpacity(ParticleTextureSheet sheet, BufferBuilder builder, TextureManager textures, Operation<Void> original)
    {
        original.call(sheet, builder, textures);
        if (VanillaParticleScope.translucent())
        {
            VanillaParticleScope.applyTransparency();
        }
    }

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"))
    private void bbs$markOfFilm(Particle particle, CallbackInfo info)
    {
        if (this.bbs$isInFilm())
        {
            ((ManagedVanillaParticle) particle).bbs$setOfFilm();
        }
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

            /* What it makes is also of the film */
            try (FilmParticleScope scope = FilmParticleScope.of((ManagedVanillaParticle) particle))
            {
                original.call(particle);
            }

            if (emitter != null)
            {
                ((ManagedVanillaParticle) particle).bbs$saveColor();
                emitter.applyColor(particle);
            }
        }
    }

    @WrapOperation(method = "renderParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;buildGeometry(Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/Camera;F)V"))
    private void bbs$renderOwned(Particle particle, VertexConsumer vertices, Camera camera, float transition, Operation<Void> original)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();
        /* The isolated ones are drawn by their form, which is already hidden when it has to be */
        MatteWorld world = VanillaParticleScope.active() ? null : MatteWorld.current();

        if (world != null && world.hides((ManagedVanillaParticle) particle))
        {
            return;
        }

        if (emitter != null && VanillaParticleScope.active())
        {
            try (VanillaParticleScope scope = VanillaParticleScope.seeded(emitter.renderSeed(particle)))
            {
                original.call(particle, vertices, camera, emitter.getTransition(transition));
            }
        }
        else
        {
            original.call(particle, vertices, camera, emitter == null ? transition : emitter.getTransition(transition));
        }
    }
}
