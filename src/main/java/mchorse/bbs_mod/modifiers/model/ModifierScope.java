package mchorse.bbs_mod.modifiers.model;

/**
 * What a modifier instance targets.
 *
 * <ul>
 *   <li>{@link #FORM} / {@link #LIMB} — transform masks (and limb bone/body-part
 *       selection). Nested body parts stay under {@link #LIMB}.</li>
 *   <li>{@link #REPLAY} — ordered channel/value bindings (film/state UI label
 *       “Replay”, form editor label “Properties”). Persisted id is always
 *       {@code replay}; display name is a context adapter on the client.</li>
 *   <li>{@link #CLIP} — film Clip-modifiers workspace: channel overlays on
 *       camera clips with embed views. Persisted id {@code clip}. Shares the
 *       Replay overlay helper; not shown on the Form/Limb/Replay scope button.</li>
 * </ul>
 *
 * <p>World-root replay actor pose is not a FORM/LIMB target; pose <em>tracks</em>
 * are selected under {@link #REPLAY} bindings.</p>
 */
public enum ModifierScope
{
    FORM("form"),
    LIMB("limb"),
    REPLAY("replay"),
    CLIP("clip");

    public final String id;

    /**
     * Resolves a persisted scope id.
     * <ul>
     *   <li>Legacy {@code body_part} → {@link #LIMB}</li>
     *   <li>Alias {@code properties} → {@link #REPLAY} (form-facing name)</li>
     *   <li>Unknown → {@link #FORM}</li>
     * </ul>
     */
    public static ModifierScope fromId(String id)
    {
        if ("body_part".equals(id))
        {
            return LIMB;
        }

        if ("properties".equals(id))
        {
            return REPLAY;
        }

        for (ModifierScope scope : values())
        {
            if (scope.id.equals(id))
            {
                return scope;
            }
        }

        return FORM;
    }

    public boolean isReplayProperties()
    {
        return this == REPLAY;
    }

    /**
     * Channel/value overlay scopes (Replay/Properties and Clip workspace).
     * Form/Limb transform MTI is excluded.
     */
    public boolean isChannelOverlay()
    {
        return this == REPLAY || this == CLIP;
    }

    ModifierScope(String id)
    {
        this.id = id;
    }
}
