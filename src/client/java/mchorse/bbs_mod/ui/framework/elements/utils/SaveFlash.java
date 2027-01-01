package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/** The green that fades out under a save icon once the document is saved. */
public final class SaveFlash
{
    private static final long DURATION = 3000L;
    private static final int COLOR = 0xCC1A5C1A;

    /** When it was saved, or -1 before the first time. */
    private long start = -1L;

    public void start()
    {
        this.start = System.currentTimeMillis();
    }

    public void render(UIContext context, Area area)
    {
        long elapsed = System.currentTimeMillis() - this.start;

        if (this.start >= 0L && elapsed < DURATION)
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), Colors.setA(COLOR, 1F - elapsed / (float) DURATION));
        }
    }
}
