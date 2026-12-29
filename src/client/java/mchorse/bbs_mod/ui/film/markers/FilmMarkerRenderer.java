package mchorse.bbs_mod.ui.film.markers;

import mchorse.bbs_mod.film.markers.FilmMarker;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

/** Draws a marker: a flag with its name on the ruler and a thin line down the tracks. */
final class FilmMarkerRenderer
{
    private static final int FLAG_HEIGHT = 12;
    private static final int EMPTY_WIDTH = 7;
    private static final int PADDING = 3;

    private FilmMarkerRenderer()
    {}

    /**
     * @param room the pixels up to the next flag, the name is cut there
     * @return the width of the flag
     */
    static int getWidth(FontRenderer font, FilmMarker marker, int room)
    {
        String name = marker.name.get();

        if (name.isEmpty() || room <= EMPTY_WIDTH + PADDING * 2)
        {
            return Math.max(3, Math.min(EMPTY_WIDTH, room));
        }

        return Math.min(font.getWidth(name) + PADDING * 2, room);
    }

    static void fillArea(Area flag, Area ruler, int x, int width)
    {
        flag.set(x, ruler.y, width, FLAG_HEIGHT);
    }

    static void render(UIContext context, FilmMarker marker, Area ruler, Area flag, boolean active)
    {
        Batcher2D batcher = context.batcher;
        FontRenderer font = batcher.getFont();
        int color = Colors.A100 | marker.color.get();
        int top = ruler.y + TimelineChrome.HEADER_HEIGHT;
        int bottom = ruler.ey() - TimelineChrome.FOOTER_HEIGHT;

        batcher.box(flag.x, flag.y, flag.x + 1, top, color);
        batcher.box(flag.x, top, flag.x + 1, bottom, Colors.setA(color, active ? 1F : 0.5F));
        batcher.box(flag.x, flag.y, flag.ex(), flag.ey(), color);

        if (active)
        {
            batcher.outline(flag.x, flag.y, flag.ex(), flag.ey(), Colors.WHITE);
        }

        if (flag.w > EMPTY_WIDTH)
        {
            String name = marker.name.get();
            int room = flag.w - PADDING * 2;
            String label = font.getWidth(name) <= room ? name : font.limitToWidth(name, room);

            batcher.text(label, flag.x + PADDING, flag.y + (flag.h - font.getHeight()) / 2 + 1, isLight(marker.color.get()) ? Colors.A100 : Colors.WHITE);
        }
    }

    private static boolean isLight(int rgb)
    {
        Color color = new Color().set(rgb, false);

        return color.r * 0.3F + color.g * 0.59F + color.b * 0.11F > 0.5F;
    }
}
