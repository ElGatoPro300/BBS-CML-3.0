package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.dashboard.listing.ListingSurfaceStyle;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Card / backdrop chrome for the home selection screen.
 *
 * <p>List background and search field chrome are shared via {@link ListingChrome}
 * with {@link ListingSurfaceStyle#HOME_WASH}.</p>
 */
public class SelectionCardChrome
{
    private final UIHomeBackground background = new UIHomeBackground();

    /**
     * Paint one of the card's surfaces (section headings, column ground, etc.).
     *
     * <p>Delegates to {@link ListingChrome#paintHomeWash} so wash math stays in one place.</p>
     */
    public void paintSurface(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        ListingChrome.paintHomeWash(context, x1, y1, x2, y2, neutral);
    }

    public void renderBackdrop(UIContext context, Area screen, Runnable beforePaint)
    {
        if (beforePaint != null)
        {
            beforePaint.run();
        }

        this.background.render(context, screen);
    }

    public void renderCard(UIContext context, Area area)
    {
        /* Cast onto the backdrop with seamlessly connected mitered corners */
        context.batcher.dropShadow(area.x, area.y, area.ex(), area.ey(), SelectionLayout.CARD_SHADOW, Colors.A50, 0);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            this.paintSurface(context, area.x, area.y, area.ex(), area.ey(), BBSSettings.SURFACE_LIGHT);
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(BBSSettings.SURFACE_LIGHT));
    }

    /** The search field's chrome, drawn around both the icon and the text area. */
    public void renderSearch(UIContext context, UITextbox search)
    {
        ListingChrome.renderSearch(context, search, SelectionLayout.SEARCH_ICON_W, true, ListingSurfaceStyle.HOME_WASH);
    }

    public void renderListBackground(UIContext context, Area area)
    {
        ListingChrome.renderListBackground(context, area, ListingSurfaceStyle.HOME_WASH);
    }

    public void renderColumns(UIContext context, Area area, UIElement actions)
    {
        int y = area.y + SelectionLayout.BANNER_H;
        int ey = area.ey() - 1;

        /* Inset by the frame, or this ground paints over the card's own outline */
        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(area.x + 1, y, area.ex() - 1, ey, 0x20000000);
        }
        else
        {
            this.paintSurface(context, area.x + 1, y, area.ex() - 1, ey, BBSSettings.SURFACE_DARKEST);
        }

        /* Down to the card's floor rather than the actions column's, which the column
         * resizer shortens to fit its rows and leaves the seam hanging */
        context.batcher.box(actions.area.ex(), y, actions.area.ex() + 1, ey,
            BBSSettings.outlineFor(BBSSettings.SURFACE_DARKEST));
    }

    /**
     * Runs after the panel's own area is known and before the card lays itself out.
     *
     * <p>The card is a fixed width, but a small window or a large UI scale can leave
     * less room than that. Held at CARD_W it overhangs the panel, and the mosaic, which
     * wraps to the width of the pane it is given, lays its tiles out past the edge.</p>
     */
    public void applyCardResize(UIElement card, Area panelArea)
    {
        int marginY = panelArea.h > 400 ? 16 : (panelArea.h > 260 ? 8 : 0);

        card.getFlex().h.offset = -marginY * 2;
        card.getFlex().w.offset = Math.min(SelectionLayout.CARD_W, panelArea.w);
    }
}
