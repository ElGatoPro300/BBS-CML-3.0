package mchorse.bbs_mod.modifiers.array;

import java.util.List;

/** The space the translation of the step of an Array is measured in (the {@code offset_space} option is the index). */
public enum ArraySpace
{
    /** The local frame of the form: the array turns with it. */
    LOCAL("local"),
    /** The axes of the world: the array keeps its direction. */
    WORLD("world");

    public static final List<String> OPTIONS = List.of(LOCAL.id, WORLD.id);

    public final String id;

    ArraySpace(String id)
    {
        this.id = id;
    }

    public static ArraySpace fromIndex(int index)
    {
        ArraySpace[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }
}
