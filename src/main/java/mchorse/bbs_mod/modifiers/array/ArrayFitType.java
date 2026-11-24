package mchorse.bbs_mod.modifiers.array;

import java.util.List;

/** How the number of copies of an Array is decided (the {@code fit_type} option is the index). */
public enum ArrayFitType
{
    /** The user gives the number of copies. */
    FIXED_COUNT("fixed_count"),
    /** The number follows from a length: as many steps as fit in it. */
    FIT_LENGTH("fit_length");

    public static final List<String> OPTIONS = List.of(FIXED_COUNT.id, FIT_LENGTH.id);

    public final String id;

    ArrayFitType(String id)
    {
        this.id = id;
    }

    public static ArrayFitType fromIndex(int index)
    {
        ArrayFitType[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }
}
