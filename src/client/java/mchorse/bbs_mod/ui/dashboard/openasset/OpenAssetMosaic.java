package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.resizers.layout.GridResizer;

/**
 * The tiles, stretched to fill the width they are given.
 *
 * <p>How many go across is worked out from the pane every time it is laid out, and
 * the grid divides what it has between them, so a row always reaches both edges
 * however the window is sized.</p>
 */
public class OpenAssetMosaic extends UIScrollView
{
    private GridResizer grid;

    public OpenAssetMosaic()
    {
        super(ScrollDirection.VERTICAL);
    }

    public void bindGrid(GridResizer grid)
    {
        this.grid = grid;
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        if (this.grid == null)
        {
            return;
        }

        /* n tiles and n - 1 gaps between them, inside the grid's own padding, and
         * clear of the scrollbar when the folder is deep enough to need one */
        int room = this.area.w - OpenAssetLayout.TILE_GAP * 2 - this.scroll.getScrollbarWidth() + OpenAssetLayout.TILE_GAP;
        /* Never fewer than the four the window is sized around: at that width they
         * work out a little under the home screen's tiles, which is the point of
         * them being laid out by count rather than held at a width */
        int columns = Math.max(OpenAssetLayout.TILE_COLUMNS, room / (UIAssetTile.W + OpenAssetLayout.TILE_GAP));

        this.grid.items(columns);
    }
}
