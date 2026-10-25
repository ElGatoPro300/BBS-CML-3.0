package mchorse.bbs_mod.forms.library;

import java.util.List;

/** Ordered transfers preserve the configured object rather than recreating it. */
public class LibraryOrder
{
    public static <T> boolean transfer(List<T> source, List<T> destination, T item, int insertionIndex)
    {
        int sourceIndex = identityIndex(source, item);

        if (sourceIndex < 0)
        {
            return false;
        }

        int targetIndex = Math.max(0, Math.min(insertionIndex, destination.size()));

        if (source == destination && sourceIndex < targetIndex)
        {
            targetIndex--;
        }

        if (source == destination && sourceIndex == targetIndex)
        {
            return false;
        }

        source.remove(sourceIndex);
        destination.add(targetIndex, item);

        return true;
    }

    public static <T> int identityIndex(List<T> items, T item)
    {
        for (int i = 0; i < items.size(); i++)
        {
            if (items.get(i) == item)
            {
                return i;
            }
        }

        return -1;
    }
}
