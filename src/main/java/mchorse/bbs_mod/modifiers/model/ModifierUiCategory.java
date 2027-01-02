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
    OVERLAY,
    /** What ties a form or a bone to something else: a family of its own, with its own tab and its own menu ({@link ModifierFamily}). */
    CONSTRAINT;

    /**
     * Whether the Add menu of a stack of this kind shows the category at all (an empty one keeps its tab with a hint, but a
     * category that cannot exist in the stack is not shown).
     */
    public boolean availableIn(ModifierStackKind kind)
    {
        if (kind == null)
        {
            return true;
        }

        return switch (this)
        {
            case OVERLAY -> kind.hostsOverlays();
            case CONSTRAINT -> kind != ModifierStackKind.CLIP;
            default -> true;
        };
    }
}
