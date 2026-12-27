package mchorse.bbs_mod.modifiers.motionlines;

/** Where the colour of the lines comes from. */
public enum MotionLinesColor
{
    /** The two of the modifier (default). */
    OWN("own"),
    /** The same, multiplied by the average of what each line leaves from: a limb, an armor, an item, a block. */
    TEXTURE("texture");

    public final String id;

    /** @return the option with that id, or {@link #OWN} when it is unknown */
    public static MotionLinesColor fromId(String id)
    {
        for (MotionLinesColor color : values())
        {
            if (color.id.equals(id))
            {
                return color;
            }
        }

        return OWN;
    }

    MotionLinesColor(String id)
    {
        this.id = id;
    }
}
