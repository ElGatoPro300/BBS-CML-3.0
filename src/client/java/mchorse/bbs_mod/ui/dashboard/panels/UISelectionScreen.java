package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionActionsColumn;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionCrudController;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionCrudHost;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionLayout;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionSection;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Banners;
import mchorse.bbs_mod.ui.utils.RecentProjects;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.List;

/**
 * Home selection orchestrator: wires listing, banner, actions column and CRUD.
 *
 * <p>Heavy create/rename/dupe/delete logic lives in {@link SelectionCrudController};
 * the left column chrome is mounted by {@link SelectionActionsColumn}.</p>
 */
public class UISelectionScreen<T extends ValueGroup> extends UIElement implements SelectionCrudHost<T>, SelectionActionsColumn.Host
{
    private static final int CARD_W = 484;
    /**
     * Every banner in the CML-NEWS repository is 1000x216, so the strip is sized once to
     * that ratio at CARD_W. Fixed on purpose: deriving it per image made the whole card
     * relayout whenever the rotation swapped to a different render.
     */
    private static final int BANNER_H = Math.round(CARD_W / 4.63F);
    private static final int TILE_GAP = 6;
    /** Strength of the primary colour wash laid over every surface in colored mode. */
    private static final int SURFACE_WASH = Colors.A6;
    /** Reach of the shadow the card casts onto the backdrop either side of it. */
    private static final int CARD_SHADOW = 16;
    private static final int ICON_GAP = 4;
    private static final int CREDIT_MARGIN = 6;
    /** How far the banner's glow falls off into the card below it. */
    private static final int GLOW_FALLOFF = 14;
    private static final int SEARCH_ICON_W = 16;
    /** Heading flush under the banner, then the search row, then the list. */
    private static final int SEARCH_Y = SelectionLayout.SECTION_H + SelectionLayout.HEADER_MARGIN;
    private static final int LIST_Y = SEARCH_Y + SelectionLayout.ROW_H + SelectionLayout.HEADER_MARGIN;

    protected final UIDataDashboardPanel<T> panel;
    protected final UIElement card;
    protected final UIElement banner;
    protected final UIElement actions;
    protected final UIElement recent;
    protected final UIElement listWrap;
    protected final UIIcon viewMode;
    protected final UIScrollView mosaic;
    protected final UITextbox search;

    private boolean canDupe;
    private final SelectionCrudController<T> crud;
    /** Type of every entry that exists, rebuilt with each listing. */
    private Map<String, ContentType> typeByPath = new HashMap<>();
    /**
     * Every project id in every type this home browses.
     *
     * <p>The home lists the recent trail rather than the repositories, but making,
     * renaming and duplicating still have to know what is already taken, and the trail
     * is only a handful of what is there.</p>
     */
    private final Set<String> known = new HashSet<>();
    private boolean canRename;
    private boolean canRemove;
    /** Selection as of this frame, reused so the render pass allocates nothing. */
    private final List<DataPath> selection = new ArrayList<>();
    /** Author the banner credit was last built for, so it is formatted once per banner. */
    private String creditAuthor;
    private String credit;
    private final ScrollFade listFade = new ScrollFade();
    private final UIHomeBackground background = new UIHomeBackground();
    protected final UISearchList<DataPath> names;
    protected final UIDataPathList namesList;

