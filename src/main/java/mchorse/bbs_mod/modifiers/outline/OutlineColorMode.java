package mchorse.bbs_mod.modifiers.outline;

/**
 * How an Outline (Visual) takes its color apart from the rainbow: one color, or the custom gradient. Stored by id, so a saved modifier
 * keeps its mode when the list changes. The rainbow is not a mode here: it stays the keyed {@code rainbow} switch it always was, and the
 * panel offers the three as one selector. Zero-UI.
 */
public enum OutlineColorMode
{
    /** One color (with alpha), or the rainbow when its switch is on. */
    SOLID("solid"),
    /** Up to sixteen colors laid along a direction of the screen. */
    GRADIENT("gradient");

    public final String id;

    private OutlineColorMode(String id)
    {
        this.id = id;
    }

    /** @return the mode with that id, or {@link #SOLID} for a missing or unknown one */
    public static OutlineColorMode byId(String id)
    {
        for (OutlineColorMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return SOLID;
    }
}
