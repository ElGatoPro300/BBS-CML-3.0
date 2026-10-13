package mchorse.bbs_mod.modifiers.model;

/**
 * Kind of a {@link ModifierReplayBinding} under scope {@link ModifierScope#REPLAY}.
 */
public enum ModifierReplayBindingKind
{
    NUMERIC_TRACK("numeric_track"),
    POSE_TRACK("pose_track"),
    FORM_VALUE("form_value");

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
