package mchorse.bbs_mod.modifiers;

/**
 * Shared ids and the WIP feature-gate default for the modifiers subsystem.
 * Phase 2b wires {@code BBSSettings} + UIKeys to these names; until then the
 * gate is off and no UI reads it.
 */
public final class ModifiersConstants
{
    /** Value / NBT id for the form-owned {@link mchorse.bbs_mod.modifiers.model.ModifierStack}. */
    public static final String STACK_ID = "modifiers";

    /** Settings category id reserved for the feature gate (2b). */
    public static final String SETTINGS_CATEGORY = "modifiers";

    /** Boolean option id under {@link #SETTINGS_CATEGORY}. */
    public static final String SETTINGS_ENABLED_KEY = "enabled";

    /**
     * Default for the unfinished feature gate. Keep false until form/film UI
     * (2b+) is ready to show; flipping it alone must not change runtime yet.
     */
    public static final boolean FEATURE_ENABLED_DEFAULT = false;

    private ModifiersConstants()
    {}
}
