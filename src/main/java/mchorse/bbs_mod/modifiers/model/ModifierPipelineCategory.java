package mchorse.bbs_mod.modifiers.model;

/**
 * Describes what a modifier writes, not a separate evaluation phase: every
 * category still runs in stack order.
 */
public enum ModifierPipelineCategory
{
    /** Writes numeric deltas into the modifier context. */
    DATA,

    /** Configures render modifier state consumed by client adapters. */
    RENDER,

    /** Reserved for integrations that fit neither DATA nor RENDER. */
    EXTRA
}
