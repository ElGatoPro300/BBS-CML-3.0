package mchorse.bbs_mod.modifiers.effects;

/**
 * Capability of a modifier that changes how one copy of a generator (a Trail)
 * is drawn. It runs, in stack order, for every copy, after the generator has
 * produced the state of the copy, and writes only its own contribution: the
 * state composes contributions by fixed rules, so a modifier never looks at
 * the others.
 */
public interface ICopyModifier
{
    void applyToCopy(InstanceDrawState state, ModifierEnv env);
}
