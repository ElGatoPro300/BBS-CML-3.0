package mchorse.bbs_mod.items;

/** What the block picker does with the block it is used on. */
public enum BlockPickerMode
{
    MODEL_BLOCK(0),
    IMPORT_TO_FILM(1);

    public final int index;

    BlockPickerMode(int index)
    {
        this.index = index;
    }

    public static BlockPickerMode fromIndex(int index)
    {
        return index == IMPORT_TO_FILM.index ? IMPORT_TO_FILM : MODEL_BLOCK;
    }
}
