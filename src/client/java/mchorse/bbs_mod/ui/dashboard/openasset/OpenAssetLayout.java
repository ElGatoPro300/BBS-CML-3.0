package mchorse.bbs_mod.ui.dashboard.openasset;

/**
 * Layout constants shared by the open-asset overlay collaborators.
 */
public final class OpenAssetLayout
{
    public static final int SIDEBAR_W = 108;
    public static final int PADDING = 10;
    public static final int ROW_H = 20;
    public static final int TILE_GAP = 6;
    /** Shorter than the home screen's, so more of the folder fits in the window. */
    public static final int TILE_H = 78;
    public static final int SEARCH_ICON_W = 20;
    public static final int SOURCE_H = 24;
    public static final int MARK_W = 3;
    public static final int GAP = 4;
    public static final int TITLE_H = 20;
    /** Room set aside between the back arrow and the search field for the path. */
    public static final int CRUMB_W = 100;
    /** Same bar as the settings window, and like it never tinted by the colored UI. */
    public static final int TITLE_BG = 0xff23232e;
    /** How far the mouse has to travel off an entry before it counts as a drag. */
    public static final int DRAG_SLOP = 4;
    /** Tiles across at the window's own size, however narrow that makes them. */
    public static final int TILE_COLUMNS = 4;

    private OpenAssetLayout()
    {}
}
