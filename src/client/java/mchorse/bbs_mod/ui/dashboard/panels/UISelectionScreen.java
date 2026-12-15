package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.cubic.model.ModelFolders;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionActionsColumn;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionBannerHost;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionCardChrome;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionCrudController;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionCrudHost;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionHomeLayout;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionLayout;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionListingView;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionProjectCatalog;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.news.UIHomeNews;
import mchorse.bbs_mod.ui.news.UIPriorityNotice;
import mchorse.bbs_mod.ui.utils.Banners;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Home selection orchestrator: wires listing, banner, card chrome, actions and CRUD.
 */
public class UISelectionScreen<T extends ValueGroup> extends UIElement
    implements SelectionCrudHost<T>, SelectionActionsColumn.Host, SelectionListingView.Host
{
    protected final UIDataDashboardPanel<T> panel;
    protected final UIElement card;
    protected final UIElement banner;
    protected final UIElement actions;
    protected final UIElement recent;

    private final SelectionCrudController<T> crud;
    private final SelectionCardChrome chrome = new SelectionCardChrome();
    private final SelectionBannerHost bannerHost = new SelectionBannerHost();
    private final SelectionListingView listing;
    private final SelectionProjectCatalog catalog = new SelectionProjectCatalog();
    private final UIPriorityNotice notice;
    private boolean catalogReady;
    private long catalogGeneration;

    /** The type each folder of the listing is looked up by: a folder is shared by whatever lies under it, so it has the first type that put something in it. */
    private final Map<String, ContentType> folderTypes = new HashMap<>();

    public UISelectionScreen(UIDataDashboardPanel<T> panel)
    {
        this.panel = panel;
        this.crud = new SelectionCrudController<>(this);
        this.listing = new SelectionListingView(this, this.chrome);

        Banners.ensureLoaded();

        this.card = new UIElement();
        this.card.relative(this).xy(0.5F, 0.5F).w(SelectionLayout.CARD_W).h(1F, -32).anchor(0.5F, 0.5F);

        this.banner = new UIElement();
        this.banner.relative(this.card).xy(0, 0).w(1F).h(SelectionLayout.BANNER_H);

        /* Actions down the left, recent files filling the rest */
        this.actions = new UIScrollView();
        this.actions.relative(this.card).xy(0, SelectionLayout.BANNER_H).w(SelectionLayout.ACTIONS_W)
            .h(1F, -SelectionLayout.BANNER_H - SelectionLayout.ROW_H - SelectionLayout.HEADER_MARGIN);
        this.actions.column(0).scroll().vertical().stretch().height(SelectionLayout.ROW_H);

        this.recent = new UIElement();
        this.recent.relative(this.card).xy(SelectionLayout.ACTIONS_W, SelectionLayout.BANNER_H)
            .w(1F, -SelectionLayout.ACTIONS_W).h(1F, -SelectionLayout.BANNER_H);

        this.listing.mount(this.recent, this.chrome::paintSurface, () -> this.actions.area.ex());
        SelectionActionsColumn.mount(this.actions, this);

        UIHomeNews news = new UIHomeNews(panel.dashboard);
        news.relative(this.card).x(0).y(1F, -SelectionLayout.ROW_H - SelectionLayout.HEADER_MARGIN)
            .w(SelectionLayout.ACTIONS_W).h(SelectionLayout.ROW_H);

        this.banner.add(new UIRenderable((ctx) -> this.bannerHost.render(ctx, this.banner.area)));
        this.card.add(new UIRenderable((ctx) -> this.chrome.renderCard(ctx, this.card.area)),
            this.banner, new UIRenderable((ctx) -> this.chrome.renderColumns(ctx, this.card.area, this.actions)),
            this.actions, this.recent, news,
            new UIRenderable((ctx) -> this.bannerHost.renderEdge(ctx, this.banner.area)));
        SelectionHomeLayout home = new SelectionHomeLayout(this.card);
        home.full(this);
        this.notice = new UIPriorityNotice(panel.dashboard.news(), this.card);
        this.notice.full(this);
        this.add(new UIRenderable((ctx) -> this.chrome.renderBackdrop(ctx, this.area, this.listing::updateSelection)), home, this.notice);
    }

    /* ------------------------------------------------------------------ */
    /* Content routing                                                     */
    /* ------------------------------------------------------------------ */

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
     * cannot be read off the text of the path: a file carries it (the same name can be a film
     * and a model), and a folder, which is shared, is looked up among the ones the listing
     * was built with.</p>
     */
    @Override
    public ContentType typeOf(DataPath path)
    {
        if (!this.isUnified())
        {
            return this.panel.getType();
        }

        if (path.tag != null)
        {
            return ContentType.getType(path.tag);
        }

        return this.folderTypes.get(path.toString());
    }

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
        this.catalogReady = false;
        this.catalogGeneration++;
        this.catalog.request();
    }

    @Override
    public void render(UIContext context)
    {
        long generation = this.catalogGeneration;
        this.catalog.update(this.getTypes(), (unused) -> context.defer(() ->
        {
            if (generation != this.catalogGeneration)
            {
                return;
            }

            this.fillRecent();
            this.catalogReady = true;
        }), exception -> context.defer(() ->
        {
            exception.printStackTrace();
            context.notifyError(UIKeys.GENERAL_ERROR);
        }));

        super.render(context);
    }

    /** The trail, newest first, minus anything that is no longer there to open: the repository of its own type has to hold it (the same name in another one does not count). */
    private void fillRecent()
    {
        List<ContentType> types = this.getTypes();
        List<DataPath> recent = new ArrayList<>();

        this.folderTypes.clear();

        for (ProjectTrail.Entry entry : ProjectTrail.get())
        {
            ContentType type = ContentType.getType(entry.typeId());

            if (type != null && types.contains(type) && this.catalog.holds(type, entry.id()))
            {
                /* The trail knows which repository it came from: the path keeps it, so a film and a
                 * model with the same name are two entries */
                DataPath path = new DataPath(entry.id()).withTag(type.getId());

                if (!recent.contains(path))
                {
                    recent.add(path);

                    for (int levels = 1; levels < path.strings.size(); levels++)
                    {
                        this.folderTypes.putIfAbsent(path.getTo(levels).toString(), type);
                    }
                }
            }
        }

        this.listing.namesList().fillPaths(recent);
        this.listing.namesList().deselect();

        if (this.listing.isMosaic())
        {
            this.listing.refreshMosaic();
        }
    }

    @Override
    public void openData(DataPath path)
    {
        this.panel.dashboard.openProject(this.typeOf(path), this.localOf(path.toString()));
    }

    @Override
    public Icon getIconFor(DataPath path)
    {
        if (path.folder)
        {
            return Icons.FOLDER;
        }

        if (this.isUnified())
        {
            ContentType type = this.typeOf(path);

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
        if (type == ContentType.MODELS) return UIKeys.SELECTION_MODEL_EDITOR;
        if (type == ContentType.AUDIOS) return UIKeys.AUDIO_TITLE;
        if (type == ContentType.FILMS) return UIKeys.FILM_TITLE;
        if (type == ContentType.PARTICLES) return UIKeys.PANELS_PARTICLES;

        return IKey.raw(type.getId());
    }

    @Override
    public Icon getTypeIcon(ContentType type)
    {
        if (type == ContentType.MODELS) return Icons.BLOCK;
        if (type == ContentType.AUDIOS) return Icons.SOUND;
        if (type == ContentType.FILMS) return Icons.FILM;
        if (type == ContentType.PARTICLES) return Icons.PARTICLE;

        return this.getFileIcon();
    }

    public boolean isMosaic()
    {
        return this.listing.isMosaic();
    }

    public void setMosaic(boolean mosaic)
    {
        this.listing.setMosaic(mosaic);
    }

    @Override
    public void setVisible(boolean visible)
    {
        boolean wasVisible = this.isVisible();

        super.setVisible(visible);

        if (!visible && this.notice != null)
        {
            this.notice.dismiss();
        }

        if (visible && !wasVisible)
        {
            this.listing.resetFilters();
            this.refresh();
        }
    }

    public void fillNames(Collection<String> names)
    {
        /* Panels push their own type's names after an operation, but the home lists the
         * trail rather than one repository, so it goes and reads everything again */
        this.refresh();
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

    @Override
    public void onDuplicateData(T data)
    {}

    /* ------------------------------------------------------------------ */
    /* CRUD facade â€” public API preserved for Open Asset / menu bar.       */
    /* ------------------------------------------------------------------ */

    @Override
    public void addTyped(ContentType type)
    {
        this.withKnownNames(type, () -> this.crud.addTyped(type));
    }

    public void addTyped(ContentType type, DataPath folder)
    {
        this.withKnownNames(type, () -> this.crud.addTyped(type, folder));
    }

    /** The same, with the prompt in a context the caller gives: this home may not be in the interface, and then it has none. */
    public void addTyped(ContentType type, DataPath folder, UIContext context)
    {
        this.withKnownNames(type, () -> this.crud.addTyped(type, folder, context));
    }

    private void withKnownNames(ContentType type, Runnable action)
    {
        if (this.catalogReady)
        {
            action.run();
            return;
        }

        /* Open Asset can create while Home is hidden and its full catalog is pending.
         * Only the target repository's names are needed to avoid overwriting a project. */
        UIDataUtils.requestNames(type, names ->
        {
            this.catalog.remember(type, names);
            action.run();
        });
    }

    /** Create from outside the screen (the menu bar), with the prompt in the context that asks. */
    public void addTyped(ContentType type, UIContext context)
    {
        this.crud.addTyped(type, context);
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
     * browses the same repositories this home lists.</p>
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
        return this.canEditSelected(path -> this.typeOf(path).canDuplicate()) && this.listing.canDupe();
    }

    @Override
    public boolean canRename()
    {
        return this.canEditSelected(this::canChange) && this.listing.canRename();
    }

    @Override
    public boolean canRemove()
    {
        return this.canEditSelected(this::canChange) && this.listing.canRemove();
    }

    private boolean canEditSelected(Predicate<DataPath> allowed)
    {
        return this.catalogReady && this.listing.snapshotSelected().stream().allMatch(path ->
        {
            ContentType type = this.typeOf(path);
            return type != null && allowed.test(path);
        });
    }

    /** Whether an entry can be renamed or removed: its type allows it and, for a model, so does where it lives. */
    private boolean canChange(DataPath path)
    {
        ContentType type = this.typeOf(path);

        return type.canModify() && (type != ContentType.MODELS || ModelFolders.canChange(this.localOf(path.toString()), path.folder));
    }

    @Override
    public void dupeSelected()
    {
        if (this.canDupe())
        {
            this.crud.dupeSelected();
        }
    }

    @Override
    public void renameSelected()
    {
        if (this.canRename())
        {
            this.crud.renameSelected();
        }
    }

    @Override
    public void removeSelected()
    {
        if (this.canRemove())
        {
            this.crud.removeSelected();
        }
    }

    @Override
    public void forgetSelected()
    {
        this.crud.forgetSelected();
    }

    @Override
    public void paste(ContentType type, MapType data)
    {
        this.withKnownNames(type, () -> this.crud.paste(type, data));
    }

    @Override
    public boolean canCreate()
    {
        return this.catalogReady;
    }

    @Override
    public void addData()
    {
        this.withKnownNames(this.panel.getType(), this.crud::addData);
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
        this.chrome.paintSurface(context, x1, y1, x2, y2, neutral);
    }

    @Override
    public UIDataPathList namesList()
    {
        return this.listing.namesList();
    }

    @Override
    public UIDataDashboardPanel<T> panel()
    {
        return this.panel;
    }

    @Override
    public boolean exists(ContentType type, String id)
    {
        return this.catalog.holds(type, id);
    }

    @Override
    public List<DataPath> snapshotSelected()
    {
        return this.listing.snapshotSelected();
    }

    @Override
    public List<DataPath> snapshotSelectedFiles()
    {
        return this.listing.snapshotSelectedFiles();
    }

    @Override
    public boolean isScreenVisible()
    {
        return this.isVisible();
    }

    @Override
    public void resizeScreen()
    {
        this.resize();
    }
}