    public UISelectionScreen(UIDataDashboardPanel<T> panel)
    {
        this.panel = panel;
        this.crud = new SelectionCrudController<>(this);

        this.card = new UIElement();
        this.card.relative(this).xy(0.5F, 0.5F).w(CARD_W).h(1F, -32).anchor(0.5F, 0.5F);

        this.banner = new UIElement();
        this.listWrap = new UIRecentListing();

        this.banner.relative(this.card).xy(0, 0).w(1F).h(BANNER_H);

        /* Actions down the left, recent files filling the rest */
        this.actions = new UIElement();
        this.actions.relative(this.card).xy(0, BANNER_H).w(SelectionLayout.ACTIONS_W).h(1F, -BANNER_H);
        this.actions.column(0).vertical().stretch().height(SelectionLayout.ROW_H);

        this.recent = new UIElement();
        this.recent.relative(this.card).xy(SelectionLayout.ACTIONS_W, BANNER_H).w(1F, -SelectionLayout.ACTIONS_W).h(1F, -BANNER_H);

        this.listWrap.relative(this.recent)
            .xy(SelectionLayout.PADDING, LIST_Y)
            .w(1F, -SelectionLayout.PADDING * 2)
            .h(1F, -(LIST_Y + SelectionLayout.PADDING));

        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setMosaic(!this.isMosaic()));
        /* Panels can still contribute their own buttons; they sit by the view toggle */
        this.viewMode.wh(SelectionLayout.ICON_SIZE, SelectionLayout.ICON_SIZE);
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.LEFT);
        this.viewMode.relative(this.recent)
            .x(1F, -SelectionLayout.PADDING).y(SEARCH_Y)
            .wh(SelectionLayout.ICON_SIZE, SelectionLayout.ROW_H)
            .anchor(1F, 0F);

        this.names = new UISearchList<>(new UIDataPathList((list) -> this.openData(list.get(0).toString())));
        this.names.full(this.listWrap);
        /* The shared bar above owns filtering, so the list keeps its own box hidden */
        this.names.search.setVisible(false);
        this.names.list.relative(this.names).set(0, 0, 0, 0).w(1F).h(1F);

        this.search = new UITextbox((str) -> this.filter(str));
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.noBorder().background(false);
        this.search.relative(this.recent)
            .x(SelectionLayout.PADDING + SEARCH_ICON_W).y(SEARCH_Y)
            .w(1F, -(SelectionLayout.PADDING * 2 + SelectionLayout.ICON_SIZE + ICON_GAP + SEARCH_ICON_W))
            .h(SelectionLayout.ROW_H);
        this.namesList = (UIDataPathList) this.names.list;
        /* A trail of projects in the order they were opened, not a tree to walk: a
         * recent project two folders down belongs here as itself */
        this.namesList.flat();
        this.namesList.multi();
        this.namesList.openOnSingleClick(false);
        this.namesList.setFileIcon(this.getFileIcon());
        this.namesList.setFileIconProvider(this::getIconFor);
        this.names.label(UIKeys.GENERAL_SEARCH);
        /* On the pane rather than on the rows: the mosaic hides the rows entirely, and
         * a hidden element is handed no events, so the menu went with them */
        this.listWrap.context((menu) ->
        {
            /* Two menus, by what the click landed on: bringing a project in answers
             * "there is nothing here", and has no business on top of an entry */
            if (this.getSelected().isEmpty())
            {
                try
                {
                    for (ContentType type : this.getTypes())
                    {
                        MapType data = Window.getClipboardMap("_ContentType_" + type.getId());

                        if (data != null)
                        {
                            menu.action(Icons.PASTE, UIKeys.PANELS_CONTEXT_PASTE, () ->
                            {
                                this.crud.paste(type, data);
                            });

                            break;
                        }
                    }
                }
                catch (Exception e)
                {}

                return;
            }

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, this.crud::renameSelected);
            menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this.crud::dupeSelected);
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this.crud::removeSelected);
            /* Taking a project off the trail is not deleting it, and the two sit next
             * to each other here, so they are worded well apart */
            menu.action(Icons.CLOSE, UIKeys.SELECTION_FORGET, this.crud::forgetSelected);
        });

        this.namesList.keys().register(Keys.DELETE, this.crud::removeSelected).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.GENERAL_RENAME, GLFW.GLFW_KEY_F2), this.crud::renameSelected).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.PANELS_CONTEXT_OPEN, GLFW.GLFW_KEY_ENTER), this.namesList::activateSelection).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT_CONTROL), this.namesList::selectAll).active(this::canUseListKeybinds);

        this.mosaic = new UIScrollView(ScrollDirection.VERTICAL);
        this.mosaic.full(this.listWrap);
        this.mosaic.scroll.scrollSpeed = UIAssetTile.H;
        /* Grid wraps the tiles into rows on its own, based on the pane's width */
        /* resizes(false) matters: Flex.getH gives a post resizer's height priority over
         * the element's own, so a grid left to resize makes the scroll view as tall as
         * its content, which leaves nothing to scroll and spills past the pane */
        this.mosaic.grid(TILE_GAP).scroll().resizes(false)
            .width(UIAssetTile.W).padding(TILE_GAP).height(UIAssetTile.H);

        /* The fade goes on last: it belongs over the tiles and rows, not under them */
        this.listWrap.add(new UIRenderable((ctx) -> this.renderListBackground(ctx, this.listWrap.area)),
            this.names, this.mosaic, new UIRenderable(this::renderListFade));

        SelectionActionsColumn.mount(this.actions, this);

        this.banner.add(new UIRenderable((ctx) -> this.renderBanner(ctx, this.banner.area)));
        this.card.add(new UIRenderable((ctx) -> this.renderCard(ctx, this.card.area)),
            this.banner, new UIRenderable((ctx) -> this.renderColumns(ctx, this.card.area)),
            this.actions, this.recent,
            new UIRenderable((ctx) -> this.renderBannerEdge(ctx, this.card.area)));
        /* Same bar as the actions column's headings, at the same y and height, so the
         * two read as one strip running across the card */
        SelectionSection recentHeading = new SelectionSection(UIKeys.SELECTION_RECENT, this::surface, () -> this.actions.area.ex());

        recentHeading.relative(this.recent).xy(0, 0).w(1F).h(SelectionLayout.SECTION_H);
        this.recent.add(recentHeading, new UIRenderable(this::renderSearch),
            this.search, this.viewMode, this.listWrap);
        this.add(new UIRenderable(this::renderBackdrop), this.card);

        /* Mosaic is the default; the list is the opt in */
        this.setMosaic(true);
    }

    /* ------------------------------------------------------------------ */
    /* Content routing. The unified home lists several content types in    */
    /* one flat listing, so every path based operation looks its type up   */
    /* first to find the repository and the panel that owns it.            */
    /* ------------------------------------------------------------------ */

    /** Content types this home browses. Single type screens stay exactly as they were. */
    @Override
    public List<ContentType> getTypes()
    {
        return Collections.singletonList(this.panel.getType());
    }

    @Override
    public boolean isUnified()
    {
        return this.getTypes().size() > 1;
    }

    /**
     * Which content type a listed path belongs to.
     *
     * <p>Everything is listed together rather than under a folder per type, so the type
     * cannot be read off the path. It is recorded per entry while the listing is built,
     * along with every ancestor folder so folder operations resolve too.</p>
     */
    @Override
    public ContentType typeOf(String path)
    {
        if (!this.isUnified())
        {
            return this.panel.getType();
        }

        String clean = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;

        return this.typeByPath.get(clean);
    }

    /** Paths are listed exactly as their repository stores them, so nothing to strip. */
    @Override
    public String localOf(String path)
    {
        return path;
    }

    /**
     * Rebuild the home's listing.
     *
     * <p>Every type is asked for its keys, but only to know what exists and which
     * repository owns it. What the home shows is the recent trail: browsing the
     * repositories themselves is the open window's job.</p>
     */
    @Override
    public void refresh()
    {
        List<ContentType> types = this.getTypes();
        Map<String, ContentType> owners = new HashMap<>();
        int[] remaining = {types.size()};

        for (ContentType type : types)
        {
            UIDataUtils.requestNames(type, (names) ->
            {
                for (String name : names)
                {
                    /* Folders come back with a trailing slash and are nothing to open */
                    if (!name.endsWith("/"))
                    {
                        owners.putIfAbsent(name, type);
                    }
                }

                remaining[0] -= 1;

                if (remaining[0] <= 0)
                {
                    this.typeByPath = owners;

                    this.known.clear();
                    this.known.addAll(owners.keySet());
                    this.fillRecent();
                }
            });
        }
    }

    /** The trail, newest first, minus anything that is no longer there to open. */
    private void fillRecent()
    {
        List<ContentType> types = this.getTypes();
        List<String> recent = new ArrayList<>();

        for (RecentProjects.Entry entry : RecentProjects.get())
        {
            if (types.contains(entry.type()) && this.known.contains(entry.id()))
            {
                recent.add(entry.id());
                /* The trail knows which repository it came from; trust it over the
                 * listing, where two types can hold the same id */
                this.typeByPath.put(entry.id(), entry.type());
            }
        }

        this.namesList.fill(recent);
        this.namesList.deselect();

        if (this.isMosaic())
        {
            this.refreshMosaic();
        }
    }

    /** Resolve which repository a listed path came from and hand it to the dashboard. */
    protected void openData(String path)
    {
        this.panel.dashboard.openProject(this.typeOf(path), this.localOf(path));
    }

    /** The icon an entry shows: folders stay folders, files follow their content type. */
    protected Icon getIconFor(DataPath path)
    {
        if (path.folder)
        {
            return Icons.FOLDER;
        }

        if (this.isUnified())
        {
            ContentType type = this.typeOf(path.toString());

            if (type != null)
            {
                return this.getTypeIcon(type);
            }
        }

        return this.getFileIcon();
    }

    @Override
    public IKey getTypeLabel(ContentType type)
    {
        if (type == ContentType.FILMS) return UIKeys.FILM_TITLE;
        if (type == ContentType.PARTICLES) return UIKeys.PANELS_PARTICLES;

        return IKey.raw(type.getId());
    }

    @Override
    public Icon getTypeIcon(ContentType type)
    {
        if (type == ContentType.FILMS) return Icons.FILM;
        if (type == ContentType.PARTICLES) return Icons.PARTICLE;

        return this.getFileIcon();
    }

    public boolean isMosaic()
    {
        return this.mosaic.isVisible();
    }

    public void setMosaic(boolean mosaic)
    {
        this.mosaic.setVisible(mosaic);
        this.names.setVisible(!mosaic);
        this.viewMode.both(mosaic ? Icons.LIST : Icons.GALLERY);

        if (mosaic)
        {
            this.refreshMosaic();
        }

        this.resize();
    }

    /** Rebuild the tiles from whatever the list currently holds, filter included. */
    private void refreshMosaic()
    {
        this.mosaic.removeAll();

        for (DataPath path : this.namesList.getVisibleList())
        {
            this.mosaic.add(new UIAssetTile(path, this.getIconFor(path), this.selection::contains,
                this.namesList::setCurrent, (picked) -> this.openData(picked.toString())));
        }

        this.mosaic.resize();
    }

    @Override
    public void setVisible(boolean visible)
    {
        boolean wasVisible = this.isVisible();

        super.setVisible(visible);

        if (visible && !wasVisible)
        {
            this.search.setText("");
            this.names.filter("", true);
            this.namesList.deselect();
            this.refresh();
        }
    }

    public void fillNames(Collection<String> names)
    {
        /* Panels push their own type's names after an operation, but the home lists the
         * trail rather than one repository, so it goes and reads everything again */
        this.refresh();
    }

    private void filter(String str)
    {
        this.names.filter(str == null ? "" : str, false);

        if (this.isMosaic())
        {
            this.refreshMosaic();
        }
    }

    @Override
    public IKey getHeaderTitle()
    {
        return this.panel.getTitle();
    }

    @Override
    public Icon getFileIcon()
    {
        return Icons.FOLDER;
    }

    protected Link getBannerTexture()
    {
        Banners.Banner banner = Banners.get();

        return banner == null ? null : banner.link;
    }

    /** Who made the artwork currently on the banner, or null to credit nobody. */
    protected String getBannerAuthor()
    {
        /* Swap the credit at the midpoint of the cross fade, whichever image is winning */
        Banners.Banner banner = Banners.getFade() < 0.5F ? Banners.getPrevious() : Banners.get();

        return banner == null ? null : banner.author;
    }

    /** Banner being faded out, drawn underneath the current one during a transition. */
    protected Link getPreviousBannerTexture()
    {
        Banners.Banner banner = Banners.getPrevious();

        return banner == null ? null : banner.link;
    }

    /** How opaque the current banner is, 0 to 1. */
    protected float getBannerFade()
    {
        return Banners.getFade();
    }

    @Override
    public void onDuplicateData(T data)
    {}

    private boolean canUseListKeybinds()
    {
        UIContext context = this.getContext();

        if (!this.isVisible() || context == null)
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
     * A snapshot of the selection for the action callbacks, which delete and rename as
     * they iterate and so cannot walk the live buffer {@link mchorse.bbs_mod.ui.framework.elements.input.list.UIList#getCurrent()} hands
     * back. The render path uses the cached {@link #selection} instead.
     */
    private List<DataPath> getSelected()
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

    private List<DataPath> getSelectedFiles()
    {
        ArrayList<DataPath> files = new ArrayList<>();

        for (DataPath dataPath : this.getSelected())
        {
            if (!dataPath.folder)
            {
                files.add(dataPath);
            }
        }

        return files;
    }

    /**
     * Refresh what the action rows may do, and the selection the tiles test against.
     *
     * <p>Runs once a frame from {@link #renderBackdrop}, which draws before the card, so
     * every row and tile below sees the same answer. Fills a field rather than returning
     * a list: this is the render path, and it used to allocate one per frame.</p>
     */
    private void updateSelection()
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

        this.canDupe = canDupe;
        this.canRename = this.selection.size() == 1;
        this.canRemove = !this.selection.isEmpty();
    }

    /* ------------------------------------------------------------------ */
    /* CRUD facade — public API preserved for Open Asset / menu bar.       */
    /* ------------------------------------------------------------------ */

    @Override
    public void addTyped(ContentType type)
    {
        this.crud.addTyped(type);
    }

    public void addTyped(ContentType type, DataPath folder)
    {
        this.crud.addTyped(type, folder);
    }

    /** Copy a project. See {@link #renameFolder} for why this is reachable from outside. */
    public void dupeData(ContentType type, String from, String to, Runnable done)
    {
        this.crud.dupeData(type, from, to, done);
    }

    /**
     * Rename a folder in a repository.
     *
     * <p>Public, and told its type rather than looking one up, because the open window
     * browses the same repositories this home lists. Everything that has to happen
     * alongside the rename - the editor holding something inside the folder, the panel
     * that owns it - belongs in one place rather than being written out again there.</p>
     */
    public void renameFolder(ContentType type, String from, String to, Runnable done)
    {
        this.crud.renameFolder(type, from, to, done);
    }

    /** Rename a project, with everything that hangs off it. See {@link #renameFolder}. */
    public void renameData(ContentType type, String from, String to, Runnable done)
    {
        this.crud.renameData(type, from, to, done);
    }

    @Override
    public UIDashboard getDashboard()
    {
        return this.panel.dashboard;
    }

    @Override
    public boolean canDupe()
    {
        return this.canDupe;
    }

    @Override
    public boolean canRename()
    {
        return this.canRename;
    }

    @Override
    public boolean canRemove()
    {
        return this.canRemove;
    }

    @Override
    public void dupeSelected()
    {
        this.crud.dupeSelected();
    }

    @Override
    public void renameSelected()
    {
        this.crud.renameSelected();
    }

    @Override
    public void removeSelected()
    {
        this.crud.removeSelected();
    }

    @Override
    public void addData()
    {
        this.crud.addData();
    }

    @Override
    public void openPanel(Class<? extends UIDashboardPanel> type)
    {
        UIDashboardPanel target = this.panel.dashboard.getPanel(type);

        if (target != null)
        {
            this.panel.dashboard.setPanel(target);
        }
    }

    @Override
    public void paintSurface(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        this.surface(context, x1, y1, x2, y2, neutral);
    }

    @Override
    public UIDataPathList namesList()
    {
        return this.namesList;
    }

    @Override
    public UIDataDashboardPanel<T> panel()
    {
        return this.panel;
    }

    @Override
    public boolean exists(String id)
    {
        return this.known.contains(id);
    }

    @Override
    public List<DataPath> snapshotSelected()
    {
        return this.getSelected();
    }

    @Override
    public List<DataPath> snapshotSelectedFiles()
    {
        return this.getSelectedFiles();
    }

    /**
     * The pane both views of the trail live in.
     *
     * <p>The rows pick whatever a right click lands on themselves, but the tiles let a
     * right click through so it can reach this menu at all, which leaves the menu
     * offering to act on whatever was picked last.</p>
     */
    private class UIRecentListing extends UIElement
    {
        /**
         * Reached only when neither view took the click, which means it landed on the
         * pane itself rather than on an entry: let go of whatever was picked.
         */
        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context))
            {
                UISelectionScreen.this.namesList.deselect();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected boolean mouseClickedContextMenu(UIContext context)
        {
            if (context.mouseButton == 1 && this.area.isInside(context))
            {
                UIDataPathList names = UISelectionScreen.this.namesList;
                DataPath path = UISelectionScreen.this.hoveredEntry(context);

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

    /** The entry under the cursor, in whichever view of the trail is up. */
    private DataPath hoveredEntry(UIContext context)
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

    /**
     * Paint one of the card's surfaces.
     *
     * <p>The home keeps its neutral blue gray tones in colored mode and takes the primary
     * colour as a faint wash over them, rather than swapping the tone out for a tinted
     * one the way {@link BBSSettings#surfaceTone} does. That wash is the whole of the
     * colouring here, as it was at the start of the project.</p>
     */
    private void surface(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        int color = Colors.A100 | (neutral & Colors.RGB);
        int wash = BBSSettings.surfaceWash(SURFACE_WASH);

        context.batcher.box(x1, y1, x2, y2, color);

        if (wash != 0)
        {
            context.batcher.box(x1, y1, x2, y2, wash);
        }
    }

    /**
     * Runs after this panel's own area is known and before the card lays itself out.
     *
     * <p>The card is a fixed width, but a small window or a large UI scale can leave
     * less room than that. Held at CARD_W it overhangs the panel, and the mosaic, which
     * wraps to the width of the pane it is given, lays its tiles out past the edge.</p>
     */
    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        int marginY = this.area.h > 400 ? 16 : (this.area.h > 260 ? 8 : 0);
        this.card.getFlex().h.offset = -marginY * 2;
        this.card.getFlex().w.offset = Math.min(CARD_W, this.area.w);
    }

    private void renderBackdrop(UIContext context)
    {
        this.updateSelection();
        this.background.render(context, this.area);
    }

    private void renderCard(UIContext context, Area area)
    {
        /* Cast onto the backdrop with seamlessly connected mitered corners */
        context.batcher.dropShadow(area.x, area.y, area.ex(), area.ey(), CARD_SHADOW, Colors.A50, 0);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            this.surface(context, area.x, area.y, area.ex(), area.ey(), BBSSettings.SURFACE_LIGHT);
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(BBSSettings.SURFACE_LIGHT));
    }

    /** The search field's chrome, drawn around both the icon and the text area. */
    private void renderSearch(UIContext context)
    {
        Area a = this.search.area;
        int x = a.x - SEARCH_ICON_W;

        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(x, a.y, a.ex(), a.ey(), 0x2e000000);
        }
        else
        {
            this.surface(context, x, a.y, a.ex(), a.ey(), BBSSettings.SURFACE_DARKEST);
        }

        context.batcher.outline(x, a.y, a.ex(), a.ey(),
            this.search.isFocused() ? BBSSettings.primaryColor(Colors.A100) : BBSSettings.outlineFor(BBSSettings.SURFACE_DARKEST));
        context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), x + 4, a.my(), 0F, 0.5F);
    }

    private void renderListBackground(UIContext context, Area area)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), 0x20000000);
        }
        else
        {
            this.surface(context, area.x, area.y, area.ex(), area.ey(), BBSSettings.SURFACE_DARK);
        }

        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(BBSSettings.SURFACE_DARK));
    }

    /** Whichever view of the project list is up gets the fade over its edges. */
    private void renderListFade(UIContext context)
    {
        if (this.isMosaic())
        {
            this.listFade.render(context, this.mosaic.area, this.mosaic.scroll);
        }
        else
        {
            this.listFade.render(context, this.namesList.area, this.namesList.scroll);
        }
    }

    private void renderColumns(UIContext context, Area area)
    {
        int y = area.y + BANNER_H;
        int ey = area.ey() - 1;

        /* Inset by the frame, or this ground paints over the card's own outline */
        if (BBSSettings.isSurfaceBlur())
        {
            context.batcher.box(area.x + 1, y, area.ex() - 1, ey, 0x20000000);
        }
        else
        {
            this.surface(context, area.x + 1, y, area.ex() - 1, ey, BBSSettings.SURFACE_DARKEST);
        }

        /* Down to the card's floor rather than the actions column's, which the column
         * resizer shortens to fit its rows and leaves the seam hanging */
        context.batcher.box(this.actions.area.ex(), y, this.actions.area.ex() + 1, ey,
            BBSSettings.outlineFor(BBSSettings.SURFACE_DARKEST));
    }

    /**
     * The banner's edge: a hairline in the primary colour and the glow falling off below
     * it. Drawn over everything the card holds rather than under it, so the glow washes
     * across the column headings and blends them into the banner instead of being cut
     * off by the first opaque surface underneath.
     */
    private void renderBannerEdge(UIContext context, Area area)
    {
        int highlight = BBSSettings.primaryColor.get();
        int y = area.y + BANNER_H;

        context.batcher.box(area.x, y, area.ex(), y + 1, Colors.A100 | highlight);
        context.batcher.gradientVBox(area.x, y + 1, area.ex(), y + GLOW_FALLOFF, Colors.A25 | highlight, 0);
    }

    private void renderBanner(UIContext context, Area area)
    {
        int color = BBSSettings.primaryColor.get();
        float fade = this.getBannerFade();

        /* Under a second per transition, so the second draw is only ever momentary */
        if (fade < 1F)
        {
            this.renderBannerImage(context, area, this.getPreviousBannerTexture(), 1F);
        }

        this.renderBannerImage(context, area, this.getBannerTexture(), fade);

        context.batcher.gradientVBox(area.x, area.y, area.ex(), area.ey(), Colors.A6, Colors.A50 | color);

        String author = this.getBannerAuthor();

        if (author != null && !author.isEmpty())
        {
            if (!author.equals(this.creditAuthor))
            {
                this.creditAuthor = author;
                this.credit = UIKeys.BANNER_CREDIT.format(author).get();
            }

            FontRenderer font = context.batcher.getFont();

            context.batcher.textCard(this.credit,
                area.ex() - CREDIT_MARGIN - font.getWidth(this.credit),
                area.ey() - CREDIT_MARGIN - font.getHeight(),
                Colors.WHITE, Colors.A75);
        }
    }

    private void renderBannerImage(UIContext context, Area area, Link bannerLink, float alpha)
    {
        if (bannerLink == null || alpha <= 0F)
        {
            return;
        }

        Texture texture = BBSModClient.getTextures().getTexture(bannerLink);

        if (texture == null)
        {
            return;
        }

        float texW = texture.width;
        float texH = texture.height;
        float texAspect = texW / texH;
        float areaAspect = area.w / (float) area.h;

        /* Cover, not stretch: crop the axis the banner has to spare and centre the rest */
        float u1 = 0;
        float u2 = texW;
        float v1 = 0;
        float v2 = texH;

        if (areaAspect > texAspect)
        {
            float cropH = texW / areaAspect;

            v1 = (texH - cropH) * 0.5F;
            v2 = v1 + cropH;
        }
        else
        {
            float cropW = texH * areaAspect;

            u1 = (texW - cropW) * 0.5F;
            u2 = u1 + cropW;
        }

        context.batcher.texturedBox(texture, Colors.setA(Colors.WHITE, alpha),
            area.x, area.y, area.w, area.h, u1, v1, u2, v2, texture.width, texture.height);
    }
}
