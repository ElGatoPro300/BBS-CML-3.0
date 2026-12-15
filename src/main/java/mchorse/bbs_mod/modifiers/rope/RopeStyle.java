package mchorse.bbs_mod.modifiers.rope;

/** How a rope is drawn: a ribbon with a thickness and two alternating colors (the lead), or a thin line (the fishing line). */
public enum RopeStyle
{
    RIBBON, THREAD;

    public static RopeStyle at(float value)
    {
        return Math.round(value) == THREAD.ordinal() ? THREAD : RIBBON;
    }
}
