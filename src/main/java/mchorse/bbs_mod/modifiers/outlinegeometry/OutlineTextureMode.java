package mchorse.bbs_mod.modifiers.outlinegeometry;

/**
 * How the texture of an Outline (Geometry) and its color are combined. Stored by id, so a saved modifier keeps its mode when
 * the list changes. Zero-UI.
 */
public enum OutlineTextureMode
{
    /** The color only: no texture is read (the look the outline had before it could be textured). */
    REPLACE("replace", true),
    /** The texture times the color. */
    MULTIPLY("multiply", true),
    /** The texture only; the color gives its opacity. */
    TEXTURE("texture", true),
    /** The color added to the texture. */
    ADD("add", false),
    /** The color and the texture screened: the lighter of the two wins softly. */
    SCREEN("screen", false),
    /** A blend between the color and the texture, by the mix amount. */
    MIX("mix", false);

    public final String id;
    /** Whether a vanilla program (a shader pack) can do it; the others fall back to {@link #MULTIPLY} there. */
    public final boolean packSupported;

    private OutlineTextureMode(String id, boolean packSupported)
    {
        this.id = id;
        this.packSupported = packSupported;
    }

    /** @return the mode with that id, or {@link #REPLACE} for a missing or unknown one */
    public static OutlineTextureMode byId(String id)
    {
        for (OutlineTextureMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return REPLACE;
    }
}
