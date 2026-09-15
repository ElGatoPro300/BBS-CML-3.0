package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Card / backdrop / list chrome painting for the home selection screen.
 */
public class SelectionCardChrome
{
    /** Strength of the primary colour wash laid over every surface in colored mode. */
    private static final int SURFACE_WASH = Colors.A6;

    private final UIHomeBackground background = new UIHomeBackground();

    /**
     * Paint one of the card's surfaces.
     *
     * <p>The home keeps its neutral blue gray tones in colored mode and takes the primary
     * colour as a faint wash over them, rather than swapping the tone out for a tinted
     * one the way {@link BBSSettings#surfaceTone} does.</p>
     */
    public void paintSurface(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        int color = Colors.A100 | (neutral & Colors.RGB);
        int wash = BBSSettings.surfaceWash(SURFACE_WASH);

        context.batcher.box(x1, y1, x2, y2, color);

        if (wash != 0)
        {
            context.batcher.box(x1, y1, x2, y2, wash);
        }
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
        Area a = search.area;
        int x = a.x - SelectionLayout.SEARCH_ICON_W;

        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(x, a.y, a.ex(), a.ey(), 0x2e000000);
        }
        else
        {
            this.paintSurface(context, x, a.y, a.ex(), a.ey(), BBSSettings.SURFACE_DARKEST);
        }

        context.batcher.outline(x, a.y, a.ex(), a.ey(),
            search.isFocused() ? BBSSettings.primaryColor(Colors.A100) : BBSSettings.outlineFor(BBSSettings.SURFACE_DARKEST));
        context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), x + 4, a.my(), 0F, 0.5F);
    }

    public void renderListBackground(UIContext context, Area area)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), 0x20000000);
        }
        else
        {
            this.paintSurface(context, area.x, area.y, area.ex(), area.ey(), BBSSettings.SURFACE_DARK);
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(BBSSettings.SURFACE_DARK));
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
