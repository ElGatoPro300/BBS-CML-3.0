package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.UISelectionScreen;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.RecentProjects;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.resizers.layout.GridResizer;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A window for finding an asset and opening it, the way a file manager does.
 *
 * <p>Sources run down the left. Two of them are repositories of projects and two are
 * trees of asset files, but both hand back flat paths with slashes in them, so the
 * window browses all four the same way. The listing is the same {@link UIDataPathList}
 * the rest of BBS browses with, shown either as its own rows or as a mosaic of
 * {@link UIAssetTile}, the tile the home screen uses, so an asset looks the same
 * wherever it is met.</p>
 */
public class UIOpenAssetOverlayPanel extends UIOverlayPanel
{
    private static final int SIDEBAR_W = 108;
    private static final int PADDING = 10;
    private static final int ROW_H = 20;
    private static final int TILE_GAP = 6;
    /** Shorter than the home screen's, so more of the folder fits in the window. */
    private static final int TILE_H = 78;
    private static final int SEARCH_ICON_W = 20;
    private static final int SOURCE_H = 24;
    private static final int MARK_W = 3;
    private static final int GAP = 4;
    private static final int TITLE_H = 20;
    /** Room set aside between the back arrow and the search field for the path. */
    private static final int CRUMB_W = 100;
    /** Same bar as the settings window, and like it never tinted by the colored UI. */
    private static final int TITLE_BG = 0xff23232e;
    /** How far the mouse has to travel off an entry before it counts as a drag. */
    private static final int DRAG_SLOP = 4;
    /** Tiles across at the window's own size, however narrow that makes them. */
    private static final int TILE_COLUMNS = 4;

    private final UIDashboard dashboard;

    private final UIElement sidebar;
    private final UIElement main;
    private final UIElement listWrap;
    private final UITextbox search;
    private final UIIcon back;
    private final UIIcon add;
    private final UIIcon viewMode;
    private final UIScrollView mosaic;
    private final GridResizer grid;
    private final UIBandedPathList names;
    private final ScrollFade fade = new ScrollFade();

    private Source source;
    private boolean list;

    /** The entry the mouse went down on, kept until it moves far enough to be a drag. */
    private DataPath dragged;
    private boolean dragging;
    private int dragX;
    private int dragY;

