package mchorse.bbs_mod.modifiers.constraint;

/** How thick the bones of a chain are that are stretched over a path. */
public enum SplineThickness
{
    /** As they were. */
    SAME("same"),
    /** What they grow in length they lose across, so they take the same room. */
    VOLUME("volume"),
    /** As many times thinner as they are longer. */
    INVERSE("inverse");

    public final String id;

    SplineThickness(String id)
    {
        this.id = id;
    }

    public static SplineThickness of(String id)
    {
        for (SplineThickness thickness : values())
        {
            if (thickness.id.equals(id))
            {
                return thickness;
            }
        }

        return SAME;
    }

    /** @param stretch how many times longer a bone is */
    public float get(float stretch)
    {
        if (this == SAME || !(stretch > 0F))
        {
            return 1F;
        }

        return this == VOLUME ? 1F / (float) Math.sqrt(stretch) : 1F / stretch;
    }
}
