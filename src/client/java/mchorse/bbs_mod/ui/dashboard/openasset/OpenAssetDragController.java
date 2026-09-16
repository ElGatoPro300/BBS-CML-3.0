package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Drag entries between folders in the open-asset listing.
 */
public class OpenAssetDragController
{
    private final Host host;

    /** The entry the mouse went down on, kept until it moves far enough to be a drag. */
    private DataPath dragged;
    private boolean dragging;
    private int dragX;
    private int dragY;

    public OpenAssetDragController(Host host)
    {
        this.host = host;
    }

    /** The entry under the cursor, in whichever view of the listing is up. */
    public DataPath hovered(UIContext context)
    {
        if (this.host.isListMode())
        {
            int row = this.hoveredRow(context);

            return row < 0 ? null : this.host.names().getVisibleList().get(row);
        }

        UIAssetTile tile = this.hoveredTile(context);

        return tile == null ? null : tile.getPath();
    }

    public int hoveredRow(UIContext context)
    {
        UIDataPathList names = this.host.names();

        if (!names.area.isInside(context))
        {
            return -1;
        }

        int row = names.getHoveredIndex(context);

        return row >= 0 && row < names.getVisibleList().size() ? row : -1;
    }

    public UIAssetTile hoveredTile(UIContext context)
    {
        for (UIAssetTile tile : this.host.mosaic().getChildren(UIAssetTile.class))
        {
            if (tile.area.isInside(context))
            {
                return tile;
            }
        }

        return null;
    }

    /**
     * Remember the entry the mouse went down on. Nothing is dragged yet: a click and a
     * drag start the same way, and only travelling {@link OpenAssetLayout#DRAG_SLOP}
     * tells them apart.
     */
    public void arm(UIContext context, DataPath path)
    {
        /* Grabbing the scrollbar is not grabbing whatever entry sits behind it */
        if (this.host.names().scroll.dragging || this.host.mosaic().scroll.dragging
            || path == null || "..".equals(path.getLast()))
        {
            return;
        }

        this.dragged = path.copy();
        this.dragging = false;
        this.dragX = context.mouseX;
        this.dragY = context.mouseY;
    }

    /** Where a drag would land: a folder in the listing, or the row back up out of it. */
    public DataPath dropTarget(UIContext context)
    {
        DataPath target = this.hovered(context);

        if (target == null || !target.folder || target.equals(this.dragged))
        {
            return null;
        }

        return target;
    }

    public void drop(UIContext context)
    {
        DataPath dragged = this.dragged;
        boolean dragging = this.dragging;

        this.dragged = null;
        this.dragging = false;

        if (!dragging || dragged == null)
        {
            return;
        }

        DataPath target = this.dropTarget(context);

        if (target == null)
        {
            return;
        }

        /* ".." is not a folder of its own, it is the one this listing is inside of */
        DataPath folder = "..".equals(target.getLast()) ? this.host.names().getPath().getParent() : target.copy();
        DataPath destination = folder.getChild(dragged.getLast());

        destination.folder = dragged.folder;

        if (!destination.equals(dragged))
        {
            this.host.source().move(dragged, destination.toString(), this.host::refreshHere);
        }
    }

    /**
     * The entry being dragged, following the cursor, and the folder it would land in.
     *
     * <p>This is also where a press turns into a drag, and where one that ended somewhere
     * the listing never heard about is given up on: the button is asked for directly
     * rather than waited on, so letting go outside the window cancels the drag instead
     * of leaving the window still holding something.</p>
     */
    public void render(UIContext context)
    {
        if (this.dragged == null)
        {
            return;
        }

        if (!Window.isMouseButtonPressed(0))
        {
            this.dragged = null;
            this.dragging = false;

            return;
        }

        if (!this.dragging)
        {
            this.dragging = Math.abs(context.mouseX - this.dragX) > OpenAssetLayout.DRAG_SLOP
                || Math.abs(context.mouseY - this.dragY) > OpenAssetLayout.DRAG_SLOP;

            if (!this.dragging)
            {
                return;
            }
        }

        int w = this.tileWidth();
        int tileH = OpenAssetLayout.TILE_H;
        int x = context.mouseX - w / 2;
        int y = context.mouseY - tileH / 2;

        /* Drawn as a picked tile: the one being carried is the selection, and reading
         * it as anything less makes it look like a preview of a drop rather than the
         * thing itself having been lifted */
        UIAssetTile.draw(context, x, y, x + w, y + tileH,
            this.host.iconFor(this.dragged), this.dragged.getLast(), true, true);

        /* After the tile being carried, not before: it is centred on the cursor and
         * would otherwise be sat on top of the very thing it is pointing at */
        if (this.dropTarget(context) != null)
        {
            this.renderDropTarget(context);
        }
    }

    private int tileWidth()
    {
        List<UIAssetTile> tiles = this.host.mosaic().getChildren(UIAssetTile.class);

        return tiles.isEmpty() ? UIAssetTile.W : tiles.get(0).area.w;
    }

    private void renderDropTarget(UIContext context)
    {
        int color = BBSSettings.primaryColor(Colors.A100);
        UIDataPathList names = this.host.names();

        if (this.host.isListMode())
        {
            int row = this.hoveredRow(context);
            int h = names.scroll.scrollItemSize;
            int y = names.area.y + row * h - (int) names.scroll.getScroll();

            context.batcher.outline(names.area.x, y, names.area.ex(), y + h, color);
        }
        else
        {
            UIAssetTile tile = this.hoveredTile(context);

            if (tile != null)
            {
                context.batcher.outline(tile.area.x, tile.area.y, tile.area.ex(), tile.area.ey(), color);
            }
        }
    }

    public interface Host
    {
        boolean isListMode();

        UIDataPathList names();

        UIScrollView mosaic();

        OpenAssetSource source();

        Icon iconFor(DataPath path);

        void refreshHere();
    }
}
