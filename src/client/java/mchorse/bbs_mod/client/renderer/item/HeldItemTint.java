package mchorse.bbs_mod.client.renderer.item;

import mchorse.bbs_mod.utils.colors.Color;

/**
 * The colour (and opacity) of the form that holds a model block: the form of the item is drawn by its own pipeline, which the colour consumer the
 * holder sets for the vanilla items does not reach, so it is handed over here for the draw of the item. A copy of a Trail that holds it fades it
 * with the copy. Render thread only.
 */
public final class HeldItemTint
{
    private static int argb = -1;
    private static boolean active;

    private HeldItemTint()
    {
    }

    /** @return what to give back to {@link #end} */
    public static long begin(Color color)
    {
        long before = active ? (argb & 0xFFFFFFFFL) : -1L;

        active = true;
        argb = color.getARGBColor();

        return before;
    }

    public static void end(long before)
    {
        active = before >= 0L;
        argb = (int) before;
    }

    /** @return the colour of the holder as packed ARGB, or white when no form is holding the item */
    public static int argb()
    {
        return active ? argb : -1;
    }

    public static boolean isActive()
    {
        return active;
    }
}
