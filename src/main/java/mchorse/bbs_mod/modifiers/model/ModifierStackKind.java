package mchorse.bbs_mod.modifiers.model;

/**
 * Who owns a {@link ModifierStack}. The stack ids are shared (a film replay and an animation state both use the context
 * id), so the owner is told apart here; a modifier type declares which kinds it can live in with
 * {@link mchorse.bbs_mod.modifiers.registry.IModifierType#supportsStack(ModifierStackKind)}.
 */
public enum ModifierStackKind
{
    /** The stack of a form ({@code Form#modifiers}). */
    FORM,
    /** The context stack of a film replay. */
    REPLAY,
    /** The context stack of an animation state. */
    STATE,
    /** The clip modifiers of a film. */
    CLIP
}
