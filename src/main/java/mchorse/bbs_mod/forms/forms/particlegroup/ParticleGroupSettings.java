package mchorse.bbs_mod.forms.forms.particlegroup;

import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;

/** What one emitter of a Particle group gives off, in the terms the emission shared with the Particle effects modifier works in. */
public final class ParticleGroupSettings
{
    private ParticleGroupSettings()
    {}

    /** The values of the emitter now, always with an area of its own: a group has no hitbox to take one from. */
    public static ParticleEffectsSettings of(ParticleEmitterEntry entry)
    {
        return new ParticleEffectsSettings(
            entry.particle.get(), entry.arguments.get(),
            entry.burst.get(), entry.count.get(), entry.frequency.get(), entry.chance.get(),
            true, entry.shape.get(), entry.radius.get(), entry.areaX.get(), entry.areaY.get(), entry.areaZ.get(),
            entry.offsetX.get(), entry.offsetY.get(), entry.offsetZ.get(),
            entry.velocityX.get(), entry.velocityY.get(), entry.velocityZ.get(), entry.scatter.get(), entry.seed.get());
    }

    /**
     * Whether the emitter gives particles off at this tick: it is on, its start has come, and a burst is only at its start.
     *
     * @param burstEvery for a burst that is shown again and again (the editor preview, which has nothing to start it twice), the ticks
     *                   between two; 0 for a burst that happens once
     */
    public static boolean runsAt(ParticleEmitterEntry entry, int tick, int burstEvery)
    {
        if (!entry.enabled.get() || tick < entry.start.get())
        {
            return false;
        }

        int age = tick - entry.start.get();

        return !entry.burst.get() || (burstEvery > 0 ? age % burstEvery == 0 : age == 0);
    }
}
