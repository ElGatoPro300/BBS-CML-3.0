package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.forms.particlegroup.ValueParticleEmitters;

/**
 * A group of particle emitters that give vanilla particles off around the form, as many as the author makes. Each emitter has its own
 * tracks, so a group can be animated, and a take that records the particles of the world with no owner (the ones a command makes) writes
 * its emitters here. It draws nothing itself: the particles are made by the film that plays it and by the editor preview.
 */
public class ParticleGroupForm extends Form
{
    public final ValueParticleEmitters emitters = new ValueParticleEmitters("emitters");

    public ParticleGroupForm()
    {
        super();

        this.add(this.emitters);
    }
}
