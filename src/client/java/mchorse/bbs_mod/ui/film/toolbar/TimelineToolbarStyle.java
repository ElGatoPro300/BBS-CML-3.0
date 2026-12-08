package mchorse.bbs_mod.ui.film.toolbar;

/** Sizes of the timeline toolbar and its menus. */
final class TimelineToolbarStyle
{
    static final int BAR_PADDING = 4;
    static final int SECTION_SIZE = 20;
    static final int LABEL_PADDING = 4;
    static final int SCROLL_DRAG_THRESHOLD = 2;

    static final int ITEM_HEIGHT = 18;
    static final int SEPARATOR_HEIGHT = 6;
    static final int MENU_PADDING = 4;
    static final int ITEM_PADDING = 6;
    static final int ICON_SLOT = 18;
    static final int ICON_GAP = 2;
    static final int SHORTCUT_GAP = 20;
    static final int ARROW_GAP = 6;
    static final int ARROW_WIDTH = 6;
    static final int MENU_MIN_WIDTH = 100;
    static final int MENU_EXTRA_WIDTH = 8;
    static final int SCREEN_MARGIN = 8;
    static final int MENU_GAP = 1;
    /** Slack of the corridor between a submenu row and its popup, so crossing the gap does not close it. */
    static final int BRIDGE_PADDING = 6;
    /** The menus close once the pointer is this far from the bar and from every popup. */
    static final int DISMISS_DISTANCE = 40;

    private TimelineToolbarStyle()
    {}
}
