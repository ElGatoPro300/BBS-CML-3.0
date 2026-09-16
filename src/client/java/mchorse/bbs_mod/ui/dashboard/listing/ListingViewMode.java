package mchorse.bbs_mod.ui.dashboard.listing;

import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Mosaic vs list toggle: show rows or tiles and flip the view-mode icon.
 */
public final class ListingViewMode
{
    private ListingViewMode()
    {}

    /**
     * @param list {@code true} to show the path list; {@code false} for the mosaic
     * @param onShowMosaic run when switching to mosaic (typically rebuild tiles)
     * @param onChanged run after visibility update (typically {@code resize})
     */
    public static void setList(boolean list, UIElement names, UIElement mosaic, UIIcon viewMode,
        Runnable onShowMosaic, Runnable onChanged)
    {
        names.setVisible(list);
        mosaic.setVisible(!list);
        viewMode.both(list ? Icons.GALLERY : Icons.LIST);

        if (!list && onShowMosaic != null)
        {
            onShowMosaic.run();
        }

        if (onChanged != null)
        {
            onChanged.run();
        }
    }
}
