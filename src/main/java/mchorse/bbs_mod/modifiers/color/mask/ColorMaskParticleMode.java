package mchorse.bbs_mod.modifiers.color.mask;

/**
 * How a mask is read on a particle form: at the centre of each particle, which then takes the effect whole, or inside each particle,
 * as a gradient across its sprite (a shader). Forms other than particle forms ignore it.
 */
public enum ColorMaskParticleMode
{
    CENTRE("centre"),
    VERTEX("vertex");

    public final String id;

    ColorMaskParticleMode(String id)
    {
        this.id = id;
    }

    /** @return the mode with that id, or {@link #CENTRE} when it is unknown */
    public static ColorMaskParticleMode fromId(String id)
    {
        for (ColorMaskParticleMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return CENTRE;
    }
}
