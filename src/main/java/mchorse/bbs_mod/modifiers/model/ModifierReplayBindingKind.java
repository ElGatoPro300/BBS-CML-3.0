package mchorse.bbs_mod.modifiers.model;

/**
 * Kind of a {@link ModifierReplayBinding} under channel-overlay scopes
 * ({@link ModifierScope#REPLAY} / {@link ModifierScope#CLIP}).
 */
public enum ModifierReplayBindingKind
{
    NUMERIC_TRACK("numeric_track"),
    POSE_TRACK("pose_track"),
    FORM_VALUE("form_value"),
    /** Camera-clip embed numeric track; requires {@link ModifierReplayBinding#clipId}. */
    CLIP_NUMERIC_TRACK("clip_numeric_track");

    public final String id;

    public static ModifierReplayBindingKind fromId(String id)
    {
        for (ModifierReplayBindingKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return NUMERIC_TRACK;
    }

    ModifierReplayBindingKind(String id)
    {
        this.id = id;
    }
}
