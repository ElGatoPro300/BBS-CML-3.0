package mchorse.bbs_mod.modifiers.model;

/**
 * Grouping in the Add modifier menu; independent from the pipeline category.
 */
public enum ModifierUiCategory
{
    TRANSFORM,
    DEFORM,
    APPEARANCE,
    TIMING,
    GENERATE,
    SHADERS,
    /** Additive layers that live in the stack of a film replay or of an animation state. */
    OVERLAY;

    /**
     * Whether the Add menu of a stack of this kind shows the category at all (an empty one keeps its tab with a hint, but a
     * category that cannot exist in the stack is not shown).
     */
    public boolean availableIn(ModifierStackKind kind)
    {
        return kind == null || this != OVERLAY || kind.hostsOverlays();
    }
}
