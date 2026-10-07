package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;

/**
 * Shared layout constants for the home selection card chrome and action column.
 */
public final class SelectionLayout
{
    public static final int CARD_W = 484;
    /**
     * Every banner in the CML-NEWS repository is 1000x216, so the strip is sized once to
     * that ratio at CARD_W. Fixed on purpose: deriving it per image made the whole card
     * relayout whenever the rotation swapped to a different render.
     */
    public static final int BANNER_H = Math.round(CARD_W / 4.63F);
    public static final int ACTIONS_W = 146;
    public static final int ROW_H = 20;
    public static final int TILE_GAP = 6;
    public static final int SECTION_H = 22;
    public static final int HEADER_MARGIN = 6;
    public static final int PADDING = 10;
    /** One left edge for every heading and row in the card. */
    public static final int CONTENT_X = PADDING;
    public static final int ICON_SIZE = 20;
    public static final int ICON_GAP = 4;
    public static final int SEARCH_ICON_W = 16;
    public static final int CREDIT_MARGIN = 6;
    /** How far the banner's glow falls off into the card below it. */
    public static final int GLOW_FALLOFF = 14;
    /** Reach of the shadow the card casts onto the backdrop either side of it. */
    public static final int CARD_SHADOW = 16;
    /**
     * A step above the card's ground, so a heading reads as surface rather than a band.
     * Neutral tones only: they go through the home surface painter, which washes in the
     * primary colour once colored UI is on.
     */
    public static final int SECTION_BG = 0xff1e1e28;
    /** Heading flush under the banner, then the search row, then the list. */
    public static final int SEARCH_Y = SECTION_H + HEADER_MARGIN;
    public static final int LIST_Y = SEARCH_Y + ROW_H + HEADER_MARGIN;

    private SelectionLayout()
    {}

    /** Keep the artwork secondary to usable actions and recent projects on short windows. */
    public static void apply(UIElement card, UIElement banner, UIElement actions, UIElement recent, Area panel)
    {
        int margin = panel.h > 400 ? 16 : (panel.h > 260 ? 8 : 0);
        int width = Math.max(1, Math.min(CARD_W, panel.w));
        int height = Math.max(1, panel.h - margin * 2);
        boolean responsive = BBSSettings.responsiveInterfaceLayout.get();
        int bannerHeight = responsive ? Math.min(BANNER_H, Math.max(24, height - 220)) : BANNER_H;
        int actionsWidth = responsive ? Math.min(ACTIONS_W, width / 3) : ACTIONS_W;

        card.getFlex().w.offset = width;
        card.getFlex().h.offset = -margin * 2;
        banner.h(bannerHeight);
        actions.y(bannerHeight).w(actionsWidth).h(1F, -bannerHeight);
        recent.x(actionsWidth).y(bannerHeight).w(1F, -actionsWidth).h(1F, -bannerHeight);
    }
}
