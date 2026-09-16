package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIAddAssetOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Banners;
import mchorse.bbs_mod.ui.utils.RecentProjects;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public class UISelectionScreen<T extends ValueGroup> extends UIElement
{
    private static final int CARD_W = 484;
    /**
     * Every banner in the CML-NEWS repository is 1000x216, so the strip is sized once to
     * that ratio at CARD_W. Fixed on purpose: deriving it per image made the whole card
     * relayout whenever the rotation swapped to a different render.
     */
    private static final int BANNER_H = Math.round(CARD_W / 4.63F);
    /**
     * Left column holds the actions, the rest is the recent files browser. Sized so the
     * mosaic fits three tiles across: the list is left ACTIONS_W narrower than the card,
     * less its padding and the grid's, and three tiles plus two gaps have to fit in that.
     */
    private static final int ACTIONS_W = 146;
    private static final int ROW_H = 20;
    private static final int TILE_GAP = 6;
    private static final int SECTION_H = 22;
    /**
     * A step above the card's ground, so a heading reads as surface rather than a band.
     * Neutral tones only: they go through surfaceTone, which swaps in a factor of the
     * primary colour once the colored UI is on, the same as every other surface.
     */
    private static final int SECTION_BG = 0xff1e1e28;
    /** Strength of the primary colour wash laid over every surface in colored mode. */
    private static final int SURFACE_WASH = Colors.A6;
    /** Reach of the shadow the card casts onto the backdrop either side of it. */
    private static final int CARD_SHADOW = 16;
    private static final int PADDING = 10;
    private static final int HEADER_MARGIN = 6;
    private static final int ICON_GAP = 4;
    private static final int ICON_SIZE = 20;
    private static final int CREDIT_MARGIN = 6;
    /** One left edge for every heading and row in the card. */
    private static final int CONTENT_X = PADDING;
    /** How far the banner's glow falls off into the card below it. */
    private static final int GLOW_FALLOFF = 14;
    private static final int SEARCH_ICON_W = 16;
    /** Heading flush under the banner, then the search row, then the list. */
    private static final int SEARCH_Y = SECTION_H + HEADER_MARGIN;
    private static final int LIST_Y = SEARCH_Y + ROW_H + HEADER_MARGIN;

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
    /** Type of the last clipboard offer, so a paste cannot land in the wrong repository. */
    private ContentType pasteType;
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
    /** Type the next create targets, set by the New row that was clicked. */
    private ContentType createType;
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

        this.card = new UIElement();
        this.card.relative(this).xy(0.5F, 0.5F).w(CARD_W).h(1F, -32).anchor(0.5F, 0.5F);

        this.banner = new UIElement();
        this.listWrap = new UIRecentListing();

        this.banner.relative(this.card).xy(0, 0).w(1F).h(BANNER_H);

        /* Actions down the left, recent files filling the rest */
        this.actions = new UIElement();
        this.actions.relative(this.card).xy(0, BANNER_H).w(ACTIONS_W).h(1F, -BANNER_H);
        this.actions.column(0).vertical().stretch().height(ROW_H);

        this.recent = new UIElement();
        this.recent.relative(this.card).xy(ACTIONS_W, BANNER_H).w(1F, -ACTIONS_W).h(1F, -BANNER_H);

        this.listWrap.relative(this.recent)
            .xy(PADDING, LIST_Y)
            .w(1F, -PADDING * 2)
            .h(1F, -(LIST_Y + PADDING));

        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setMosaic(!this.isMosaic()));
        /* Panels can still contribute their own buttons; they sit by the view toggle */
        this.viewMode.wh(ICON_SIZE, ICON_SIZE);
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.LEFT);
        this.viewMode.relative(this.recent)
            .x(1F, -PADDING).y(SEARCH_Y)
            .wh(ICON_SIZE, ROW_H)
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
            .x(PADDING + SEARCH_ICON_W).y(SEARCH_Y)
            .w(1F, -(PADDING * 2 + ICON_SIZE + ICON_GAP + SEARCH_ICON_W))
            .h(ROW_H);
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
                                this.pasteType = type;
                                this.paste(data);
                            });

                            break;
                        }
                    }
                }
                catch (Exception e)
                {}

                return;
            }

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, this::renameSelected);
            menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this::dupeSelected);
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this::removeSelected);
            /* Taking a project off the trail is not deleting it, and the two sit next
             * to each other here, so they are worded well apart */
            menu.action(Icons.CLOSE, UIKeys.SELECTION_FORGET, this::forgetSelected);
        });

        this.namesList.keys().register(Keys.DELETE, this::removeSelected).active(this::canUseListKeybinds);
        this.namesList.keys().register(new KeyCombo(UIKeys.GENERAL_RENAME, GLFW.GLFW_KEY_F2), this::renameSelected).active(this::canUseListKeybinds);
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

        this.buildActions();

        this.banner.add(new UIRenderable((ctx) -> this.renderBanner(ctx, this.banner.area)));
        this.card.add(new UIRenderable((ctx) -> this.renderCard(ctx, this.card.area)),
            this.banner, new UIRenderable((ctx) -> this.renderColumns(ctx, this.card.area)),
            this.actions, this.recent,
            new UIRenderable((ctx) -> this.renderBannerEdge(ctx, this.card.area)));
        /* Same bar as the actions column's headings, at the same y and height, so the
         * two read as one strip running across the card */
        UISection recentHeading = new UISection(UIKeys.SELECTION_RECENT);

        recentHeading.relative(this.recent).xy(0, 0).w(1F).h(SECTION_H);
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
    public List<ContentType> getTypes()
    {
        return Collections.singletonList(this.panel.getType());
    }

    protected final boolean isUnified()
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
    protected ContentType typeOf(String path)
    {
        if (!this.isUnified())
        {
            return this.panel.getType();
        }

        String clean = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;

        return this.typeByPath.get(clean);
    }

    /** Paths are listed exactly as their repository stores them, so nothing to strip. */
    protected String localOf(String path)
    {
        return path;
    }

    /** The type a newly created project should belong to, chosen by its New row. */
    protected ContentType getCreateType()
    {
        return this.createType == null ? this.panel.getType() : this.createType;
    }

    private UIDataDashboardPanel panelOf(ContentType type)
    {
        return type.get(this.panel.dashboard);
    }

    /**
     * Rebuild the home's listing.
     *
     * <p>Every type is asked for its keys, but only to know what exists and which
     * repository owns it. What the home shows is the recent trail: browsing the
     * repositories themselves is the open window's job.</p>
     */
    protected void refresh()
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

    /** Whether a project by this id already exists, whether or not it is on the trail. */
    private boolean exists(String id)
    {
        return this.known.contains(id);
    }

    /** Resolve which repository a listed path came from and hand it to the dashboard. */
    protected void openData(String path)
    {
        this.panel.dashboard.openProject(this.typeOf(path), this.localOf(path));
    }

    private void focusPanel(UIDataDashboardPanel<?> target)
    {
        UIDashboard dashboard = this.panel.dashboard;

        if (dashboard.getPanels().panel != target)
        {
            dashboard.setPanel(target);
        }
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

    public IKey getTypeLabel(ContentType type)
    {
        if (type == ContentType.FILMS) return UIKeys.FILM_TITLE;
        if (type == ContentType.PARTICLES) return UIKeys.PANELS_PARTICLES;

        return IKey.raw(type.getId());
    }

    public Icon getTypeIcon(ContentType type)
    {
        if (type == ContentType.FILMS) return Icons.FILM;
        if (type == ContentType.PARTICLES) return Icons.PARTICLE;

        return this.getFileIcon();
    }

    /**
     * Actions down the left: things you can do to the selection, then things you can
     * make. Rows delegate to the same methods the old icon row used.
     */
    private void buildActions()
    {
        this.actions.add(new UISection(UIKeys.SELECTION_ACTIONS));
        this.actions.add(new UIActionRow(Icons.FOLDER, UIKeys.SELECTION_OPEN,
            this.panel.dashboard::openAsset, () -> true));
        this.actions.add(new UIActionRow(Icons.DUPE, UIKeys.GENERAL_DUPE, this::dupeSelected, () -> this.canDupe));
        this.actions.add(new UIActionRow(Icons.EDIT, UIKeys.GENERAL_RENAME, this::renameSelected, () -> this.canRename));
        this.actions.add(new UIActionRow(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this::removeSelected, () -> this.canRemove));

        this.actions.add(new UISection(UIKeys.SELECTION_NEW).marginTop(HEADER_MARGIN));

        if (this.isUnified())
        {
            for (ContentType type : this.getTypes())
            {
                this.actions.add(new UIActionRow(this.getTypeIcon(type), this.getTypeLabel(type),
                    () -> this.addTyped(type), () -> true));

                /* The model editor keeps no project list of its own, so it has no content
                 * type to come from and is placed by hand where the home lists it */
                if (type == ContentType.FILMS)
                {
                    this.actions.add(new UIActionRow(Icons.BLOCK, UIKeys.SELECTION_MODEL_EDITOR,
                        () -> this.openPanel(UIModelBlockPanel.class), () -> true));
                }
            }

        }
        else
        {
            this.actions.add(new UIActionRow(this.getFileIcon(), this.getHeaderTitle(), this::addData, () -> true));
        }

    }

    /** Prompt for a name and create a project of the given type, where this home is. */
    public void addTyped(ContentType type)
    {
        this.addTyped(type, this.namesList.getPath());
    }

    /**
     * The same, into a folder named by the caller.
     *
     * <p>The open window runs its own listing and can be somewhere else entirely, so
     * where a new project goes has to travel with the request rather than being read
     * off whichever folder this home was left sitting in.</p>
     */
    public void addTyped(ContentType type, DataPath folder)
    {
        DataPath into = folder.copy();

        /* Shift is the shortcut BBS has always had: no window, next free number */
        if (Window.isShiftPressed())
        {
            this.createNamed(type, this.getNextAutoId(into));

            return;
        }

        UIOverlay.addOverlay(this.getContext(),
            new UIAddAssetOverlayPanel(type, into, this::createNamed),
            UIAddAssetOverlayPanel.W, UIAddAssetOverlayPanel.H);
    }

    /** Make one, of a type the caller names rather than the one the home defaults to. */
    private void createNamed(ContentType type, String id)
    {
        this.createType = type;
        this.addNewData(id, null);
        this.createType = null;
    }

    /** Rows for editors that keep no project list: they just switch the dashboard over. */
    private void openPanel(Class<? extends UIDashboardPanel> type)
    {
        UIDashboardPanel target = this.panel.dashboard.getPanel(type);

        if (target != null)
        {
            this.panel.dashboard.setPanel(target);
        }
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

    protected IKey getHeaderTitle()
    {
        return this.panel.getTitle();
    }

    protected Icon getFileIcon()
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

    protected void onDuplicateData(T data)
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
     * they iterate and so cannot walk the live buffer {@link UIList#getCurrent()} hands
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

    /** Drop entries from the trail. The projects themselves stay where they are. */
    private void forgetSelected()
    {
        for (DataPath path : this.getSelected())
        {
            String id = path.toString();
            ContentType type = this.typeOf(id);

            if (type != null)
            {
                RecentProjects.remove(type, id);
            }
        }

        this.namesList.deselect();
        this.refresh();
    }

    private void addData()
    {
        if (Window.isShiftPressed())
        {
            this.addNewData(this.getNextAutoId(DataPath.EMPTY), null);
        }
        else
        {
            this.addNewData(null);
        }
    }

    /** The lowest number not taken in a folder: 1, then 2, then 3, as BBS always did. */
    private String getNextAutoId(DataPath folder)
    {
        int i = 1;

        while (true)
        {
            String candidate = folder.getChild(String.valueOf(i)).toString();

            if (!this.exists(candidate))
            {
                return candidate;
            }

            i += 1;

            if (i >= 10000)
            {
                return folder.getChild("afk").toString();
            }
        }
    }

    private void addNewData(MapType data)
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_ADD,
            UIKeys.PANELS_MODALS_ADD,
            (str) -> this.addNewData(this.namesList.getPath(str).toString(), data)
        );

        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void addNewData(String name, MapType mapType)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.exists(name))
        {
            return;
        }

        /* Creation is told its type by the row that started it, and a paste always
         * goes back to the repository it came from */
        ContentType type = mapType != null && this.pasteType != null ? this.pasteType : this.getCreateType();

        if (type == null)
        {
            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String local = this.localOf(name);

        /* Same ordering rule as openData: activate first, then load */
        this.focusPanel(target);
        target.save();

        ValueGroup data;

        if (mapType == null)
        {
            data = (ValueGroup) type.getRepository().create(local);
            target.fillDefaultData(data);
        }
        else
        {
            data = (ValueGroup) type.getRepository().create(local, mapType);
        }

        /* The new project opens in a tab of its own, Home stays put */
        int home = target.findHomeTab();

        if (home >= 0)
        {
            target.currentTab = home;
        }
        else
        {
            target.tabs.add(new DataTab(null));
            target.currentTab = target.tabs.size() - 1;
        }

        target.fill(data);
        target.save();
        this.refresh();
    }

    private void paste(MapType data)
    {
        this.addNewData(data);
    }

    private void dupeSelected()
    {
        List<DataPath> files = this.getSelectedFiles();

        if (files.isEmpty())
        {
            return;
        }

        if (files.size() == 1)
        {
            DataPath first = files.get(0);

            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.GENERAL_DUPE,
                UIKeys.PANELS_MODALS_DUPE,
                (str) -> this.dupeSelected(first.toString(), first.getParent().getChild(str).toString())
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.getContext(), panel);

            return;
        }

        int[] remaining = {files.size()};

        for (DataPath src : files)
        {
            String from = src.toString();
            String to = this.getNextDupeId(src);
            ContentType type = this.typeOf(from);

            if (type == null)
            {
                remaining[0] -= 1;

                continue;
            }

            type.getRepository().load(this.localOf(from), (data) ->
            {
                ValueGroup loaded = (ValueGroup) data;

                if (loaded != null)
                {
                    /* The hook is typed to this screen's own content, so it only runs
                     * for it; duplicating a foreign type must not hit the bridge cast */
                    if (type == this.panel.getType())
                    {
                        this.onDuplicateData((T) loaded);
                    }

                    type.getRepository().save(this.localOf(to), loaded.toData().asMap());
                }

                remaining[0] -= 1;

                if (remaining[0] <= 0)
                {
                    this.refresh();
                }
            });
        }
    }

    private String getNextDupeId(DataPath source)
    {
        String base = source.getLast();
        DataPath parent = source.getParent();
        String prefix = parent.strings.isEmpty() ? "" : parent.toString() + "/";

        String candidate = prefix + base + "_copy";
        int i = 2;

        while (this.exists(candidate))
        {
            candidate = prefix + base + "_copy" + i;
            i += 1;
        }

        return candidate;
    }

    private void dupeSelected(String from, String to)
    {
        if (to.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.exists(to))
        {
            return;
        }

        this.dupeData(this.typeOf(from), from, to, this::refresh);
    }

    /** Copy a project. See {@link #renameFolder} for why this is reachable from outside. */
    public void dupeData(ContentType type, String from, String to, Runnable done)
    {
        if (type == null)
        {
            return;
        }

        type.getRepository().load(this.localOf(from), (data) ->
        {
            ValueGroup loaded = (ValueGroup) data;

            if (loaded != null)
            {
                /* The hook is typed to this screen's own content, so it only runs for
                 * it; duplicating a foreign type must not hit the bridge cast */
                if (type == this.panel.getType())
                {
                    this.onDuplicateData((T) loaded);
                }

                type.getRepository().save(this.localOf(to), loaded.toData().asMap());
            }

            if (done != null)
            {
                done.run();
            }
        });
    }

    private void renameSelected()
    {
        List<DataPath> selected = this.getSelected();

        if (selected.size() != 1)
        {
            return;
        }

        DataPath first = selected.get(0);

        if (first.folder)
        {
            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.PANELS_MODALS_RENAME_FOLDER_TITLE,
                UIKeys.PANELS_MODALS_RENAME_FOLDER,
                (str) -> this.renameFolder(first.toString(), str)
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.getContext(), panel);
        }
        else
        {
            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.GENERAL_RENAME,
                UIKeys.PANELS_MODALS_RENAME,
                (str) -> this.renameData(first.toString(), first.getParent().getChild(str).toString())
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.getContext(), panel);
        }
    }

    private void renameFolder(String from, String name)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        this.renameFolder(this.typeOf(from), from, name, this::refresh);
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
        if (type == null)
        {
            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String localFrom = this.localOf(from);

        type.getRepository().renameFolder(localFrom, to, (renamed) ->
        {
            if (!renamed)
            {
                return;
            }

            ValueGroup data = (ValueGroup) target.getData();

            if (data != null && data.getId() != null && data.getId().startsWith(localFrom))
            {
                data.setId(to + "/" + data.getId().substring(localFrom.length()));
            }

            RecentProjects.renameFolder(type, localFrom, to);
            target.onDataFolderRenamed(localFrom, to);

            if (done != null)
            {
                done.run();
            }
        });
    }

    private void renameData(String from, String to)
    {
        if (to.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.exists(to))
        {
            return;
        }

        this.renameData(this.typeOf(from), from, to, this::refresh);
    }

    /** Rename a project, with everything that hangs off it. See {@link #renameFolder}. */
    public void renameData(ContentType type, String from, String to, Runnable done)
    {
        if (type == null)
        {
            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String localFrom = this.localOf(from);
        String localTo = this.localOf(to);

        type.getRepository().rename(localFrom, localTo);
        RecentProjects.rename(type, localFrom, localTo);

        ValueGroup data = (ValueGroup) target.getData();

        if (data != null && localFrom.equals(data.getId()))
        {
            data.setId(localTo);
        }

        target.onDataRenamed(localFrom, localTo);

        if (done != null)
        {
            done.run();
        }
    }

    private void removeSelected()
    {
        List<DataPath> selected = this.getSelected();

        if (selected.isEmpty())
        {
            return;
        }

        boolean folderOnly = selected.size() == 1 && selected.get(0).folder && !selected.get(0).getLast().equals("..");
        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            folderOnly ? UIKeys.PANELS_MODALS_REMOVE_FOLDER_TITLE : UIKeys.GENERAL_REMOVE,
            folderOnly ? UIKeys.PANELS_MODALS_REMOVE_FOLDER : UIKeys.PANELS_MODALS_REMOVE,
            (confirm) ->
            {
                if (!confirm)
                {
                    return;
                }

                this.removeSelectedNow(selected);
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void removeSelectedNow(List<DataPath> selected)
    {
        for (DataPath dataPath : selected)
        {
            String full = dataPath.toString();
            ContentType type = this.typeOf(full);
            String local = this.localOf(full);

            if (type == null)
            {
                continue;
            }

            UIDataDashboardPanel target = this.panelOf(type);

            if (dataPath.folder)
            {
                if (!dataPath.getLast().equals(".."))
                {
                    /* Told only once it has actually gone: only an empty folder will,
                     * and saying so of one still there closes tabs for its contents */
                    type.getRepository().deleteFolder(local, (removed) ->
                    {
                        if (removed)
                        {
                            RecentProjects.removeFolder(type, local);
                            target.onDataFolderRemoved(local);
                        }
                    });
                }
            }
            else
            {
                type.getRepository().delete(local);
                target.onDataRemoved(local);
                RecentProjects.remove(type, local);
            }
        }

        this.namesList.deselect();
        this.refresh();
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

    /**
     * One continuous ground under both columns. Painting only the actions column left
     * the card's lighter body framing the right hand side, which read as a seam.
     *
     * <p>The card already draws the frame around all of this, so only the seam between
     * the two columns is drawn here. Outlining each column instead doubles every shared
     * edge: outline() draws inside its rect, so two touching columns put their common
     * edge on neighbouring pixels.</p>
     */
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

    /**
     * A column heading. Drawn by hand because UILabel's background is a card hugging the
     * text, not the full width bar this needs. Spans its column edge to edge, so the
     * headings of both columns line up into one strip across the card.
     */
    private class UISection extends UIElement
    {
        private final IKey label;

        public UISection(IKey label)
        {
            this.label = label;

            /* Matches the margin the next heading puts above itself, so the rows in
             * between sit the same distance from the heading above and the one below */
            this.h(SECTION_H).marginBottom(HEADER_MARGIN);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            int x = this.area.x;
            int ex = this.area.ex();
            int y = this.area.y;
            int ey = this.area.ey();
            int outline = BBSSettings.outlineFor(SECTION_BG);

            UISelectionScreen.this.surface(context, x, y, ex, ey, SECTION_BG);
            context.batcher.box(x, y, ex, y + 1, outline);
            context.batcher.box(x, ey - 1, ex, ey, outline);

            /* Every side except the one the column seam already owns: the seam is drawn
             * on the pixel just past that edge, so capping it too doubles the line. The
             * card's own frame sits under the outer edges, so those cost nothing. */
            int seam = UISelectionScreen.this.actions.area.ex();

            if (x != seam)
            {
                context.batcher.box(x, y, x + 1, ey, outline);
            }

            if (ex != seam)
            {
                context.batcher.box(ex - 1, y, ex, ey, outline);
            }
            context.batcher.text(this.label.get(), x + CONTENT_X,
                this.area.my() - font.getHeight() / 2, Colors.WHITE);

            super.render(context);
        }
    }

    /** A row in the actions column: icon, label, greyed out when it cannot be used. */
    private class UIActionRow extends UIElement
    {
        private final Icon icon;
        private final IKey label;
        private final Runnable callback;
        private final Supplier<Boolean> enabled;

        public UIActionRow(Icon icon, IKey label, Runnable callback, Supplier<Boolean> enabled)
        {
            this.icon = icon;
            this.label = label;
            this.callback = callback;
            this.enabled = enabled;

            this.h(ROW_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && this.enabled.get())
            {
                this.callback.run();
                UIUtils.playClick();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean on = this.enabled.get();
            boolean hover = on && this.area.isInside(context);

            if (hover)
            {
                this.area.render(context.batcher, Colors.A25);
            }

            int color = on ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.35F);

            context.batcher.icon(this.icon, color, this.area.x + CONTENT_X, this.area.my(), 0F, 0.5F);
            context.batcher.text(this.label.get(), this.area.x + CONTENT_X + ICON_SIZE,
                this.area.my() - context.batcher.getFont().getHeight() / 2, color);

            super.render(context);
        }
    }
}
