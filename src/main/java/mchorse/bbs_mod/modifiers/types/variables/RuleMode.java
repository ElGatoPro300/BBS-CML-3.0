package mchorse.bbs_mod.modifiers.types.variables;

/**
 * How a rule decides whether it applies to an instance and which value it
 * writes. The mode button of a rule cycles through these (in this order).
 */
public enum RuleMode
{
    /** Instances index = offset, offset + n, offset + 2n, ... */
    EVERY_N("every_n"),
    /** Even or odd indices. */
    EVEN_ODD("even_odd"),
    /** Indices from..to (inclusive). */
    RANGE("range"),
    /** Always applies; the value follows a curve over {@code var.t}. */
    CURVE("curve"),
    /** Always applies; the value is the pattern entry for {@code index mod size}. */
    PATTERN("pattern"),
    /** Always applies; deterministic random value between min and max. */
    RANDOM("random"),
    /** Free expressions for the condition and the value. */
    EXPRESSION("expression");

    public final String id;

    RuleMode(String id)
    {
        this.id = id;
    }

    public static RuleMode fromId(String id)
    {
        for (RuleMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return EVERY_N;
    }

    public RuleMode next()
    {
        RuleMode[] all = values();

        return all[(this.ordinal() + 1) % all.length];
    }
}
