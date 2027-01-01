package mchorse.bbs_mod.ui.dashboard.listing;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared list / search / scroll-fade chrome for dashboard asset listings.
 */
public final class ListingChrome
{
    /** Strength of the primary colour wash in {@link ListingSurfaceStyle#HOME_WASH}. */
    private static final int SURFACE_WASH = Colors.A6;

    private ListingChrome()
    {}

    public static void renderListBackground(UIContext context, Area area, ListingSurfaceStyle style)
    {
        if (style == ListingSurfaceStyle.RECESSED)
        {
            int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();

            context.batcher.box(area.x, area.y, area.ex(), area.ey(), surface);
            context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(surface));

            return;
        }

        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), 0x20000000);
        }
        else
        {
            paintHomeWash(context, area.x, area.y, area.ex(), area.ey(), BBSSettings.neutralDark());
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(BBSSettings.neutralDark()));
    }

    /**
     * Search field chrome. {@code iconGutter} is how far left of the textbox the frame
     * starts (room for a search icon). When {@code extractIcon} is true the magnifier is
     * painted inside that gutter (home); open-asset keeps a separate {@code UIIcon}.
     */
    public static void renderSearch(UIContext context, UITextbox search, int iconGutter, boolean extractIcon,
        ListingSurfaceStyle style)
    {
        Area a = search.area;
        int x = a.x - iconGutter;
        int y = a.y;
        int ex = a.ex();
        int ey = a.ey();

        if (style == ListingSurfaceStyle.RECESSED)
        {
            int surface = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();

            context.batcher.box(x, y, ex, ey, surface);
            context.batcher.outline(x, y, ex, ey, search.isFocused()
                ? BBSSettings.primaryColor(Colors.A100)
                : BBSSettings.outlineFor(surface));
        }
        else
        {
            if (BBSSettings.isSurfaceBlur())
            {
                context.batcher.box(x, y, ex, ey, 0x2e000000);
            }
            else
            {
                paintHomeWash(context, x, y, ex, ey, BBSSettings.neutralDarkest());
            }

            context.batcher.outline(x, y, ex, ey, search.isFocused()
                ? BBSSettings.primaryColor(Colors.A100)
                : BBSSettings.outlineFor(BBSSettings.neutralDarkest()));
        }

        if (extractIcon)
        {
            context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), x + 4, a.my(), 0F, 0.5F);
        }
    }

    /** Whichever view of the project list is up gets the fade over its edges. */
    public static void renderFade(UIContext context, boolean listMode, UIDataPathList names,
        UIScrollView mosaic, ScrollFade fade)
    {
        if (listMode)
        {
            fade.render(context, names.area, names.scroll);
        }
        else
        {
            fade.render(context, mosaic.area, mosaic.scroll);
        }
    }

    /**
     * Home card wash: neutral tone plus a faint primary colour overlay when colored UI
     * is on.
     */
    public static void paintHomeWash(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        int color = Colors.A100 | (neutral & Colors.RGB);
        int wash = BBSSettings.surfaceWash(SURFACE_WASH);

        context.batcher.box(x1, y1, x2, y2, color);

        if (wash != 0)
        {
            context.batcher.box(x1, y1, x2, y2, wash);
        }
    }
}
