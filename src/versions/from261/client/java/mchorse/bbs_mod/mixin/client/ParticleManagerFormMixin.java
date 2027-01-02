package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.particles.IsolatedParticleHost;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.core.particles.ParticleOptions;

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

@Mixin(ParticleEngine.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory, IsolatedParticleHost
{
    /** How many particles of the films are drawn in one frame at most. */
    @Unique
    private static final int BBS_MAX_FILM_PARTICLES = 8192;

    @Shadow @Final private static List<ParticleRenderType> RENDER_ORDER;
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

    @Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"))
    private void bbs$markOfFilm(Particle particle, CallbackInfo info)
    {
        if (this.bbs$isInFilm())
        {
            ((ManagedVanillaParticle) particle).bbs$setOfFilm();
        }
    }

    @Invoker("createParticleGroup")
    public abstract ParticleGroup<?> bbs$newPovParticleGroup(ParticleRenderType type);

    @Inject(method = "extract", at = @At("TAIL"))
    private void bbs$appendPovParticles(ParticlesRenderState target, Frustum frustum, Camera camera, float delta, CallbackInfo info)
    {
        if (VanillaParticleScope.active() || BBSRendering.isIrisShadowPass() || BBSModClient.getFilms() == null)
        {
            return;
        }

        List<Particle> particles = new ArrayList<>();
        List<Particle> povParticles = new ArrayList<>();

        BBSModClient.getFilms().renderPovParticles((more, transition, pov) ->
        {
            int room = BBS_MAX_FILM_PARTICLES - particles.size() - povParticles.size();

            (pov ? povParticles : particles).addAll(more.subList(0, Math.min(more.size(), Math.max(0, room))));
        }, delta);

        this.bbs$appendFilmParticles(target, particles, frustum, camera, delta);

        /* The ones of the pov clips show their opacity */
        try (VanillaParticleScope scope = VanillaParticleScope.isolated(true))
        {
            this.bbs$appendFilmParticles(target, povParticles, frustum, camera, delta);
        }
    }

    @Unique
    private void bbs$appendFilmParticles(ParticlesRenderState target, List<Particle> particles, Frustum frustum, Camera camera, float delta)
    {
        if (particles.isEmpty())
        {
            return;
        }

        Map<ParticleRenderType, ParticleGroup<?>> groups = new HashMap<>();
        for (Particle particle : particles)
        {
            if (particle.isAlive())
            {
                groups.computeIfAbsent(particle.getGroup(), this::bbs$newPovParticleGroup).add(particle);
            }
        }

        /* Each batch owns its submitted state until the engine finishes drawing the view. */
        for (ParticleRenderType type : RENDER_ORDER)
        {
            ParticleGroup<?> group = groups.get(type);
            if (group != null && !group.isEmpty())
            {
                target.add(group.extractRenderState(frustum, camera, delta));
            }
        }
    }

    @Invoker("makeParticle")
    public abstract Particle bbs$createParticle(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz);
}
