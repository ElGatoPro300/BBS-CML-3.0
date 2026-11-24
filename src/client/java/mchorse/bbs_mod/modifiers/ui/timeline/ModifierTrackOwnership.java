package mchorse.bbs_mod.modifiers.ui.timeline;

/**
 * Where a timeline track's modifier instance lives.
 */
public enum ModifierTrackOwnership
{
    FORM,
    CONTEXT,
    /** Stored in a nested body-part form (read-only region, see {@link ModifierTrackRegion}). */
    NESTED
}
