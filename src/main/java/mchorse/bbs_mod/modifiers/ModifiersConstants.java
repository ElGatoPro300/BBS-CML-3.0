package mchorse.bbs_mod.modifiers;

/**
 * Shared ids and the WIP feature-gate defaults for the modifiers subsystem.
 * {@link mchorse.bbs_mod.BBSSettings#modifiersEnabled} and UIKeys are wired in
 * phase 2b; panels must still call {@link ModifiersFeatures#isEnabled()}.
 */
public final class ModifiersConstants
{
    /** Value / NBT id for the form-owned {@link mchorse.bbs_mod.modifiers.model.ModifierStack}. */
    public static final String STACK_ID = "modifiers";

    /**
     * Value / NBT id for film/state-only modifier stacks
     * ({@code Replay.contextModifiers} / {@code AnimationState.contextModifiers}).
     */
    public static final String CONTEXT_STACK_ID = "context_modifiers";

    /** Settings category id for {@code bbs.config.modifiers.*}. */
    public static final String SETTINGS_CATEGORY = "modifiers";

    /** Boolean option id under {@link #SETTINGS_CATEGORY}. */
    public static final String SETTINGS_ENABLED_KEY = "enabled";

    /**
     * When true, expanded multi-track timeline also shows inspector-only
     * companion channels (scope / mask / targets). Default off.
     */
    public static final String SETTINGS_SHOW_COMPANION_TRACKS_KEY = "show_companion_tracks";

    /**
     * Default for the unfinished feature gate. Keep false until form/film UI
     * is ready to show; flipping the setting alone must not expose unfinished
     * panels until those panels check {@link ModifiersFeatures#isEnabled()}.
     */
    public static final boolean FEATURE_ENABLED_DEFAULT = false;

    private ModifiersConstants()
    {}
}
