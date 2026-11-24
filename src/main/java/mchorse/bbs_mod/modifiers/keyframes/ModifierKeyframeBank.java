package mchorse.bbs_mod.modifiers.keyframes;

/**
 * Isolated keyframe banks for compact vs expanded modifier timeline modes
 * (approach B / P1). Playback and edits use only the active bank.
 */
public enum ModifierKeyframeBank
{
    COMPACT("compact"),
    EXPANDED("expanded");

    public final String pathSegment;

    private ModifierKeyframeBank(String pathSegment)
    {
        this.pathSegment = pathSegment;
    }

    public static ModifierKeyframeBank fromPathSegment(String segment)
    {
        if (EXPANDED.pathSegment.equals(segment))
        {
            return EXPANDED;
        }

        return COMPACT;
    }

    public static boolean isBankSegment(String segment)
    {
        return COMPACT.pathSegment.equals(segment) || EXPANDED.pathSegment.equals(segment);
    }
}
