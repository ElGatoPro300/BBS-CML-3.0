package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.listing.ListingViewMode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.resizers.layout.GridResizer;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * Main-column listing: search, mosaic/list toggle, path list, tiles and fade.
 */
public class OpenAssetListingView
{
    private final Host host;
    private final OpenAssetChrome chrome;
    private final OpenAssetDragController drag;

    private final UIElement listWrap;
    private final UITextbox search;
    private final UIIcon viewMode;
    private final OpenAssetBandedPathList names;
    private final OpenAssetMosaic mosaic;
    private final GridResizer grid;
    private final ScrollFade fade = new ScrollFade();
    private boolean list;
    private UIIcon searchButton;

    public OpenAssetListingView(Host host, OpenAssetChrome chrome, OpenAssetDragController drag)
    {
        this.host = host;
        this.chrome = chrome;
        this.drag = drag;

        this.names = new OpenAssetBandedPathList((paths) -> this.refreshMosaic());
        this.names.openOnSingleClick(false);
        this.names.multi();
        this.names.setFilmBadgeIdProvider((p) -> this.host.source().thumbnailRepository() != null ? p.toString() : null);

        this.listWrap = new OpenAssetListingPane(drag, this.names);
        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setList(!this.list));
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.BOTTOM);

        this.search = new UITextbox(this::filter);
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.noBorder().background(false);

        this.mosaic = new OpenAssetMosaic();
        this.mosaic.scroll.scrollSpeed = OpenAssetLayout.TILE_H;
        this.grid = this.mosaic.grid(OpenAssetLayout.TILE_GAP);
        this.grid.scroll().resizes(false).padding(OpenAssetLayout.TILE_GAP).height(OpenAssetLayout.TILE_H);
        this.mosaic.bindGrid(this.grid);

        this.listWrap.context(this::fillContextMenu);
    }

    public void mount(UIElement main, UIIcon searchButton)
    {
        this.searchButton = searchButton;
        int searchX = OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H + OpenAssetLayout.GAP
            + OpenAssetLayout.CRUMB_W + OpenAssetLayout.GAP + OpenAssetLayout.SEARCH_ICON_W;

        this.viewMode.wh(OpenAssetLayout.ROW_H, OpenAssetLayout.ROW_H)
            .relative(main).x(1F, -OpenAssetLayout.PADDING).y(OpenAssetLayout.PADDING).anchor(1F, 0F);

        this.search.relative(main)
            .x(searchX).y(OpenAssetLayout.PADDING)
            .w(1F, -(searchX + OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H * 2 + OpenAssetLayout.GAP * 2))
            .h(OpenAssetLayout.ROW_H);

        searchButton.wh(OpenAssetLayout.SEARCH_ICON_W, OpenAssetLayout.ROW_H).relative(main)
            .x(searchX - OpenAssetLayout.SEARCH_ICON_W).y(OpenAssetLayout.PADDING);
        searchButton.iconColor(Colors.setA(Colors.WHITE, 0.5F)).hoverColor(Colors.WHITE);

        this.listWrap.relative(main)
            .xy(OpenAssetLayout.PADDING, OpenAssetLayout.PADDING * 2 + OpenAssetLayout.ROW_H)
            .w(1F, -OpenAssetLayout.PADDING * 2)
            .h(1F, -(OpenAssetLayout.PADDING * 3 + OpenAssetLayout.ROW_H));

        this.names.relative(this.listWrap).xy(1, 1).w(1F, -2).h(1F, -2);
        this.mosaic.full(this.listWrap);

        this.listWrap.add(new UIRenderable((ctx) -> this.chrome.renderListBackground(ctx, this.listWrap.area)),
            this.names, this.mosaic,
            new UIRenderable((ctx) -> this.chrome.renderFade(ctx, this.list, this.names, this.mosaic, this.fade)),
            new UIRenderable(this.drag::render));

        main.add(searchButton, this.search, this.viewMode, this.listWrap);
        this.setList(!BBSSettings.lastViewMosaic.get());
    }

    public void fitSearch(UIElement main)
    {
        int crumb = OpenAssetLayout.CRUMB_W;
        int searchX = OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H + OpenAssetLayout.GAP
            + crumb + OpenAssetLayout.GAP + OpenAssetLayout.SEARCH_ICON_W;

        this.search.x(searchX).minW(1);
        this.search.getFlex().w.offset = -(searchX + OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H * 2 + OpenAssetLayout.GAP * 2);
        this.searchButton.x(searchX - OpenAssetLayout.SEARCH_ICON_W);
    }

    public UITextbox search()
    {
        return this.search;
    }

    public OpenAssetBandedPathList names()
    {
        return this.names;
    }

    public UIScrollView mosaic()
    {
        return this.mosaic;
    }

    public boolean isListMode()
    {
        return this.list;
    }

    public void focusSearch(UIContext context)
    {
        if (context != null)
        {
            context.focus(this.search);
        }
    }

    /**
     * Re-request the listing and put it back where it was.
     *
     * <p>Filling drops to the root of the tree and clears the filter, so both the folder
     * to land in and the entry to pick out of it are named here rather than left to
     * whatever the listing happens to do.</p>
     */
    public void refresh(DataPath folder, DataPath select)
    {
        this.search.setText("");

        this.host.source().requestNames((names) ->
        {
            this.names.fill(names);

            if (folder != null)
            {
                this.names.goTo(folder);
            }

            if (select == null)
            {
                this.names.deselect();
            }
            else
            {
                this.names.setCurrent(select);
            }

            this.refreshMosaic();
        });
    }

    public void refreshHere()
    {
        this.refresh(this.names.getPath().copy(), null);
    }

    public void filter(String str)
    {
        this.names.filter(str == null ? "" : str);
        this.refreshMosaic();
    }

    public void refreshMosaic()
    {
        this.mosaic.removeAll();

        if (this.host.source() == null)
        {
            this.mosaic.resize();

            return;
        }

        boolean films = this.host.source().thumbnailRepository() != null;

        for (DataPath path : this.names.getVisibleList())
        {
            this.mosaic.add(new UIAssetTile(path, this.host.iconFor(path), OpenAssetLayout.TILE_H,
                (p) -> this.names.getCurrent().contains(p), this.names::pick, this::openEntry)
                .filmThumbnail(this.host.source().thumbnailRepository(), path.toString())
                .filmLock(films && !path.folder ? path.toString() : null));
        }

        this.mosaic.resize();
    }

    public void setList(boolean list)
    {
        this.list = list;
        BBSSettings.lastViewMosaic.set(!list);
        ListingViewMode.setList(list, this.names, this.mosaic, this.viewMode, this::refreshMosaic, this.host::resizeScreen);
    }

    public void openEntry(DataPath path)
    {
        if (path == null)
        {
            return;
        }

        if (path.folder)
        {
            /* The rows own folder walking, including the entry back up, so let them do
             * it and follow along rather than keeping a second idea of where we are */
            this.names.setCurrent(path);
            this.names.activateSelection();
            this.refreshMosaic();

            return;
        }

        this.host.source().open(path.toString());
    }

    public void goUp()
    {
        for (DataPath path : this.names.getList())
        {
            if (path.folder && "..".equals(path.getLast()))
            {
                this.openEntry(path);

                return;
            }
        }
    }

    public List<DataPath> getSelected()
    {
        List<DataPath> selected = new ArrayList<>();

        if (!this.host.source().canManage())
        {
            return selected;
        }

        for (DataPath path : this.names.getCurrent())
        {
            /* The row back up out of a folder is a way out, not a thing to act on */
            if (!"..".equals(path.getLast()))
            {
                selected.add(path.copy());
            }
        }

        return selected;
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        List<DataPath> selected = this.getSelected();

        if (selected.isEmpty())
        {
            Runnable creator = this.host.source().getCreator();

            if (creator != null)
            {
                menu.action(Icons.ADD, UIKeys.GENERAL_ADD, creator);
            }

            menu.action(Icons.FOLDER, UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE, this.host::addFolder);

            return;
        }

        if (!this.host.source().canManage())
        {
            return;
        }

        boolean films = this.host.source().thumbnailRepository() != null;
        boolean editable = true;

        if (films)
        {
            for (DataPath path : selected)
            {
                if (!AssetLockUi.isFilmEditableInList(path.toString(), path.folder))
                {
                    editable = false;

                    break;
                }
            }
        }

        for (DataPath path : selected)
        {
            editable &= this.host.source().canChange(path);
        }

        if (selected.size() == 1)
        {
            DataPath one = selected.get(0);

            if (editable)
            {
                menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, this.host::renameSelected);
            }

            if (!one.folder && this.host.source().canDuplicate())
            {
                menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this.host::dupeSelected);

                if (films && AssetLockClient.canManage())
                {
                    String filmId = one.toString();

                    menu.action(Icons.LOCKED, AssetLockUi.lockActionLabel(AssetLockType.FILM),
                        () -> AssetLockUi.openMenu(this.listWrap.getContext(), AssetLockType.FILM, filmId));
                }
            }
        }

        if (editable)
        {
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this.host::removeSelected);
        }
    }

    public interface Host
    {
        OpenAssetSource source();

        Icon iconFor(DataPath path);

        void resizeScreen();

        void addFolder();

        void renameSelected();

        void dupeSelected();

        void removeSelected();
    }
}