    public UIOpenAssetOverlayPanel(UIDashboard dashboard)
    {
        super(UIKeys.OPEN_TITLE);

        this.dashboard = dashboard;

        this.icons.resetFlex().relative(this).x(1F).y(0).h(TITLE_H).anchor(1F, 0F).row(0).resize();
        this.content.resetFlex().relative(this).xy(0, TITLE_H).w(1F).h(1F, -TITLE_H);
        this.title.resetFlex().relative(this).xy(0, 0).w(1F).h(TITLE_H);
        this.title.labelAnchor(0.5F, 0.5F);

        this.sidebar = new UIElement();
        this.sidebar.relative(this.content).xy(0, 0).w(SIDEBAR_W).h(1F);

        this.main = new UIElement();
        this.main.relative(this.content).x(SIDEBAR_W).w(1F, -SIDEBAR_W).h(1F);

        this.back = new UIIcon(Icons.ARROW_LEFT, (b) -> this.goUp());
        this.back.wh(ROW_H, ROW_H).relative(this.main).xy(PADDING, PADDING);
        this.back.tooltip(UIKeys.OPEN_UP, Direction.BOTTOM);

        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setList(!this.list));
        this.viewMode.wh(ROW_H, ROW_H).relative(this.main).x(1F, -PADDING).y(PADDING).anchor(1F, 0F);
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.BOTTOM);

        this.add = new UIIcon(Icons.ADD, (b) -> this.create());

        /* Every control on this row is measured from the pane rather than from the one
         * beside it. Children are laid out in the order they were added and in a single
         * pass, so anything sizing itself against a sibling reads that sibling's area
         * from the previous frame: the button landed at the origin and the field it fed
         * collapsed to nothing */
        this.add.wh(ROW_H, ROW_H).relative(this.main).x(1F, -(PADDING + ROW_H + GAP)).y(PADDING).anchor(1F, 0F);
        this.add.tooltip(UIKeys.GENERAL_ADD, Direction.BOTTOM);

        int searchX = PADDING + ROW_H + GAP + CRUMB_W + GAP + SEARCH_ICON_W;

        this.search = new UITextbox((str) -> this.filter(str));
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.noBorder().background(false);
        this.search.relative(this.main)
            .x(searchX).y(PADDING)
            .w(1F, -(searchX + PADDING + ROW_H * 2 + GAP * 2))
            .h(ROW_H);

        UIIcon searchButton = new UIIcon(Icons.SEARCH, (b) -> this.focusSearch());

        searchButton.wh(SEARCH_ICON_W, ROW_H).relative(this.main).x(searchX - SEARCH_ICON_W).y(PADDING);
        /* Chrome rather than an action: it sits inside the field's own frame */
        searchButton.iconColor(Colors.setA(Colors.WHITE, 0.5F)).hoverColor(Colors.WHITE);

        UIIcon folder = new UIIcon(Icons.FOLDER, (b) -> this.openFolder());

        folder.wh(ROW_H, ROW_H).relative(this.sidebar).x(0.5F).y(1F, -PADDING).anchor(0.5F, 1F);
        folder.tooltip(UIKeys.PANELS_CONTEXT_OPEN, Direction.TOP);

        this.listWrap = new UIListing();
        this.listWrap.relative(this.main)
            .xy(PADDING, PADDING * 2 + ROW_H)
            .w(1F, -PADDING * 2)
            .h(1F, -(PADDING * 3 + ROW_H));

        this.names = new UIBandedPathList((paths) -> this.refreshMosaic());
        this.names.openOnSingleClick(false);
        /* Shift takes everything between, control adds one at a time */
        this.names.multi();
        /* Inside the pane's frame rather than over it: rows run the full width of
         * whatever they are given, so filling the pane would paint the bands across
         * the outline down either side */
        this.names.relative(this.listWrap).xy(1, 1).w(1F, -2).h(1F, -2);

        /* On the wrapper rather than on either view of the listing, so the same menu
         * comes up over the rows and over the tiles */
        this.listWrap.context((menu) ->
        {
            List<DataPath> selected = this.getSelected();

            /* Two menus, by what the click landed on. Making something is an answer to
             * "there is nothing here", so it has no business on top of an entry, and
             * acting on an entry has none over bare pane */
            if (selected.isEmpty())
            {
                Runnable creator = this.source.getCreator();

                if (creator != null)
                {
                    menu.action(Icons.ADD, UIKeys.GENERAL_ADD, creator);
                }

                menu.action(Icons.FOLDER, UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE, this::addFolder);

                return;
            }

            if (!this.source.canManage())
            {
                return;
            }

            /* Renaming and copying answer a question about one asset. Removing is the
             * one that reads the same however many are picked */
            if (selected.size() == 1)
            {
                DataPath one = selected.get(0);

                menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, this::renameSelected);

                /* A folder is a place rather than a thing: copying one would mean
                 * copying everything filed under it, which is not what is being asked */
                if (!one.folder)
                {
                    menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this::dupeSelected);
                }
            }

            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this::removeSelected);
        });

        this.mosaic = new UIMosaic();
        this.mosaic.full(this.listWrap);
        this.mosaic.scroll.scrollSpeed = TILE_H;
        /* Laid out by how many fit across rather than at a fixed tile width: a cell
         * width leaves whatever did not divide evenly as a gap down the right hand
         * side, which at this window's size was most of another column */
        this.grid = this.mosaic.grid(TILE_GAP);
        this.grid.scroll().resizes(false).padding(TILE_GAP).height(TILE_H);

        this.listWrap.add(new UIRenderable(this::renderListBackground), this.names, this.mosaic,
            new UIRenderable(this::renderFade), new UIRenderable(this::renderDrag));

        UIElement sources = new UIElement();
        Source films = new RepositorySource(ContentType.FILMS, Icons.FILM);

        /* A pixel short of the sidebar, so a marked or hovered source stops before the
         * seam down its right hand side instead of painting a hole in it */
        sources.relative(this.sidebar).xy(0, PADDING).w(1F, -1).column(0).vertical().stretch().height(SOURCE_H);
        sources.add(new UISource(Icons.FILM, UIKeys.FILM_TITLE, films));
        sources.add(new UISource(Icons.BLOCK, UIKeys.SELECTION_MODEL_EDITOR,
            new AssetsSource("models", Icons.BLOCK, this::listModels, this::openModel)));
        sources.add(new UISource(Icons.PARTICLE, UIKeys.PANELS_PARTICLES,
            new RepositorySource(ContentType.PARTICLES, Icons.PARTICLE)));
        sources.add(new UISource(Icons.SOUND, UIKeys.OPEN_AUDIOS,
            new AssetsSource("audio", Icons.SOUND, this::listAudios, this::openAudio)));

        this.sidebar.add(sources, folder);
        this.main.add(this.back, searchButton, this.search, this.add, this.viewMode, this.listWrap);
        this.content.add(new UIRenderable(this::renderPanes), this.sidebar, this.main);
        /* Last child of the window itself, so the frame is drawn over the panes inside
         * it: the sidebar runs right up to the window's left and bottom edges, and a
         * frame drawn beforehand would be painted over along both of them */
        this.add(new UIRenderable(this::renderFrame));

        this.resizable(SIDEBAR_W + 330, 220);
        this.markContainer();

        this.setList(false);
        this.setSource(films);
    }

    /** Clicking the magnifier puts the caret in the field, so it reads as one control. */
    private void focusSearch()
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            context.focus(this.search);
        }
    }

    /* Sources */

    private void setSource(Source source)
    {
        this.source = source;
        /* Assets are put there from outside BBS, so those sources have nothing to make */
        this.add.setEnabled(source.getCreator() != null);

        this.refresh(null, null);
    }

    /**
     * The models that can be loaded, plus the folders they are sorted into.
     *
     * <p>A model is itself a folder of files, so the tree has to stop at one: everything
     * inside is what makes up that model rather than more of the listing. A folder that
     * is a model, or sits inside one, is left out and the model stands in its place.</p>
     */
    private Collection<String> listModels()
    {
        Set<String> keys = new HashSet<>(BBSModClient.getModels().getAvailableKeys());
        Set<String> names = new HashSet<>(keys);

        for (String path : this.listAssets("models"))
        {
            if (path.endsWith("/") && !isModelPath(path.substring(0, path.length() - 1), keys))
            {
                names.add(path);
            }
        }

        return names;
    }

    /** Whether a folder is a model, or lives under one. */
    private static boolean isModelPath(String path, Set<String> keys)
    {
        while (!path.isEmpty())
        {
            if (keys.contains(path))
            {
                return true;
            }

            int slash = path.lastIndexOf('/');

            if (slash < 0)
            {
                break;
            }

            path = path.substring(0, slash);
        }

        return false;
    }

    private Collection<String> listAudios()
    {
        Set<String> names = new HashSet<>();

        for (String path : this.listAssets("audio"))
        {
            String lower = path.toLowerCase();

            if (path.endsWith("/") || lower.endsWith(".ogg") || lower.endsWith(".wav"))
            {
                names.add(path);
            }
        }

        return names;
    }

    /**
     * Everything the provider has under an assets folder, with that folder's own name
     * taken off the front. Folders come back with a trailing slash, which is how the
     * listing tells them apart, and is also the only way an empty one is ever seen.
     */
    private Collection<String> listAssets(String prefix)
    {
        Set<String> names = new HashSet<>();
        String start = prefix + "/";

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(prefix), true))
        {
            String path = link.path;

            if (path.startsWith(start) && path.length() > start.length())
            {
                names.add(path.substring(start.length()));
            }
        }

        return names;
    }

    /** Models have no editor of their own, so opening one shows it where it lives. */
    private void openModel(String path)
    {
        UIUtils.openFolder(new File(BBSMod.getAssetsFolder(), "models/" + path));
        this.close();
    }

    private void openAudio(String path)
    {
        UIAudioEditorPanel panel = this.dashboard.getPanel(UIAudioEditorPanel.class);

        if (panel != null)
        {
            this.dashboard.setPanel(panel);
            panel.openAudio(Link.assets("audio/" + path));
        }

        this.close();
    }

    /* Listing */

    /**
     * Re-request the listing and put it back where it was.
     *
     * <p>Filling drops to the root of the tree and clears the filter, so both the folder
     * to land in and the entry to pick out of it are named here rather than left to
     * whatever the listing happens to do.</p>
     */
    private void refresh(DataPath folder, DataPath select)
    {
        this.search.setText("");

        this.source.requestNames((names) ->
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

    /** Refill without moving: what removing and moving leave behind. */
    private void refreshHere()
    {
        this.refresh(this.names.getPath().copy(), null);
    }

    private void filter(String str)
    {
        this.names.filter(str == null ? "" : str);
        this.refreshMosaic();
    }

    /** Rebuild the tiles from what the rows are showing, filter and folder included. */
    private void refreshMosaic()
    {
        this.mosaic.removeAll();

        for (DataPath path : this.names.getVisibleList())
        {
            this.mosaic.add(new UIAssetTile(path, this.iconFor(path), TILE_H,
                (p) -> this.names.getCurrent().contains(p), this.names::pick, this::open));
        }

        this.mosaic.resize();
    }

    private Icon iconFor(DataPath path)
    {
        return path.folder ? Icons.FOLDER : this.source.getFileIcon();
    }

    private void setList(boolean list)
    {
        this.list = list;

        this.names.setVisible(list);
        this.mosaic.setVisible(!list);
        this.viewMode.both(list ? Icons.GALLERY : Icons.LIST);

        if (!list)
        {
            this.refreshMosaic();
        }

        this.resize();
    }

    /* Actions */

    private void open(DataPath path)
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

        this.source.open(path.toString());
    }

    private void goUp()
    {
        for (DataPath path : this.names.getList())
        {
            if (path.folder && "..".equals(path.getLast()))
            {
                this.open(path);

                return;
            }
        }
    }

    private void create()
    {
        Runnable creator = this.source.getCreator();

        if (creator != null)
        {
            creator.run();
        }
    }

    /** Prompt for a name and make a folder under the one being browsed. */
    private void addFolder()
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE,
            UIKeys.PANELS_MODALS_ADD_FOLDER,
            (str) -> this.addFolder(str)
        );

        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void addFolder(String name)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        DataPath folder = this.names.getPath().copy();
        DataPath created = folder.getChild(name);

        created.folder = true;

        this.source.addFolder(created.toString(), () -> this.refresh(folder, created));
    }

    /**
     * Everything picked that there is something to do with.
     *
     * <p>A copy: the listing hands back a buffer it reuses, and these outlive the frame
     * they were read in - a removal is answered in a dialog, and acts on the list it
     * was opened with rather than on whatever is picked by the time it is answered.</p>
     */
    private List<DataPath> getSelected()
    {
        List<DataPath> selected = new ArrayList<>();

        if (!this.source.canManage())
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

    /** The one selected entry, for what only makes sense done to a single asset. */
    private DataPath getManageable()
    {
        List<DataPath> selected = this.getSelected();

        return selected.size() == 1 ? selected.get(0) : null;
    }

    private void renameSelected()
    {
        DataPath path = this.getManageable();

        if (path == null)
        {
            return;
        }

        DataPath copy = path.copy();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            copy.folder ? UIKeys.PANELS_MODALS_RENAME_FOLDER_TITLE : UIKeys.GENERAL_RENAME,
            copy.folder ? UIKeys.PANELS_MODALS_RENAME_FOLDER : UIKeys.PANELS_MODALS_RENAME,
            (str) -> this.moveTo(copy, str, false)
        );

        panel.text.setText(copy.getLast());
        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void dupeSelected()
    {
        DataPath path = this.getManageable();

        if (path == null || path.folder)
        {
            return;
        }

        DataPath copy = path.copy();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_DUPE,
            UIKeys.PANELS_MODALS_DUPE,
            (str) -> this.moveTo(copy, str, true)
        );

        /* Offered as a name that is free, so confirming straight away does something */
        panel.text.setText(copy.getLast() + "_copy");
        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    /**
     * Rename or copy an entry to a new name beside itself.
     *
     * <p>Both stay in the folder the entry is already in: the name typed is a name, not
     * a path, and the listing is showing one folder at a time.</p>
     */
    private void moveTo(DataPath path, String name, boolean copy)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        DataPath destination = path.getParent().getChild(name);
        String to = destination.toString();

        if (to.equals(path.toString()) || this.names.hasInHierarchy(to))
        {
            return;
        }

        if (copy)
        {
            this.source.duplicate(path, to, () -> this.refresh(this.names.getPath().copy(), destination));
        }
        else
        {
            this.source.rename(path, to, () -> this.refresh(this.names.getPath().copy(), destination));
        }
    }

    private void removeSelected()
    {
        List<DataPath> selected = this.getSelected();

        if (selected.isEmpty())
        {
            return;
        }

        /* Only an empty folder will go, and the repository simply refuses the rest
         * without a word, so the whole removal quietly did nothing. Said here instead,
         * before anything is removed: half of a batch going through and half being
         * turned away is worse than being told to empty the folder first */
        for (DataPath path : selected)
        {
            if (path.folder && this.names.hasChildren(path))
            {
                this.getContext().notifyError(UIKeys.PANELS_MODALS_REMOVE_FOLDER_FULL);

                return;
            }
        }

        /* One folder on its own is worth saying so, since only an empty one will go.
         * A pile of things is asked about as a pile */
        boolean folder = selected.size() == 1 && selected.get(0).folder;
        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            folder ? UIKeys.PANELS_MODALS_REMOVE_FOLDER_TITLE : UIKeys.GENERAL_REMOVE,
            folder ? UIKeys.PANELS_MODALS_REMOVE_FOLDER : UIKeys.PANELS_MODALS_REMOVE,
            (confirm) ->
            {
                if (!confirm)
                {
                    return;
                }

                for (DataPath path : selected)
                {
                    this.source.remove(path);
                }

                this.refreshHere();
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    /**
     * The home screen. Renaming and copying a project carry more than the repository
     * call with them - the editor holding it, the recent trail, a per type hook - and
     * that is written once, there.
     */
    private UISelectionScreen<?> home()
    {
        UIFilmPanel film = this.dashboard.getPanel(UIFilmPanel.class);

        return film == null ? null : film.selectionPanel;
    }

    private void openFolder()
    {
        File folder = this.source.getFolder();

        if (folder != null)
        {
            UIUtils.openFolder(folder);
        }
    }

    /* Dragging entries between folders */

    /** The entry under the cursor, in whichever view of the listing is up. */
    private DataPath hovered(UIContext context)
    {
        if (this.list)
        {
            int row = this.hoveredRow(context);

            return row < 0 ? null : this.names.getVisibleList().get(row);
        }

        UIAssetTile tile = this.hoveredTile(context);

        return tile == null ? null : tile.getPath();
    }

    private int hoveredRow(UIContext context)
    {
        if (!this.names.area.isInside(context))
        {
            return -1;
        }

        int row = this.names.getHoveredIndex(context);

        return row >= 0 && row < this.names.getVisibleList().size() ? row : -1;
    }

    private UIAssetTile hoveredTile(UIContext context)
    {
        for (UIAssetTile tile : this.mosaic.getChildren(UIAssetTile.class))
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
     * drag start the same way, and only travelling {@link #DRAG_SLOP} tells them apart.
     */
    private void armDrag(UIContext context, DataPath path)
    {
        /* Grabbing the scrollbar is not grabbing whatever entry sits behind it */
        if (this.names.scroll.dragging || this.mosaic.scroll.dragging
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
    private DataPath dropTarget(UIContext context)
    {
        DataPath target = this.hovered(context);

        if (target == null || !target.folder || target.equals(this.dragged))
        {
            return null;
        }

        return target;
    }

    private void dropDrag(UIContext context)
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
        DataPath folder = "..".equals(target.getLast()) ? this.names.getPath().getParent() : target.copy();
        DataPath destination = folder.getChild(dragged.getLast());

        destination.folder = dragged.folder;

        if (!destination.equals(dragged))
        {
            this.source.move(dragged, destination.toString(), this::refreshHere);
        }
    }

    /* Rendering */

    /**
     * The base panel paints its title bar's furniture before handing over, and this
     * window's bar is drawn on top of that, so the whole background is built here in
     * one order instead: shadow, body, bar, and only then what belongs on the bar.
     */
    @Override
    protected void renderBackground(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int ex = this.area.ex();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.box(x, y, ex, y + TITLE_H, TITLE_BG);
        context.batcher.box(x, y + TITLE_H, ex, y + TITLE_H + 1, BBSSettings.outlineFor(TITLE_BG));

        if (this.close.area.isInside(context))
        {
            this.close.area.render(context.batcher, Colors.RED | Colors.A100);
        }
    }

    /** The window's own frame, drawn last so the panes cannot cut into it. */
    private void renderFrame(UIContext context)
    {
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
            BBSSettings.outlineFor(BBSSettings.surfaceDark()));
    }

    private void renderPanes(UIContext context)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();
        Area a = this.sidebar.area;

        /* Nothing to go back to at the root of a tree, and the crumb says as much */
        this.back.setEnabled(!this.names.getPath().strings.isEmpty());

        context.batcher.box(a.x, a.y, a.ex(), a.ey(), surface);

        /* The seam with the listing beside it, and the line under the title bar carried
         * across the sidebar's own top edge, which its ground would otherwise cover.
         * The window's frame draws the two edges left over. */
        context.batcher.box(a.ex() - 1, a.y, a.ex(), a.ey(), BBSSettings.outlineFor(surface));
        context.batcher.box(a.x, a.y, a.ex(), a.y + 1, BBSSettings.outlineFor(TITLE_BG));

        this.renderSearch(context);
        this.renderCrumb(context);
    }

    /** Where in the folders we are, as the rows understand it. */
    private void renderCrumb(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        String path = "/" + this.names.getPath().toString();
        int x = this.main.area.x + PADDING + ROW_H + GAP;

        context.batcher.text(this.fitCrumb(font, path, CRUMB_W), x,
            this.search.area.my() - font.getHeight() / 2, Colors.setA(Colors.WHITE, 0.6F));
    }

    /**
     * Trim a path from the front rather than the back. The folder actually being browsed
     * is the last name in it, so cutting the tail off would drop the only part that says
     * where the listing is.
     */
    private String fitCrumb(FontRenderer font, String path, int width)
    {
        if (font.getWidth(path) <= width)
        {
            return path;
        }

        String ellipsis = "...";
        int room = width - font.getWidth(ellipsis);

        while (path.length() > 1 && font.getWidth(path) > room)
        {
            path = path.substring(1);
        }

        return ellipsis + path;
    }

    /** The search field's chrome, drawn around both the icon and the text area. */
    private void renderSearch(UIContext context)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();
        int x = this.search.area.x - SEARCH_ICON_W;
        int y = this.search.area.y;
        int ex = this.search.area.ex();
        int ey = this.search.area.ey();

        context.batcher.box(x, y, ex, ey, surface);

        context.batcher.outline(x, y, ex, ey, this.search.isFocused()
            ? BBSSettings.primaryColor(Colors.A100)
            : BBSSettings.outlineFor(surface));
    }

    private void renderListBackground(UIContext context)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();
        Area a = this.listWrap.area;

        context.batcher.box(a.x, a.y, a.ex(), a.ey(), surface);
        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), BBSSettings.outlineFor(surface));
    }

    private void renderFade(UIContext context)
    {
        if (this.list)
        {
            this.fade.render(context, this.names.area, this.names.scroll);
        }
        else
        {
            this.fade.render(context, this.mosaic.area, this.mosaic.scroll);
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
    private void renderDrag(UIContext context)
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
            this.dragging = Math.abs(context.mouseX - this.dragX) > DRAG_SLOP
                || Math.abs(context.mouseY - this.dragY) > DRAG_SLOP;

            if (!this.dragging)
            {
                return;
            }
        }

        int w = this.tileWidth();
        int x = context.mouseX - w / 2;
        int y = context.mouseY - TILE_H / 2;

        /* Drawn as a picked tile: the one being carried is the selection, and reading
         * it as anything less makes it look like a preview of a drop rather than the
         * thing itself having been lifted */
        UIAssetTile.draw(context, x, y, x + w, y + TILE_H,
            this.iconFor(this.dragged), this.dragged.getLast(), true, true);

        /* After the tile being carried, not before: it is centred on the cursor and
         * would otherwise be sat on top of the very thing it is pointing at */
        if (this.dropTarget(context) != null)
        {
            this.renderDropTarget(context);
        }
    }

    /** However wide a tile is at this window size, so the carried one matches the rest. */
    private int tileWidth()
    {
        List<UIAssetTile> tiles = this.mosaic.getChildren(UIAssetTile.class);

        return tiles.isEmpty() ? UIAssetTile.W : tiles.get(0).area.w;
    }

    /** Ring the folder under the cursor, so it is clear what a drop would go into. */
    private void renderDropTarget(UIContext context)
    {
        int color = BBSSettings.primaryColor(Colors.A100);

        if (this.list)
        {
            int row = this.hoveredRow(context);
            int h = this.names.scroll.scrollItemSize;
            int y = this.names.area.y + row * h - (int) this.names.scroll.getScroll();

            context.batcher.outline(this.names.area.x, y, this.names.area.ex(), y + h, color);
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

    /**
     * The pane both views of the listing live in, and the one element that sees a click
     * over either of them: a drag has to be armed wherever it started and released
     * wherever it ends up, which is neither view's business.
     */
    private class UIListing extends UIElement
    {
        @Override
        protected IUIElement childrenMouseClicked(UIContext context)
        {
            /* Sampled before the click is handled: clicking a folder that was already
             * picked walks into it, which would leave a different entry under the mouse */
            DataPath path = context.mouseButton == 0 ? UIOpenAssetOverlayPanel.this.hovered(context) : null;
            IUIElement element = super.childrenMouseClicked(context);

            if (element != null && path != null)
            {
                UIOpenAssetOverlayPanel.this.armDrag(context, path);
            }

            return element;
        }

        /**
         * Reached only when neither view took the click, which means it landed on the
         * pane itself rather than on an entry: let go of whatever was picked, the way
         * clicking the empty part of a file manager does.
         */
        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context))
            {
                UIOpenAssetOverlayPanel.this.names.deselect();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected boolean subMouseReleased(UIContext context)
        {
            UIOpenAssetOverlayPanel.this.dropDrag(context);

            return super.subMouseReleased(context);
        }

        /**
         * Pick whatever the menu is being opened over, the bare pane included: the menu
         * is built from the selection, so it has to be told what was actually aimed at
         * before it is put together.
         */
        @Override
        protected boolean mouseClickedContextMenu(UIContext context)
        {
            if (context.mouseButton == 1 && this.area.isInside(context))
            {
                UIDataPathList names = UIOpenAssetOverlayPanel.this.names;
                DataPath path = UIOpenAssetOverlayPanel.this.hovered(context);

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

    /**
     * The tiles, stretched to fill the width they are given.
     *
     * <p>How many go across is worked out from the pane every time it is laid out, and
     * the grid divides what it has between them, so a row always reaches both edges
     * however the window is sized.</p>
     */
    private class UIMosaic extends UIScrollView
    {
        public UIMosaic()
        {
            super(ScrollDirection.VERTICAL);
        }

        @Override
        protected void afterResizeApplied()
        {
            super.afterResizeApplied();

            /* n tiles and n - 1 gaps between them, inside the grid's own padding, and
             * clear of the scrollbar when the folder is deep enough to need one */
            int room = this.area.w - TILE_GAP * 2 - this.scroll.getScrollbarWidth() + TILE_GAP;
            /* Never fewer than the four the window is sized around: at that width they
             * work out a little under the home screen's tiles, which is the point of
             * them being laid out by count rather than held at a width */
            int columns = Math.max(TILE_COLUMNS, room / (UIAssetTile.W + TILE_GAP));

            UIOpenAssetOverlayPanel.this.grid.items(columns);
        }
    }

    /** The listing's rows, each sat on a band of its own so entries read as separate. */
    private class UIBandedPathList extends UIDataPathList
    {
        public UIBandedPathList(Consumer<List<DataPath>> callback)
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

    /**
     * Where a source's listing comes from, and what opening one of its entries does.
     *
     * <p>Two of the four are repositories of projects and two are trees of asset files,
     * but both hand back flat paths with slashes in them, which {@link UIDataPathList}
     * folds into folders. The window itself never has to know which it is showing.</p>
     */
    private interface Source
    {
        public void requestNames(Consumer<Collection<String>> consumer);

        public void open(String path);

        public Icon getFileIcon();

        public File getFolder();

        /** Null when there is nothing to make here. */
        public Runnable getCreator();

        public void addFolder(String path, Runnable done);

        /** Move an entry into another folder. */
        public void move(DataPath path, String to, Runnable done);

        /** Whether entries here may be renamed, copied or deleted from this window. */
        public boolean canManage();

        public void rename(DataPath path, String to, Runnable done);

        /** Only ever called for a file: a folder has no single thing to copy. */
        public void duplicate(DataPath path, String to, Runnable done);

        public void remove(DataPath path);
    }

    /** Films and particles: a repository of projects, folders and all. */
    private class RepositorySource implements Source
    {
        private final ContentType type;
        private final Icon icon;

        public RepositorySource(ContentType type, Icon icon)
        {
            this.type = type;
            this.icon = icon;
        }

        @Override
        public void requestNames(Consumer<Collection<String>> consumer)
        {
            UIDataUtils.requestNames(this.type, consumer);
        }

        @Override
        public void open(String path)
        {
            UIOpenAssetOverlayPanel.this.dashboard.openProject(this.type, path);
            UIOpenAssetOverlayPanel.this.close();
        }

        @Override
        public Icon getFileIcon()
        {
            return this.icon;
        }

        @Override
        public File getFolder()
        {
            return this.type.getRepository().getFolder();
        }

        @Override
        public Runnable getCreator()
        {
            return () ->
            {
                UIFilmPanel film = UIOpenAssetOverlayPanel.this.dashboard.getPanel(UIFilmPanel.class);

                if (film != null && film.selectionPanel != null)
                {
                    /* Made in the folder this window is browsing, not the one the home
                     * screen happens to be sat in behind it */
                    film.selectionPanel.addTyped(this.type, UIOpenAssetOverlayPanel.this.names.getPath().copy());
                    UIOpenAssetOverlayPanel.this.close();
                }
            };
        }

        @Override
        public void addFolder(String path, Runnable done)
        {
            this.type.getRepository().addFolder(path, (added) ->
            {
                if (added)
                {
                    done.run();
                }
            });
        }

        @Override
        public void move(DataPath path, String to, Runnable done)
        {
            IRepository<?> repository = this.type.getRepository();

            if (path.folder)
            {
                repository.renameFolder(path.toString(), to, (moved) ->
                {
                    if (moved)
                    {
                        done.run();
                    }
                });
            }
            else
            {
                repository.rename(path.toString(), to);
                done.run();
            }
        }

        @Override
        public boolean canManage()
        {
            return true;
        }

        @Override
        public void rename(DataPath path, String to, Runnable done)
        {
            UISelectionScreen<?> home = UIOpenAssetOverlayPanel.this.home();

            if (home == null)
            {
                return;
            }

            if (path.folder)
            {
                home.renameFolder(this.type, path.toString(), to, done);
            }
            else
            {
                home.renameData(this.type, path.toString(), to, done);
            }
        }

        @Override
        public void duplicate(DataPath path, String to, Runnable done)
        {
            UISelectionScreen<?> home = UIOpenAssetOverlayPanel.this.home();

            if (home != null)
            {
                home.dupeData(this.type, path.toString(), to, done);
            }
        }

        @Override
        public void remove(DataPath path)
        {
            IRepository<?> repository = this.type.getRepository();
            UIDataDashboardPanel panel = this.type.get(UIOpenAssetOverlayPanel.this.dashboard);
            String id = path.toString();

            if (path.folder)
            {
                /* Only ever an empty one, the same as the manager this came from, and
                 * the panel is told only once it has actually gone: saying so of a
                 * folder that is still there closes the tabs of everything in it */
                repository.deleteFolder(id, (removed) ->
                {
                    if (!removed)
                    {
                        return;
                    }

                    RecentProjects.removeFolder(this.type, id);

                    if (panel != null)
                    {
                        panel.onDataFolderRemoved(id);
                    }
                });
            }
            else
            {
                repository.delete(id);
                /* Nothing to go back to, so it has no business on the home screen */
                RecentProjects.remove(this.type, id);

                if (panel != null)
                {
                    panel.onDataRemoved(id);
                }
            }
        }
    }

    /**
     * Models and audio: files under the assets folder rather than projects. They are
     * browsed, foldered and rearranged here the same as anything else, but nothing in
     * BBS makes or unmakes one, so those two are left to the file browser.
     */
    private class AssetsSource implements Source
    {
        private final String prefix;
        private final Icon icon;
        private final Supplier<Collection<String>> names;
        private final Consumer<String> opener;

        public AssetsSource(String prefix, Icon icon, Supplier<Collection<String>> names, Consumer<String> opener)
        {
            this.prefix = prefix;
            this.icon = icon;
            this.names = names;
            this.opener = opener;
        }

        @Override
        public void requestNames(Consumer<Collection<String>> consumer)
        {
            consumer.accept(this.names.get());
        }

        @Override
        public void open(String path)
        {
            this.opener.accept(path);
        }

        @Override
        public Icon getFileIcon()
        {
            return this.icon;
        }

        @Override
        public File getFolder()
        {
            return new File(BBSMod.getAssetsFolder(), this.prefix);
        }

        @Override
        public Runnable getCreator()
        {
            return null;
        }

        @Override
        public void addFolder(String path, Runnable done)
        {
            if (new File(this.getFolder(), path).mkdirs())
            {
                done.run();
            }
        }

        @Override
        public void move(DataPath path, String to, Runnable done)
        {
            File root = this.getFolder();
            File from = new File(root, path.toString());
            File target = new File(root, to);

            if (from.exists() && !target.exists() && from.renameTo(target))
            {
                done.run();
            }
        }

        @Override
        public boolean canManage()
        {
            return false;
        }

        @Override
        public void rename(DataPath path, String to, Runnable done)
        {}

        @Override
        public void duplicate(DataPath path, String to, Runnable done)
        {}

        @Override
        public void remove(DataPath path)
        {}
    }

    /** One source down the left, marked the way a category in the settings window is. */
    private class UISource extends UIElement
    {
        private final Icon icon;
        private final IKey label;
        private final Source source;

        public UISource(Icon icon, IKey label, Source source)
        {
            this.icon = icon;
            this.label = label;
            this.source = source;

            this.h(SOURCE_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton != 0 || !this.area.isInside(context))
            {
                return super.subMouseClicked(context);
            }

            UIUtils.playClick();
            UIOpenAssetOverlayPanel.this.setSource(this.source);

            return true;
        }

        @Override
        public void render(UIContext context)
        {
            boolean current = this.source == UIOpenAssetOverlayPanel.this.source;
            boolean hover = this.area.isInside(context);
            FontRenderer font = context.batcher.getFont();

            if (current)
            {
                int color = BBSSettings.primaryColor.get();

                context.batcher.box(this.area.x, this.area.y, this.area.x + MARK_W, this.area.ey(),
                    Colors.A100 | color);
                context.batcher.gradientHBox(this.area.x + MARK_W, this.area.y, this.area.ex(), this.area.ey(),
                    Colors.A50 | color, color);
            }
            else if (hover)
            {
                this.area.render(context.batcher, Colors.A25);
            }

            int text = current || hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);

            context.batcher.icon(this.icon, text, this.area.x + PADDING, this.area.my(), 0F, 0.5F);
            context.batcher.text(this.label.get(), this.area.x + PADDING + ROW_H,
                this.area.my() - font.getHeight() / 2, text);

            super.render(context);
        }
    }
}
