package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleRenderer;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.SubmittableBatch;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory, IsolatedParticleHost
{
    @Shadow @Final private static List<ParticleTextureSheet> PARTICLE_TEXTURE_SHEETS;
    @Unique private VanillaParticleScope bbs$particleScope;
    @Unique private int bbs$filmDepth;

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

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"))
    private void bbs$markOfFilm(Particle particle, CallbackInfo info)
    {
        if (this.bbs$isInFilm())
        {
            ((ManagedVanillaParticle) particle).bbs$setOfFilm();
        }
    }

    @Invoker("createParticleRenderer")
    public abstract ParticleRenderer<?> bbs$newPovParticleGroup(ParticleTextureSheet type);

    @Inject(method = "addToBatch", at = @At("TAIL"))
    private void bbs$appendPovParticles(SubmittableBatch target, Frustum frustum, Camera camera, float delta, CallbackInfo info)
    {
        if (VanillaParticleScope.active() || BBSRendering.isIrisShadowPass() || BBSModClient.getFilms() == null)
        {
            return;
        }

        List<Particle> particles = new ArrayList<>();
        BBSModClient.getFilms().collectPovParticles(particles, delta);
        if (particles.isEmpty())
        {
            return;
        }

        Map<ParticleTextureSheet, ParticleRenderer<?>> groups = new HashMap<>();
        for (Particle particle : particles)
        {
            if (particle.isAlive())
            {
                groups.computeIfAbsent(particle.textureSheet(), this::bbs$newPovParticleGroup).add(particle);
            }
        }

        /* Each batch owns its submitted state until the engine finishes drawing the view. */
        for (ParticleTextureSheet type : PARTICLE_TEXTURE_SHEETS)
        {
            ParticleRenderer<?> group = groups.get(type);
            if (group != null && !group.isEmpty())
            {
                target.add(group.render(frustum, camera, delta));
            }
        }
    }

    @Invoker("createParticle")
    public abstract Particle bbs$createParticle(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz);
}
