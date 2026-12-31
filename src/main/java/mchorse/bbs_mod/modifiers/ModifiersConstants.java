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

    /** Id of the folders next to {@link #STACK_ID} (the form side). */
    public static final String FOLDERS_ID = "modifier_folders";

    /** Id of the folders next to {@link #CONTEXT_STACK_ID} (the film side). */
    public static final String CONTEXT_FOLDERS_ID = "context_modifier_folders";

    /**
     * Value / NBT id for film-owned Clip-modifiers workspace stack
     * ({@link mchorse.bbs_mod.film.Film#clipModifiers}). Not on Replay.
     */
    public static final String CLIP_STACK_ID = "clip_modifiers";

    /** Value / NBT id for {@link mchorse.bbs_mod.film.Film#clipModifierKeyframes}. */
    public static final String CLIP_KEYFRAMES_ID = "clip_modifier_keyframes";

    /** Settings category id for {@code bbs.config.modifiers.*}. */
    public static final String SETTINGS_CATEGORY = "modifiers";

    /** Boolean option id under {@link #SETTINGS_CATEGORY}. */
    public static final String SETTINGS_ENABLED_KEY = "enabled";

    /** The switch of the constraints, apart from the one of the modifiers. */
    public static final String SETTINGS_CONSTRAINTS_ENABLED_KEY = "constraints_enabled";

    /**
     * When true, expanded multi-track timeline also shows inspector-only
     * companion channels (scope / mask / targets / replay bindings). Default off.
     */
    public static final String SETTINGS_SHOW_COMPANION_TRACKS_KEY = "show_companion_tracks";

    /**
     * When true (default), Masks / Limbs / Bindings companion subgroups
     * auto-fold when the parent scope button changes. When false, fold state
     * stays under manual control.
     */
    public static final String SETTINGS_AUTO_FOLD_COMPANION_GROUPS_KEY = "auto_fold_companion_groups";

    /**
     * When true (default), the form tree of the Limbs scope selector draws a
     * thumbnail of each form, like the form editor tree.
     */
    public static final String SETTINGS_SHOW_FORM_TREE_THUMBNAILS_KEY = "show_form_tree_thumbnails";

    /**
     * When true (default), the "All" view of the Add modifier menu shows only the icon
     * and the first two letters of each modifier, and every category tab keeps that
     * menu width.
     */
    public static final String SETTINGS_COMPACT_PICKER_KEY = "compact_picker";

    /** Fold-key suffix for the Masks companion subgroup ({@code instanceId/masks}). */
    public static final String TRACK_FOLD_MASKS = "masks";

    /** Fold-key suffix for the Limbs companion subgroup ({@code instanceId/limbs}). */
    public static final String TRACK_FOLD_LIMBS = "limbs";

    /** Fold-key suffix for Replay/Properties binding weight companions. */
    public static final String TRACK_FOLD_BINDINGS = "bindings";

    /**
     * Fold-key suffix for the Shake Phase subgroup (always built; not gated by
     * {@link #SETTINGS_SHOW_COMPANION_TRACKS_KEY}).
     */
    public static final String TRACK_FOLD_PHASE = "phase";

    /**
     * Default of the feature gate: on for new users (the form / film panels check
     * {@link ModifiersFeatures#isEnabled()}, and a user can still turn it off).
     */
    public static final boolean FEATURE_ENABLED_DEFAULT = true;

    public static String modifierTrackFoldKey(String instanceId)
    {
        return instanceId == null ? "" : instanceId;
    }

    public static String modifierSubgroupFoldKey(String instanceId, String subgroup)
    {
        if (instanceId == null || instanceId.isEmpty() || subgroup == null || subgroup.isEmpty())
        {
            return "";
        }

        return instanceId + "/" + subgroup;
    }

    /** Fold key of the timeline group of a nested body-part form ({@code region/<chain>}). */
    /** Fold key of a folder of the modifiers timeline: the body-part chain it is in ({@code ""} for the root) and its name. */
    public static String modifierFolderFoldKey(String prefix, String name)
    {
        return "folder/" + (prefix == null ? "" : prefix) + "/" + name;
    }

    public static String modifierRegionFoldKey(String prefix)
    {
        return prefix == null || prefix.isEmpty() ? "" : "region/" + prefix;
    }

    private ModifiersConstants()
    {}
}
