package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/** The listing's rows, each sat on a band of its own so entries read as separate. */
public class OpenAssetBandedPathList extends UIDataPathList
{
    public OpenAssetBandedPathList(Consumer<List<DataPath>> callback)
    {
        super(callback);

        /* Two more than the list's own default: a band that is exactly as tall as
         * the icon on it has nowhere to put the gap to the next one */
        this.scroll.scrollItemSize = 18;
    }

    /**
     * Pick a tile by the same rules a row goes by, so the two views build a
     * selection the same way rather than the mosaic only ever holding one.
     */
    public void pick(DataPath path)
    {
        int index = this.list.indexOf(path);

        if (this.exists(index))
        {
            this.applySelectionOnClick(index);
        }
    }

    @Override
    public void renderListElement(UIContext context, DataPath element, int i, int x, int y, boolean hover, boolean selected)
    {
        /* A pixel short of the next row, so the pane shows through as the gap
         * between one band and the next rather than being drawn as a line */
        int ex = x + this.area.w;
        int ey = y + this.scroll.scrollItemSize - 1;

        /* The same ground a tile sits on, a tone under the pane behind it: the two
         * views are the same entries, so one should not read as raised and the
         * other as sunk */
        UIAssetTile.surface(context, x, y, ex, ey, UIAssetTile.BG);

        if (hover)
        {
            context.batcher.box(x, y, ex, ey, Colors.A25);
        }

        super.renderListElement(context, element, i, x, y, hover, selected);
    }
}
