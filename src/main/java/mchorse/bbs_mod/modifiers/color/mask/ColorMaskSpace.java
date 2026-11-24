package mchorse.bbs_mod.modifiers.color.mask;

/** What the position and the size of a mask volume are measured in. */
public enum ColorMaskSpace
{
    /** Fractions of the bounds of the form: 0 is the centre, a size of 1 covers the whole form. */
    FORM("form"),
    /** Blocks of the posed model-root space, as the saved color effects measure them. */
    MODEL("model"),
    /** Blocks of the world, fixed while the form moves; the position is absolute. */
    WORLD("world"),
    /** Blocks around the position of a replay of the film, which the volume follows; only a film knows where a replay is. */
    REPLAY("replay");

    public final String id;

    ColorMaskSpace(String id)
    {
        this.id = id;
    }

    /** @return the space with that id, or {@link #FORM} when it is unknown */
    public static ColorMaskSpace fromId(String id)
    {
        for (ColorMaskSpace space : values())
        {
            if (space.id.equals(id))
            {
                return space;
            }
        }

        return FORM;
    }
}
