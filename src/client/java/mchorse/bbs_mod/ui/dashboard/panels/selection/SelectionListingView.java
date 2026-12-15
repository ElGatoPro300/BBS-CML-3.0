package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.dashboard.listing.ListingViewMode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Recent-projects listing: search, mosaic/list toggle, tiles, fade, and selection state.
 */
public class SelectionListingView
{
    private final Host host;
    private final SelectionCardChrome chrome;

    private final UIElement listWrap;
    private final UIIcon viewMode;
    private final UIScrollView mosaic;
    private final UITextbox search;
    private final UISearchList<DataPath> names;
    private final UIDataPathList namesList;
    private final ScrollFade listFade = new ScrollFade();
    /** Selection as of this frame, reused so the render pass allocates nothing. */
    private final List<DataPath> selection = new ArrayList<>();
    private boolean canDupe;
    private boolean canRename;
    private boolean canRemove;

    public SelectionListingView(Host host, SelectionCardChrome chrome)
    {
        this.host = host;
        this.chrome = chrome;

        this.listWrap = new SelectionRecentListing(this);
        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setMosaic(!this.isMosaic()));
        this.viewMode.wh(SelectionLayout.ICON_SIZE, SelectionLayout.ICON_SIZE);
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.LEFT);

        this.names = new UISearchList<>(new UIDataPathList((list) -> this.host.openData(list.get(0))));
        this.names.search.setVisible(false);
        this.names.list.relative(this.names).set(0, 0, 0, 0).w(1F).h(1F);
        this.namesList = (UIDataPathList) this.names.list;
        this.namesList.flat();
        this.namesList.multi();
        this.namesList.openOnSingleClick(false);
        this.namesList.setFileIcon(this.host.getFileIcon());
        this.namesList.setFileIconProvider(this.host::getIconFor);
        this.namesList.setFilmBadgeIdProvider((p) -> this.host.typeOf(p) == ContentType.FILMS ? this.host.localOf(p.toString()) : null);
        this.names.label(UIKeys.GENERAL_SEARCH);

        this.search = new UITextbox(this::filter);
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.noBorder().background(false);

        this.mosaic = new UIScrollView(ScrollDirection.VERTICAL);
        this.mosaic.scroll.scrollSpeed = UIAssetTile.H;
        /* Grid wraps the tiles into rows on its own, based on the pane's width */
        /* resizes(false) matters: Flex.getH gives a post resizer's height priority over
         * the element's own, so a grid left to resize makes the scroll view as tall as
         * its content, which leaves nothing to scroll and spills past the pane */
        this.mosaic.grid(SelectionLayout.TILE_GAP).scroll().resizes(false)
            .width(UIAssetTile.W).padding(SelectionLayout.TILE_GAP).height(UIAssetTile.H);

        this.listWrap.context(this::fillContextMenu);
        this.namesList.keys().register(Keys.DELETE, this.host::removeSelected).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.GENERAL_RENAME, InputCodes.KEY_F2), this.host::renameSelected).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.PANELS_CONTEXT_OPEN, InputCodes.KEY_ENTER), this.namesList::activateSelection).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, InputCodes.KEY_A, InputCodes.KEY_LEFT_CONTROL), this.namesList::selectAll).active(this::canUseListKeybinds);
    }

    /**
     * Mount search, view toggle and list pane into the recent column.
     *
     * <p>Call after {@code recent} has its flex relative to the card.</p>
     */
    public void mount(UIElement recent, SelectionSection.SurfacePainter surface, SelectionSection.SeamX seamX)
    {
        this.listWrap.relative(recent)
            .xy(SelectionLayout.PADDING, SelectionLayout.LIST_Y)
            .w(1F, -SelectionLayout.PADDING * 2)
            .h(1F, -(SelectionLayout.LIST_Y + SelectionLayout.PADDING));

        this.viewMode.relative(recent)
            .x(1F, -SelectionLayout.PADDING).y(SelectionLayout.SEARCH_Y)
            .wh(SelectionLayout.ICON_SIZE, SelectionLayout.ROW_H)
            .anchor(1F, 0F);

        this.search.relative(recent)
            .x(SelectionLayout.PADDING + SelectionLayout.SEARCH_ICON_W).y(SelectionLayout.SEARCH_Y)
            .w(1F, -(SelectionLayout.PADDING * 2 + SelectionLayout.ICON_SIZE + SelectionLayout.ICON_GAP + SelectionLayout.SEARCH_ICON_W))
            .h(SelectionLayout.ROW_H);

        this.names.full(this.listWrap);
        this.mosaic.full(this.listWrap);

        /* The fade goes on last: it belongs over the tiles and rows, not under them */
        this.listWrap.add(new UIRenderable((ctx) -> this.chrome.renderListBackground(ctx, this.listWrap.area)),
            this.names, this.mosaic,
            new UIRenderable((ctx) -> ListingChrome.renderFade(ctx, !this.isMosaic(), this.namesList, this.mosaic, this.listFade)));

        SelectionSection recentHeading = new SelectionSection(UIKeys.SELECTION_RECENT, surface, seamX);

        recentHeading.relative(recent).xy(0, 0).w(1F).h(SelectionLayout.SECTION_H);
        recent.add(recentHeading, new UIRenderable((ctx) -> this.chrome.renderSearch(ctx, this.search)),
            this.search, this.viewMode, this.listWrap);

        /* Mosaic is the default; the list is the opt in, and what was chosen last is kept */
        this.setMosaic(BBSSettings.lastViewMosaic.get());
    }

    public UIDataPathList namesList()
    {
        return this.namesList;
    }

    public boolean canDupe()
    {
        return this.canDupe;
    }

    public boolean canRename()
    {
        return this.canRename;
    }

    public boolean canRemove()
    {
        return this.canRemove;
    }

    public boolean isMosaic()
    {
        return this.mosaic.isVisible();
    }

    public void setMosaic(boolean mosaic)
    {
        BBSSettings.lastViewMosaic.set(mosaic);

        /* Home defaults to mosaic; ListingViewMode speaks in "show list" terms */
        ListingViewMode.setList(!mosaic, this.names, this.mosaic, this.viewMode,
            this::refreshMosaic, this.host::resizeScreen);
    }

    /** Rebuild the tiles from whatever the list currently holds, filter included. */
    public void refreshMosaic()
    {
        this.mosaic.removeAll();

        for (DataPath path : this.namesList.getVisibleList())
        {
            ContentType type = this.host.typeOf(path);
            String filmLockId = type == ContentType.FILMS && !path.folder ? this.host.localOf(path.toString()) : null;

            this.mosaic.add(new UIAssetTile(path, this.host.getIconFor(path), this.selection::contains,
                this.namesList::setCurrent, (picked) -> this.host.openData(picked))
                .filmThumbnail(type == ContentType.FILMS ? type.getRepository() : null, path.toString())
                .filmLock(filmLockId));
        }

        this.mosaic.resize();
    }

    public void resetFilters()
    {
        this.search.setText("");
        this.names.filter("", true);
        this.namesList.deselect();
    }

    public void filter(String str)
    {
        this.names.filter(str == null ? "" : str, false);

        if (this.isMosaic())
        {
            this.refreshMosaic();
        }
    }

    /**
     * Refresh what the action rows may do, and the selection the tiles test against.
     *
     * <p>Runs once a frame from the backdrop pass, which draws before the card, so
     * every row and tile below sees the same answer.</p>
     */
    public void updateSelection()
    {
        this.selection.clear();

        boolean canDupe = false;

        for (DataPath path : this.namesList.getCurrent())
        {
            if (!isSelectable(path))
            {
                continue;
            }

            this.selection.add(path);

            canDupe |= !path.folder;
        }

        boolean editable = true;

        for (DataPath path : this.selection)
        {
            String full = path.toString();

            if (this.host.typeOf(path) == ContentType.FILMS
                && !AssetLockUi.isFilmEditableInList(this.host.localOf(full), path.folder))
            {
                editable = false;

                break;
            }
        }

        this.canDupe = canDupe;
        this.canRename = this.selection.size() == 1 && editable;
        this.canRemove = !this.selection.isEmpty() && editable;
    }

    public List<DataPath> snapshotSelected()
    {
        List<DataPath> selected = new ArrayList<>();

        for (DataPath path : this.namesList.getCurrent())
        {
            if (isSelectable(path))
            {
                selected.add(path);
            }
        }

        return selected;
    }

    public List<DataPath> snapshotSelectedFiles()
    {
        ArrayList<DataPath> files = new ArrayList<>();

        for (DataPath dataPath : this.snapshotSelected())
        {
            if (!dataPath.folder)
            {
                files.add(dataPath);
            }
        }

        return files;
    }

    /** The entry under the cursor, in whichever view of the trail is up. */
    DataPath hoveredEntry(UIContext context)
    {
        if (this.isMosaic())
        {
            for (UIAssetTile tile : this.mosaic.getChildren(UIAssetTile.class))
            {
                if (tile.area.isInside(context))
                {
                    return tile.getPath();
                }
            }

            return null;
        }

        if (!this.namesList.area.isInside(context))
        {
            return null;
        }

        int row = this.namesList.getHoveredIndex(context);
        List<DataPath> visible = this.namesList.getVisibleList();

        return row >= 0 && row < visible.size() ? visible.get(row) : null;
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        /* Two menus, by what the click landed on: bringing a project in answers
         * "there is nothing here", and has no business on top of an entry */
        List<DataPath> selected = this.snapshotSelected();

        if (selected.isEmpty())
        {
            try
            {
                for (ContentType type : this.host.getTypes())
                {
                    if (!type.canDuplicate())
                    {
                        continue;
                    }
                    MapType data = Window.getClipboardMap("_ContentType_" + type.getId());

                    if (data != null)
                    {
                        menu.action(Icons.PASTE, UIKeys.PANELS_CONTEXT_PASTE, () -> this.host.paste(type, data));

                        break;
                    }
                }
            }
            catch (Exception e)
            {}

            return;
        }

        if (this.host.canRename()) menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, this.host::renameSelected);
        if (this.host.canDupe()) menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this.host::dupeSelected);
        if (this.host.canRemove()) menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this.host::removeSelected);

        if (selected.size() == 1 && AssetLockClient.canManage())
        {
            DataPath one = selected.get(0);
            String full = one.toString();

            if (!one.folder && this.host.typeOf(one) == ContentType.FILMS)
            {
                String filmId = this.host.localOf(full);

                menu.action(Icons.LOCKED, AssetLockUi.lockActionLabel(AssetLockType.FILM),
                    () -> AssetLockUi.openMenu(this.host.getContext(), AssetLockType.FILM, filmId));
            }
        }

        /* Taking a project off the trail is not deleting it, and the two sit next
         * to each other here, so they are worded well apart */
        menu.action(Icons.CLOSE, UIKeys.SELECTION_FORGET, this.host::forgetSelected);
    }

    private boolean canUseListKeybinds()
    {
        UIContext context = this.host.getContext();

        if (!this.host.isScreenVisible() || context == null)
        {
            return false;
        }

        return this.namesList.area.isInside(context) || this.namesList.isSelected();
    }

    /** ".." is the row that walks back up a folder, not something you can act on. */
    private static boolean isSelectable(DataPath path)
    {
        return path != null && (!path.folder || !"..".equals(path.getLast()));
    }

    /**
     * Wiring for open / icons / CRUD callbacks used by the listing chrome.
     */
    public interface Host
    {
        /** What a listed path belongs to: a file carries it, a folder is looked up. */
        default ContentType typeOf(DataPath path)
        {
            return null;
        }

        default String localOf(String path)
        {
            return path;
        }

        UIContext getContext();

        boolean isScreenVisible();

        void resizeScreen();

        void openData(DataPath path);

        Icon getFileIcon();

        Icon getIconFor(DataPath path);

        List<ContentType> getTypes();

        void paste(ContentType type, MapType data);

        boolean canRename();

        boolean canDupe();

        boolean canRemove();

        void renameSelected();

        void dupeSelected();

        void removeSelected();

        void forgetSelected();
    }
}
