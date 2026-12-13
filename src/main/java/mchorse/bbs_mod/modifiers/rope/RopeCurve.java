package mchorse.bbs_mod.modifiers.rope;

/**
 * The shape a rope takes between its two ends. {@link #LEASH} and {@link #FISHING} are the
 * curves of the game (the lead and the fishing line); both hang only when the ends are at
 * different heights. The ordinal is what the keyed parameter stores.
 */
public enum RopeCurve
{
    LEASH(24), FISHING(16), STRAIGHT(24);

    /** How many pieces the game draws the curve with. */
    public final int segments;

    RopeCurve(int segments)
    {
        this.segments = segments;
    }

    public static RopeCurve at(float value)
    {
        return values()[Math.max(0, Math.min(values().length - 1, Math.round(value)))];
    }
}
