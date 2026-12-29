package mchorse.bbs_mod.cubic.ik;

/** How the bones of a chain go after their target. */
public enum IKMode
{
    /** The tip reaches the target. */
    CHAIN(""),
    /** One bone looks at the target ({@link LookSettings}). */
    LOOK("look"),
    /** The chain follows a curve through some points that ends in the target ({@link CurveChainSolver}). */
    CURVE("curve");

    public final String id;

    IKMode(String id)
    {
        this.id = id;
    }

    /** What is not known is a chain, as every bone was before there were modes. */
    public static IKMode of(String id)
    {
        for (IKMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return CHAIN;
    }
}
