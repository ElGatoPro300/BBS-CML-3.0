package mchorse.bbs_mod.modifiers.outlinegeometry;

/**
 * How an Outline (Geometry) is colored. Stored by id, so a saved modifier keeps its mode when the list changes. Zero-UI.
 */
public enum OutlineGeometryColorMode
{
    /** One color (with alpha) for the whole outline. */
    SOLID("solid"),
    /** One color for each of the six sides of the cubes. */
    FACES("faces"),
    /** An animated rainbow, with the alpha of the main color. */
    RAINBOW("rainbow");

    public final String id;

    private OutlineGeometryColorMode(String id)
    {
        this.id = id;
    }

    /** @return the mode with that id, or {@link #SOLID} for a missing or unknown one */
    public static OutlineGeometryColorMode byId(String id)
    {
        for (OutlineGeometryColorMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return SOLID;
    }
}
