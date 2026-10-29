package mchorse.bbs_mod.particles.emitter;

/**
 * A change of the colour of a particle that the form that owns the emitter asks for (the colour modifiers), applied to
 * {@code r, g, b, a} after the tint of the effect and before the quad is written. The emitter puts the colour of the particle
 * back afterwards, so the change never builds up from one frame to the next.
 */
public interface ParticleColorAdjust
{
    public void apply(Particle particle);
}
