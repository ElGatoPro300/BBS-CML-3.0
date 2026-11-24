package mchorse.bbs_mod.modifiers.color.mask;

/** How a mask combines with the weight accumulated by the masks before it. */
public enum ColorMaskOp
{
    UNION("union"),
    INTERSECT("intersect"),
    SUBTRACT("subtract");

    public final String id;

    ColorMaskOp(String id)
    {
        this.id = id;
    }

    /** @return the operation with that id, or {@link #UNION} when it is unknown */
    public static ColorMaskOp fromId(String id)
    {
        for (ColorMaskOp op : values())
        {
            if (op.id.equals(id))
            {
                return op;
            }
        }

        return UNION;
    }

    /** @param accumulated the weight so far; @param weight the weight of the mask being added */
    public float combine(float accumulated, float weight)
    {
        switch (this)
        {
            case INTERSECT:
                return Math.min(accumulated, weight);
            case SUBTRACT:
                return accumulated * (1F - weight);
            default:
                return Math.max(accumulated, weight);
        }
    }
}
