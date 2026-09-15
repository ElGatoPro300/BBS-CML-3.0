package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.DataPath;

/**
 * The pane both views of the trail live in.
 *
 * <p>The rows pick whatever a right click lands on themselves, but the tiles let a
 * right click through so it can reach this menu at all, which leaves the menu
 * offering to act on whatever was picked last.</p>
 */
class SelectionRecentListing extends UIElement
{
    private final SelectionListingView listing;

    SelectionRecentListing(SelectionListingView listing)
    {
        this.listing = listing;
    }

    /**
     * Reached only when neither view took the click, which means it landed on the
     * pane itself rather than on an entry: let go of whatever was picked.
     */
    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context))
        {
            this.listing.namesList().deselect();

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean mouseClickedContextMenu(UIContext context)
    {
        if (context.mouseButton == 1 && this.area.isInside(context))
        {
            UIDataPathList names = this.listing.namesList();
            DataPath path = this.listing.hoveredEntry(context);

            if (path == null)
            {
                names.deselect();
            }
            else if (!names.getCurrent().contains(path))
            {
                names.setCurrent(path);
            }
        }

        return super.mouseClickedContextMenu(context);
    }
}
