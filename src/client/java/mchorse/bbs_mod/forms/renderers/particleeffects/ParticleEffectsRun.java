package mchorse.bbs_mod.forms.renderers.particleeffects;

import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.particles.emission.ParticleBudget;

/** What one emitter of a form keeps between frames: its particles and what colours them. */
public final class ParticleEffectsRun
{
    public final SeededParticleSet set = new SeededParticleSet(new ParticleBudget(ParticleBudget.DEFAULT_LIMIT));
    public final ParticleEffectsColoring coloring = new ParticleEffectsColoring();

    public void clear()
    {
        this.set.clear();
        this.coloring.clear();
    }
}
