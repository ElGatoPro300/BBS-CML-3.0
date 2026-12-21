package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that gives particles off around a form. The walk gives it, in stack order, the particle table of the form being
 * drawn (see {@code ParticleEffectsTable}). Zero-UI.
 */
public interface IParticleEffectsModifier
{
    /** Writes the emitter of this modifier onto the table of the target. */
    void contributeParticleEffects(ParticleEffectsTarget target, ModifierEnv env);
}
