package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UICRUDOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UIDataOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.UIDataTabs;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.interps.Interpolations;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.IntPredicate;

public abstract class UIDataDashboardPanel <T extends ValueGroup> extends UICRUDDashboardPanel
{
    public UIIcon saveIcon;

    public final List<DataTab> tabs = new ArrayList<>();
    public int currentTab = -1;
    public UIDataTabs tabBar;

    protected T data;

    private boolean openedBefore;
    private boolean tabsEnabled;
    private long loadGeneration;

    private final DocumentSaveFeedback saveFeedback = new DocumentSaveFeedback();
    private Timer savingTimer = new Timer(0);
    private boolean tabsShown = true;

    public UIDataDashboardPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.saveIcon = new UIIcon(Icons.SAVED, (b) -> this.saveManually());

        this.iconBar.add(this.saveIcon);

        /* A separate element is needed to make save keybind a more priority than other keybinds, because
         * the keybinds are processed afterwards. */
        UIElement savePlease = new UIElement().noCulling();

        savePlease.keys().register(Keys.SAVE, this::saveManually).active(() -> this.data != null);
        savePlease.keys().register(Keys.OPEN_NEW_TAB, this::addTab).active(this::areTabsEnabled);
        this.add(savePlease);
    }

    protected final void enableTabs()
    {
        if (this.tabsEnabled)
        {
            return;
        }

        this.tabsEnabled = true;

        this.tabBar = new UIDataTabs(this);
        this.tabBar.relative(this).w(1F).h(UIDataTabs.TABS_HEIGHT_PX);
        this.setupTabsLayout();
        this.add(this.tabBar);

        /* Only the workspace owns a home screen; the other editors open through it.
         * With no tab seeded the index has to say so: leaving it at 0 would make the
         * first switchTab(0) look like a switch to the tab already open and do nothing. */
        if (this.isWorkspace())
        {
            this.tabs.add(new DataTab(null));
            this.currentTab = 0;
        }
        else
        {
            this.currentTab = -1;
        }

        this.tabBar.sync();
    }

    /** The workspace panel hosts the unified home that every editor opens from. */
    public boolean isWorkspace()
    {
        return false;
    }

    /** Index of a home tab that a project can take over, current one first, or -1. */
    public int findHomeTab()
    {
        if (this.isNewTab(this.getCurrentDataTab()))
        {
            return this.currentTab;
        }

        for (int i = 0; i < this.tabs.size(); i++)
        {
            if (this.isNewTab(this.tabs.get(i)))
            {
                return i;
            }
        }

        return -1;
    }

    /**
     * InteractionHand the user back to the unified home. Editors other than the workspace have no
     * home of their own, so a new tab, or the last one closing, lands there instead.
     */
    private void openWorkspaceHome()
    {
        for (UIDashboardPanel other : this.dashboard.getPanels().panels)
        {
            if (other instanceof UIDataDashboardPanel<?> workspace && workspace.isWorkspace())
            {
                this.dashboard.setPanel(workspace);

                int home = workspace.findHomeTab();

                if (home >= 0)
                {
                    workspace.switchTab(home);
                }
                else
                {
                    workspace.addTab();
                }

                return;
            }
        }
    }

    private void setupTabsLayout()
    {
        if (!this.tabsEnabled)
        {
            return;
        }

        this.iconBar.relative(this).w(20).column(0).stretch();
        this.editor.relative(this);
        this.layoutBars(true, this.hasSidebar(), false);
    }

    /** Places the editor between the tab strip and the column of icons, either of which can be left out. */
    protected void layoutBars(boolean tabs, boolean sidebar, boolean left)
    {
        int top = tabs ? UIDataTabs.TABS_HEIGHT_PX : 0;
        int side = sidebar ? 20 : 0;

        this.tabsShown = tabs;
        this.tabBar.setVisible(tabs);
        this.iconBar.setVisible(sidebar);
        this.iconBar.x(left ? 0F : 1F, left ? 0 : -20).y(top).h(1F, -top);
        this.editor.x(left ? side : 0).y(top).w(1F, -side).h(1F, -top);
    }

    /** Whether the strip is on screen; an interface without it still has its tabs */
    public boolean areTabsShown()
    {
        return this.tabsShown;
    }

    public boolean areTabsEnabled()
    {
        return this.tabsEnabled;
    }

    /**
     * The tab strip shows every data panel's tabs, so switching panels has to rebuild
     * it: another panel may have opened or closed tabs since this one was last shown.
     */
    @Override
    public void appear()
    {
        super.appear();

        /* Opening a project that lives in another panel consumes this one's Home tab,
         * so the workspace may come back with nothing left to show */
        if (this.isWorkspace() && this.tabs.isEmpty())
        {
            this.tabs.add(new DataTab(null));
            this.currentTab = -1;
            this.switchTab(0);
        }

        if (this.tabBar != null)
        {
            this.tabBar.sync();
        }

        /* The panel is shown again (the dashboard was in view, for one): the periodic save counts from now. The timer kept the time of the last save, so after a while away it was expired and the first
         * frame saved the project and announced it */
        int seconds = BBSSettings.editorPeriodicSave.get();

        if (seconds > 0)
        {
            this.savingTimer.mark(seconds * 1000L);
        }
    }

    /**
     * Drop a tab without the close handling: the caller is replacing it rather than
     * closing it, so an emptied workspace must not bounce straight back to Home.
     */
    public void dropTab(int index)
    {
        if (!this.tabsEnabled || index < 0 || index >= this.tabs.size())
        {
            return;
        }

        this.tabs.remove(index);

        if (this.currentTab >= index)
        {
            this.currentTab--;
        }

        if (this.currentTab < 0 && !this.tabs.isEmpty())
        {
            this.currentTab = 0;
        }

        if (this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public IKey getNewTabLabel()
    {
        return UIKeys.PANELS_TABS_NEW_TAB;
    }

    public Icon getTabIcon(DataTab tab)
    {
        return Icons.FOLDER;
    }

    public DataTab getCurrentDataTab()
    {
        return this.currentTab >= 0 && this.currentTab < this.tabs.size() ? this.tabs.get(this.currentTab) : null;
    }

    public boolean isNewTab(DataTab tab)
    {
        return tab != null && tab.dataId == null;
    }

    public void addTab()
    {
        if (!this.tabsEnabled)
        {
            this.openDataManager();

            return;
        }

        if (!this.isWorkspace())
        {
            this.openWorkspaceHome();

            return;
        }

        this.tabs.add(new DataTab(null));
        this.switchTab(this.tabs.size() - 1);
    }

    public void closeTab(DataTab tab)
    {
        if (tab == null)
        {
            return;
        }

        int index = this.tabs.indexOf(tab);

        if (index >= 0)
        {
            this.closeTab(index);
        }
    }

    public void closeTab(int index)
    {
        if (!this.tabsEnabled || index < 0 || index >= this.tabs.size())
        {
            return;
        }

        if (this.tabs.size() <= 1)
        {
            if (this.data != null)
            {
                this.save();
            }

            if (!this.isWorkspace())
            {
                this.tabs.clear();
                this.currentTab = -1;
                this.fill(null);
                this.openWorkspaceHome();

                return;
            }

            this.tabs.get(0).dataId = null;
            this.tabs.get(0).transientDocument = null;
            this.currentTab = 0;
            this.fill(null);

            return;
        }

        boolean wasCurrent = this.currentTab == index;

        if (wasCurrent && this.data != null)
        {
            this.save();
            this.fill(null);
        }

        this.tabs.remove(index);

        if (this.currentTab >= index)
        {
            this.currentTab = Math.max(0, this.currentTab - 1);
        }

        if (wasCurrent)
        {
            this.switchTab(this.currentTab, true);
        }
        else if (this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public void closeOtherTabs(DataTab tab)
    {
        int index = this.tabs.indexOf(tab);

        if (index >= 0)
        {
            this.closeTabsKeeping((i) -> i == index, index);
        }
    }

    public void closeTabsLeft(DataTab tab)
    {
        int index = this.tabs.indexOf(tab);

        if (index >= 0)
        {
            this.closeTabsKeeping((i) -> i >= index, index);
        }
    }

    public void closeTabsRight(DataTab tab)
    {
        int index = this.tabs.indexOf(tab);

        if (index >= 0)
        {
            this.closeTabsKeeping((i) -> i <= index, index);
        }
    }

    private void closeTabsKeeping(IntPredicate keep, int targetIndex)
    {
        if (!this.tabsEnabled || this.tabs.size() <= 1 || targetIndex < 0 || targetIndex >= this.tabs.size())
        {
            return;
        }

        if (this.data != null)
        {
            this.save();

            if (!keep.test(this.currentTab))
            {
                this.fill(null);
            }
        }

        DataTab target = this.tabs.get(targetIndex);
        ArrayList<DataTab> kept = new ArrayList<>();

        for (int i = 0; i < this.tabs.size(); i++)
        {
            if (keep.test(i))
            {
                kept.add(this.tabs.get(i));
            }
        }

        if (kept.isEmpty())
        {
            kept.add(target);
        }

        this.tabs.clear();
        this.tabs.addAll(kept);

        int newIndex = this.tabs.indexOf(target);

        if (newIndex < 0)
        {
            newIndex = 0;
        }

        this.currentTab = -1;
        this.switchTab(newIndex, true);
    }

    public void switchTab(DataTab tab)
    {
        if (!this.tabsEnabled || tab == null)
        {
            return;
        }

        int index = this.tabs.indexOf(tab);

        if (index >= 0)
        {
            this.switchTab(index);
        }
    }

    public void switchTab(int index)
    {
        if (!this.tabsEnabled || index < 0 || index >= this.tabs.size())
        {
            return;
        }

        this.switchTab(index, false);
    }

    private void switchTab(int index, boolean force)
    {
        if (!force && this.currentTab == index)
        {
            return;
        }

        if (this.currentTab >= 0 && this.currentTab < this.tabs.size() && this.data != null)
        {
            this.save();
            this.tabs.get(this.currentTab).dataId = this.data.getId();
        }

        this.currentTab = index;

        DataTab tab = this.tabs.get(index);

        if (tab.dataId == null)
        {
            this.fill(null);
        }
        else
        {
            this.requestData(tab.dataId);
        }
    }

    public void onDataRenamed(String from, String to)
    {
        if (!this.tabsEnabled || from == null || to == null || from.equals(to))
        {
            return;
        }

        boolean changed = false;

        for (DataTab tab : this.tabs)
        {
            if (from.equals(tab.dataId))
            {
                tab.dataId = to;
                changed = true;
            }
        }

        if (changed && this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public void onDataFolderRenamed(String fromPath, String name)
    {
        if (!this.tabsEnabled || fromPath == null || name == null || name.trim().isEmpty())
        {
            return;
        }

        String oldPrefix = fromPath + "/";
        int slash = fromPath.lastIndexOf('/');
        String parentPath = slash >= 0 ? fromPath.substring(0, slash + 1) : "";
        String newPrefix = parentPath + name + "/";
        boolean changed = false;

        for (DataTab tab : this.tabs)
        {
            if (tab.dataId != null && tab.dataId.startsWith(oldPrefix))
            {
                tab.dataId = newPrefix + tab.dataId.substring(oldPrefix.length());
                changed = true;
            }
        }

        if (changed && this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public void onDataRemoved(String id)
    {
        if (!this.tabsEnabled || id == null)
        {
            return;
        }

        boolean changed = false;

        for (DataTab tab : this.tabs)
        {
            if (id.equals(tab.dataId))
            {
                tab.dataId = null;
                changed = true;
            }
        }

        if (this.data != null && id.equals(this.data.getId()))
        {
            this.fill(null);

            return;
        }

        if (changed && this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public void onDataFolderRemoved(String path)
    {
        if (!this.tabsEnabled || path == null || path.isEmpty())
        {
            return;
        }

        String prefix = path.endsWith("/") ? path : path + "/";
        boolean changed = false;

        for (DataTab tab : this.tabs)
        {
            if (tab.dataId != null && tab.dataId.startsWith(prefix))
            {
                tab.dataId = null;
                changed = true;
            }
        }

        if (this.data != null && this.data.getId() != null && this.data.getId().startsWith(prefix))
        {
            this.fill(null);

            return;
        }

        if (changed && this.tabBar != null)
        {
            this.tabBar.sync();
        }
    }

    public T getData()
    {
        return this.data;
    }

    /** Opens a client-owned document without routing its identity through the server repository. */
    public void openTransientDocument(T document)
    {
        if (document == null)
        {
            throw new IllegalArgumentException("Document required");
        }
        this.loadGeneration++;
        for (int i = 0; i < this.tabs.size(); i++)
        {
            if (this.tabs.get(i).transientDocument == document)
            {
                this.switchTab(i);
                this.fill(document);
                return;
            }
        }
        if (this.data != null)
        {
            this.save();
        }
        DataTab tab = new DataTab(document.getId());
        tab.transientDocument = document;
        this.tabs.add(tab);
        this.currentTab = this.tabs.size() - 1;
        this.fill(document);
    }

    /**
     * Get the content type of this panel
     */
    public abstract ContentType getType();

    @Override
    protected UICRUDOverlayPanel createOverlayPanel()
    {
        return new UIDataOverlayPanel<>(this.getTitle(), this, this::pickData);
    }

    @Override
    protected void openDataManager()
    {
        super.openDataManager();
    }

    @Override
    public void pickData(String id)
    {
        if (this.tabsEnabled)
        {
            if (this.data != null && !Objects.equals(this.data.getId(), id))
            {
                this.save();
            }

            if (this.currentTab < 0 || this.currentTab >= this.tabs.size())
            {
                if (this.tabs.isEmpty())
                {
                    this.tabs.add(new DataTab(null));
                }

                this.currentTab = 0;
            }

            this.tabs.get(this.currentTab).transientDocument = null;
            this.tabs.get(this.currentTab).dataId = id;
            this.requestData(id);

            if (this.tabBar != null)
            {
                this.tabBar.sync();
            }

            return;
        }

        this.save();
        this.requestData(id);
    }

    public void requestData(String id)
    {
        long generation = ++this.loadGeneration;
        DataTab tab = this.getCurrentDataTab();
        if (tab != null && tab.transientDocument != null && Objects.equals(tab.transientDocument.getId(), id))
        {
            this.fill((T) tab.transientDocument);
            return;
        }
        this.getType().getRepository().load(id, (data) ->
        {
            if (generation == this.loadGeneration && (!this.tabsEnabled || this.getCurrentDataTab() == tab))
            {
                /* A project that cannot be loaded (deleted from outside, corrupt, or listed by the trail of another world) used to leave the screen as it was, with no word */
                if (data == null && id != null && this.getContext() != null)
                {
                    this.getContext().notifyError(UIKeys.PANELS_MODALS_LOAD_FAILED.format(id));
                    ProjectTrail.remove(this.getType().getId(), id);
                }

                this.fill((T) data);
            }
        });
    }

    /* Data population */

    public void fill(T data)
    {
        this.data = data;

        DataTab current = this.getCurrentDataTab();
        if (data != null && (current == null || current.transientDocument != data))
        {
            ProjectTrail.add(this.getType().getId(), data.getId());
        }

        if (this.tabsEnabled && this.currentTab >= 0 && this.currentTab < this.tabs.size())
        {
            this.tabs.get(this.currentTab).dataId = data == null ? null : data.getId();
        }

        this.saveIcon.setEnabled(data != null);
        this.editor.setVisible(data != null);
        this.overlay.dupe.setEnabled(data != null);
        this.overlay.rename.setEnabled(data != null);
        this.overlay.remove.setEnabled(data != null);

        this.fillData(data);

        if (data != null && data.getId() != null)
        {
            this.overlay.namesList.setCurrentFile(data.getId());
        }

        if (this.tabsEnabled && this.tabBar != null)
        {
            this.tabBar.sync();
        }

        this.savingTimer.mark(BBSSettings.editorPeriodicSave.get() * 1000L);
    }

    protected abstract void fillData(T data);

    public void fillDefaultData(T data)
    {}

    public void fillNames(Collection<String> names)
    {
        String value;

        if (this.tabsEnabled)
        {
            DataTab tab = this.getCurrentDataTab();

            value = tab == null ? null : tab.dataId;
        }
        else
        {
            value = this.data == null ? null : this.data.getId();
        }

        if (value == null && this.data != null)
        {
            value = this.data.getId();

            if (this.tabsEnabled)
            {
                DataTab tab = this.getCurrentDataTab();

                if (tab != null && tab.dataId == null)
                {
                    tab.dataId = value;
                }
            }
        }

        this.overlay.namesList.fill(names);

        if (value != null)
        {
            this.overlay.namesList.setCurrentFile(value);
        }
    }

    @Override
    public void resize()
    {
        super.resize();

        if (!this.openedBefore && this.getContext() != null && this.shouldAutoOpenListOnFirstResize())
        {
            this.openDataManager();

            this.openedBefore = true;
        }
    }

    /** If false, the list overlay is not auto-opened when the panel is first shown. Default true. */
    protected boolean shouldAutoOpenListOnFirstResize()
    {
        return true;
    }

    @Override
    public void requestNames()
    {
        UIDataUtils.requestNames(this.getType(), this::fillNames);
    }

    /** @return whether this panel tracks unsaved changes accurately enough to gate periodic autosaves */
    protected boolean supportsDirtyTracking()
    {
        return false;
    }

    /** @return whether the data that is open has changes that are not saved yet (the menu bar marks it); the panels that can tell say so */
    public boolean hasUnsavedChanges()
    {
        return false;
    }

    /** A save the user asked for (the shortcut or the save icon): the same save, with the toast that confirms it */
    public void saveManually()
    {
        if (!this.update && this.data != null && this.editor.isEnabled() && BbsOpClientState.canEditPanel(this))
        {
            this.saveFeedback.request();
            this.forceSave();
            this.dashboard.getEasterEggs().onDocumentSaved(this.data);
            this.confirmFinishedSave();
        }
    }

    /** Confirms a save that ended at once; one that is still being written took the confirmation, and gives it when it ends. */
    private void confirmFinishedSave()
    {
        UIContext context = this.getContext();

        if (this.saveFeedback.take() && context != null)
        {
            this.notifySaved(context);
        }
    }

    /** For a save that was not done: the user is not told that it was. */
    protected void dropSaveConfirmation()
    {
        this.saveFeedback.take();
    }

    private void onSaveFinished(T document, String id, boolean confirm, boolean written)
    {
        boolean open = this.data == document;

        if (!written)
        {
            if (open)
            {
                this.onSaveFailed();
            }

            DocumentSaveFeedback.notifyFailed(id);
        }
        else if (confirm && open && this.getContext() != null)
        {
            this.notifySaved(this.getContext());
        }
    }

    /** The open document was not written: a panel that tracks unsaved changes has them again. */
    protected void onSaveFailed()
    {}

    /** Tells the user the document was saved; a panel can show it its own way. */
    protected void notifySaved(UIContext context)
    {
        context.notifySuccess(UIKeys.PANELS_SAVED_NOTIFICATION.format(this.data.getId()));
    }

    public void save()
    {
        if (!this.update && this.data != null && this.editor.isEnabled())
        {
            this.forceSave();
        }
    }

    public void forceSave()
    {
        /* Saves go to the world that is open now, which would copy there a document of another one */
        if (this.dashboard.worldSession != BBSModClient.getWorldSession())
        {
            this.dropSaveConfirmation();

            return;
        }

        if (!BbsOpClientState.canEditPanel(this))
        {
            return;
        }

        if (this.data != null && this.data.getEditBinding() != null)
        {
            this.data.getEditBinding().requestSave();

            return;
        }

        DataTab tab = this.getCurrentDataTab();
        if (tab != null && tab.transientDocument == this.data)
        {
            return;
        }

        T document = this.data;
        String id = document.getId();
        boolean confirm = this.saveFeedback.take();

        this.getType().getRepository().save(id, document.toData().asMap(), (written) ->
            Minecraft.getInstance().execute(() -> this.onSaveFinished(document, id, confirm, written)));
    }

    @Override
    public void open()
    {
        super.open();

        int seconds = BBSSettings.editorPeriodicSave.get();

        if (seconds > 0)
        {
            this.savingTimer.mark(seconds * 1000L);
        }
    }

    @Override
    public void close()
    {
        super.close();

        this.save();
    }

    @Override
    public void render(UIContext context)
    {
        if (this.data == null && this.hasSidebar())
        {
            double ticks = context.getTickTransition() % 15D;
            double factor = Math.abs(ticks / 15D * 2 - 1F);

            int x = this.openOverlay.area.x - 10 + (int) Interpolations.SINE_INOUT.interpolate(-10, 0, factor);
            int y = this.openOverlay.area.my();

            context.batcher.icon(Icons.ARROW_RIGHT, x, y, 0.5F, 0.5F);
        }

        super.render(context);

        if (!this.editor.isEnabled() && this.data != null)
        {
            this.renderLockedArea(context);
        }

        this.checkPeriodicSave(context);
    }

    private void checkPeriodicSave(UIContext context)
    {
        if (this.data == null)
        {
            return;
        }

        int seconds = BBSSettings.editorPeriodicSave.get();

        if (seconds > 0)
        {
            if (this.savingTimer.check() && this.canSave(context))
            {
                this.savingTimer.mark(seconds * 1000L);

                if (this.supportsDirtyTracking() && !this.hasUnsavedChanges())
                {
                    return;
                }

                if (this.data instanceof Film film && CollabFilmClientNetwork.isConnected() && Minecraft.getInstance().getSingleplayerServer() == null)
                {
                    CollabFilmCache.writePeriodicClientBackup(film);
                }
                else
                {
                    this.saveFeedback.request();
                    this.save();
                    this.confirmFinishedSave();
                }
            }
        }
    }

    protected boolean canSave(UIContext context)
    {
        return true;
    }
}
