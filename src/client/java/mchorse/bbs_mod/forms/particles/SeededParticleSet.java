package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.particles.emission.ParticleBudget;
import mchorse.bbs_mod.particles.emission.ParticleEmission;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.particle.ParticleEffect;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The particles of one emitter, made, moved and kept apart from the world's. Each one is made and moved from a seed,
 * so the same tick shows the same particles whenever it is reached: in a film a jump makes them again from the ticks
 * before it (see {@link ParticleTimeline}). The owner drives the ticks and draws {@link #getParticles()} through
 * {@link IsolatedParticleHost}.
 */
public final class SeededParticleSet
{
    private static final Logger LOGGER = LoggerFactory.getLogger(SeededParticleSet.class);

    private final List<Particle> particles = new ArrayList<>();
    private final List<Particle> view = Collections.unmodifiableList(this.particles);
    private final Map<Particle, Long> seeds = new IdentityHashMap<>();
    private final ParticleBudget budget;
    private int tick = ParticleTimeline.NONE;

    /** What the owner does at each tick, once the particles of the set have moved: it gives the new ones off. */
    @FunctionalInterface
    public interface Stepper
    {
        void step(SeededParticleSet set, int tick);
    }

    public SeededParticleSet(ParticleBudget budget)
    {
        this.budget = budget;
    }

    public List<Particle> getParticles()
    {
        return this.view;
    }

    /** @return whether the particles are at the tick already, so nothing is made at the next call for it */
    public boolean isAt(int tick)
    {
        return this.tick == Math.max(0, tick);
    }

    /**
     * Brings the particles to a tick, making the ticks that {@link ParticleTimeline#plan} asks for.
     *
     * @param history how many ticks before the target are made again after a jump
     */
    public void advance(ParticleTimeline.Mode mode, int target, int history, Stepper stepper)
    {
        ParticleTimeline.Plan plan = ParticleTimeline.plan(mode, this.tick, target, history);

        if (plan.isEmpty())
        {
            return;
        }

        if (plan.reset())
        {
            this.clear();
        }

        for (int tick = plan.first(); tick <= plan.last(); tick++)
        {
            this.move(tick);
            stepper.step(this, tick);
        }

        this.tick = Math.max(0, target);
    }

    /** Makes one particle of an emission, relative to the origin; a particle the budget refuses is counted. @return it, or {@code null} when none was made */
    public Particle spawn(ParticleEffect effect, ParticleEmission.Spawn spawn, double x, double y, double z)
    {
        if (!this.budget.allows(this.particles.size()))
        {
            if (this.budget.takeWarning())
            {
                LOGGER.warn("A particle set is full ({} particles): the next ones are not made", this.budget.getLimit());
            }

            return null;
        }

        VanillaParticleFactory factory = (VanillaParticleFactory) MinecraftClient.getInstance().particleManager;
        Particle particle;

        try (VanillaParticleScope scope = VanillaParticleScope.seeded(spawn.seed()))
        {
            particle = factory.bbs$createParticle(effect, x + spawn.x(), y + spawn.y(), z + spawn.z(), spawn.vx(), spawn.vy(), spawn.vz());
        }

        if (particle != null)
        {
            /* What the game gave it is its colour before any effect of ours */
            ((ManagedVanillaParticle) particle).bbs$saveColor();
            this.particles.add(particle);
            this.seeds.put(particle, spawn.seed());
        }

        return particle;
    }

    public void clear()
    {
        this.particles.forEach(Particle::markDead);
        this.particles.clear();
        this.seeds.clear();
        this.tick = ParticleTimeline.NONE;
        this.budget.reset();
    }

    private void move(int tick)
    {
        for (Particle particle : this.particles)
        {
            ManagedVanillaParticle managed = (ManagedVanillaParticle) particle;

            /* The colour an effect gave it is put away while the game moves it: the game may change its own (a fade) */
            managed.bbs$restoreColor();

            try (VanillaParticleScope scope = VanillaParticleScope.seeded(ParticleSeeds.tick(this.seeds.get(particle), tick)))
            {
                particle.tick();
            }

            managed.bbs$saveColor();
        }

        this.particles.removeIf((particle) ->
        {
            if (particle.isAlive())
            {
                return false;
            }

            this.seeds.remove(particle);

            return true;
        });
    }
}
