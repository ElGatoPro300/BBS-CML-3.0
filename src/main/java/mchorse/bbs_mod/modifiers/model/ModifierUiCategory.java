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
    /** The constraints that turn or bend towards a target. */
    TRACKING(ModifierFamily.CONSTRAINT),
    /** The constraints that copy or limit a place, a turn or a size. The menu names it as {@link #TRANSFORM}, the one of the modifiers. */
    CONSTRAINT_TRANSFORM(ModifierFamily.CONSTRAINT),
    /** The constraints that depend on something else in the scene, like a path. */
    RELATIONSHIP(ModifierFamily.CONSTRAINT);

    /** The family whose menu has the category. */
    public final ModifierFamily family;

    private ModifierUiCategory()
    {
        this(ModifierFamily.MODIFIER);
    }

    private ModifierUiCategory(ModifierFamily family)
    {
        this.family = family;
    }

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

        return this == OVERLAY ? kind.hostsOverlays() : this.family.availableIn(kind);
    }
}
