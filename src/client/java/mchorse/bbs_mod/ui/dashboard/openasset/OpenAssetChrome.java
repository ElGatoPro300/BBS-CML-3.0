package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.dashboard.listing.ListingSurfaceStyle;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Window / pane / crumb chrome for the open-asset overlay.
 *
 * <p>List background, search field frame and scroll fade are shared via
 * {@link ListingChrome}.</p>
 */
public class OpenAssetChrome
{
    public void renderBackground(UIContext context, Area window, Area close)
    {
        int x = window.x;
        int y = window.y;
        int ex = window.ex();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, window);
        }
        else
        {
            window.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.box(x, y, ex, y + OpenAssetLayout.TITLE_H, OpenAssetLayout.TITLE_BG);
        context.batcher.box(x, y + OpenAssetLayout.TITLE_H, ex, y + OpenAssetLayout.TITLE_H + 1,
            BBSSettings.outlineFor(OpenAssetLayout.TITLE_BG));

        if (close.isInside(context))
        {
            close.render(context.batcher, Colors.RED | Colors.A100);
        }
    }

    public void renderFrame(UIContext context, Area window)
    {
        context.batcher.outline(window.x, window.y, window.ex(), window.ey(),
            BBSSettings.outlineFor(BBSSettings.surfaceDark()));
    }

    public void renderPanes(UIContext context, UIElement sidebar, UIElement main, UIIcon back,
        UIDataPathList names, UITextbox search)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();
        Area a = sidebar.area;

        /* Nothing to go back to at the root of a tree, and the crumb says as much */
        back.setEnabled(!names.getPath().strings.isEmpty());

        context.batcher.box(a.x, a.y, a.ex(), a.ey(), surface);

        /* The seam with the listing beside it, and the line under the title bar carried
         * across the sidebar's own top edge, which its ground would otherwise cover.
         * The window's frame draws the two edges left over. */
        context.batcher.box(a.ex() - 1, a.y, a.ex(), a.ey(), BBSSettings.outlineFor(surface));
        context.batcher.box(a.x, a.y, a.ex(), a.y + 1, BBSSettings.outlineFor(OpenAssetLayout.TITLE_BG));

        ListingChrome.renderSearch(context, search, OpenAssetLayout.SEARCH_ICON_W, false, ListingSurfaceStyle.RECESSED);
        this.renderCrumb(context, main, names, search);
    }

    public void renderListBackground(UIContext context, Area listWrap)
    {
        ListingChrome.renderListBackground(context, listWrap, ListingSurfaceStyle.RECESSED);
    }

    public void renderFade(UIContext context, boolean listMode, UIDataPathList names, UIScrollView mosaic, ScrollFade fade)
    {
        ListingChrome.renderFade(context, listMode, names, mosaic, fade);
    }

    private void renderCrumb(UIContext context, UIElement main, UIDataPathList names, UITextbox search)
    {
        FontRenderer font = context.batcher.getFont();
        String path = "/" + names.getPath().toString();
        int x = main.area.x + OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H + OpenAssetLayout.GAP;

        int width = search.area.x - OpenAssetLayout.SEARCH_ICON_W - OpenAssetLayout.GAP - x;

        if (width > 0)
        {
            context.batcher.text(this.fitCrumb(font, path, width), x,
                search.area.my() - font.getHeight() / 2, Colors.setA(Colors.WHITE, 0.6F));
        }
    }

    /**
     * Trim a path from the front rather than the back. The folder actually being browsed
     * is the last name in it, so cutting the tail off would drop the only part that says
     * where the listing is.
     */
    private String fitCrumb(FontRenderer font, String path, int width)
    {
        if (font.getWidth(path) <= width)
        {
            return path;
        }

        String ellipsis = "...";
        int room = width - font.getWidth(ellipsis);

        while (path.length() > 1 && font.getWidth(path) > room)
        {
            path = path.substring(1);
        }

        return ellipsis + path;
    }
}
