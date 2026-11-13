package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * What the outline of a structure form could not do, for the panel of the modifier to say: the renderer notes the limits it hit when it draws, and the panel reads them for the form it
 * edits. Render thread only.
 */
public final class OutlineStructureNotices
{
    private static final Map<Form, int[]> LIMITS = new WeakHashMap<>();

    private OutlineStructureNotices()
    {}

    private static int[] of(Form form)
    {
        return LIMITS.computeIfAbsent(form, (key) -> new int[] {0, 0});
    }

    /** @param limit the most faces a structure can have for its blocks to be outlined when the structure has more, or 0 when it is outlined */
    static void facesOver(Form form, int limit)
    {
        of(form)[0] = limit;
    }

    /** @param limit the most block entities outlined when the structure has more of them, or -1 when all are */
    public static void blockEntitiesOver(Form form, int limit)
    {
        of(form)[1] = limit + 1;
    }

    /** @return the limit of faces the structure of the form is over, or 0 */
    public static int facesLimit(Form form)
    {
        int[] limits = LIMITS.get(form);

        return limits == null ? 0 : limits[0];
    }

    /** @return the limit of block entities the structure of the form is over (it can be 0, which leaves all of them out), or -1 */
    public static int blockEntitiesLimit(Form form)
    {
        int[] limits = LIMITS.get(form);

        return limits == null || limits[1] == 0 ? -1 : limits[1] - 1;
    }
}
