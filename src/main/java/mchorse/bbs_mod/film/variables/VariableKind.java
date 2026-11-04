package mchorse.bbs_mod.film.variables;

/**
 * The value type of a variable track (the {@code kind} it is saved with). A float track samples as a decimal number, an int track as a
 * whole number and a bool track as 1 or 0; formulas read all of them as a double. Zero-UI.
 */
public enum VariableKind
{
    FLOAT("float"),
    INT("int"),
    BOOL("bool");

    public final String id;

    VariableKind(String id)
    {
        this.id = id;
    }

    /**
     * Whether the keys of a track of one kind keep their meaning as keys of another. Every kind today reads as a number (a bool is 1 or 0, and a number is a bool from 0.5 up), so they do; a
     * later kind that is not a number (a color) would not convert to or from a number, and its keys are replaced by a single 0.
     */
    public static boolean canConvert(VariableKind from, VariableKind to)
    {
        return from != null && to != null;
    }

    /** @return the kind with that id, or {@code null} when it is not one (a type of a later version) */
    public static VariableKind of(String id)
    {
        for (VariableKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return null;
    }
}
