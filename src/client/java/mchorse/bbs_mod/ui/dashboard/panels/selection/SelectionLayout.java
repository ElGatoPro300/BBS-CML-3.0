package mchorse.bbs_mod.ui.dashboard.panels.selection;

/**
 * Shared layout constants for the home selection card chrome and action column.
 */
public final class SelectionLayout
{
    public static final int ACTIONS_W = 146;
    public static final int ROW_H = 20;
    public static final int SECTION_H = 22;
    public static final int HEADER_MARGIN = 6;
    public static final int PADDING = 10;
    /** One left edge for every heading and row in the card. */
    public static final int CONTENT_X = PADDING;
    public static final int ICON_SIZE = 20;
    /**
     * A step above the card's ground, so a heading reads as surface rather than a band.
     * Neutral tones only: they go through the home surface painter, which washes in the
     * primary colour once colored UI is on.
     */
    public static final int SECTION_BG = 0xff1e1e28;

    private SelectionLayout()
    {}
}
