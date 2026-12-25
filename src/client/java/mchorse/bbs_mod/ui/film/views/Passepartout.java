package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/** Darkens what is around the picture of a camera. */
public final class Passepartout
{
    private static final int OUTLINE = 0x80ffffff;

    private Passepartout()
    {}

    /** Shows the part of the view that a picture of another shape would keep. */
    public static void renderAspect(Batcher2D batcher, Area area, float aspect)
    {
        int w = Math.min(area.w, Math.round(area.h * aspect));
        int h = Math.min(area.h, Math.round(area.w / aspect));

        render(batcher, area, w, h);
    }

    /** Shows the picture in the middle of the view, taking that part of its height. */
    static void renderFrame(Batcher2D batcher, Area area, float scale, float aspect)
    {
        render(batcher, area, Math.min(area.w, Math.round(area.h * scale * aspect)), Math.round(area.h * scale));
    }

    private static void render(Batcher2D batcher, Area area, int w, int h)
    {
        int color = Colors.setA(0, BBSSettings.editorPassepartoutOpacity.get());
        int x1 = area.x + (area.w - w) / 2;
        int y1 = area.y + (area.h - h) / 2;
        int x2 = x1 + w;
        int y2 = y1 + h;

        batcher.box(area.x, area.y, area.ex(), y1, color);
        batcher.box(area.x, y2, area.ex(), area.ey(), color);
        batcher.box(area.x, y1, x1, y2, color);
        batcher.box(x2, y1, area.ex(), y2, color);
        batcher.outline(x1, y1, x2, y2, OUTLINE);
    }
}
