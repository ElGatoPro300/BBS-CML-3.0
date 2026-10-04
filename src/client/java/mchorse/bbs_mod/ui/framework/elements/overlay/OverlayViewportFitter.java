package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.resizers.Flex;

/** Fits windows on opening and viewport changes, while retaining their preferred size. */
final class OverlayViewportFitter
{
    private int width = -1;
    private int height = -1;

    public void reset()
    {
        this.width = -1;
        this.height = -1;
    }

    public void fit(Area window, Area viewport, Flex flex, boolean movable)
    {
        if (viewport.w <= 0 || viewport.h <= 0)
        {
            return;
        }

        /* Cap the displayed size without overwriting saved or user-dragged dimensions. */
        window.w = Math.max(1, Math.min(window.w, viewport.w));
        window.h = Math.max(1, Math.min(window.h, viewport.h));

        if (!movable || this.width != viewport.w || this.height != viewport.h)
        {
            int x = Math.max(viewport.x, Math.min(window.x, viewport.ex() - window.w));
            int y = Math.max(viewport.y, Math.min(window.y, viewport.ey() - window.h));

            /* Bounded panels already have a position constraint. Freely draggable
             * windows need to retain the recovered position after a viewport change. */
            if (movable)
            {
                flex.x.offset += x - window.x;
                flex.y.offset += y - window.y;
            }
            window.x = x;
            window.y = y;
            this.width = viewport.w;
            this.height = viewport.h;
        }
    }
}
