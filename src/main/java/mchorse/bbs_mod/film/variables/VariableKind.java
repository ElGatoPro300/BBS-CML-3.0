package mchorse.bbs_mod.film.variables;

/**
 * The value type of a variable track (the {@code kind} it is saved with). A float track samples as a decimal number, an int track as a
 * whole number; formulas read both as a double. Zero-UI.
 */
public enum VariableKind
{
    FLOAT("float"),
    INT("int");

    public final String id;

    VariableKind(String id)
    {
        this.id = id;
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
