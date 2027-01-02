package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.browser.TextureBrowserPreferences;
import mchorse.bbs_mod.textures.browser.TextureBrowserState;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Windows Explorer style texture browser orchestrator.
 */
public class UITextureBrowser extends UIElement implements IFolderTreeHost, IImportPathProvider
{
    public static final int TOP_BAR_H = 48;
    public static final int STATUS_BAR_H = 18;

    public final UITexturePicker picker;

    /* Tabs Bar at the very top (Windows 11 Explorer style) */
    public final UITextureBrowserTabs tabs;
    private final List<TextureTab> tabList = new ArrayList<>();
    private int currentTabIndex = 0;
    private final TextureBrowserActions actions = new TextureBrowserActions(this);
    public final TextureBrowserListing listing = new TextureBrowserListing();
    public final TextureBrowserImages images = new TextureBrowserImages();
    public final TextureBrowserNavigation navigation = new TextureBrowserNavigation(this);
    public final TextureBrowserDrag drag = new TextureBrowserDrag(this);
    public final TextureBrowserTransfers transfers = new TextureBrowserTransfers(this);
    private List<Link> pendingSelection = List.of();
    private double pendingScroll;
    private boolean pendingScrollToSelection;
    private final TextureBrowserDocuments documents = new TextureBrowserDocuments(this);

    /* Top navigation toolbar */
    public final UIElement topBar;
    public final UIIcon back;
    public final UIIcon up;
    public final UIIcon forward;
    public final UIIcon history;
    public final UIIcon refresh;
    public final UIIcon view;
    public final UIBreadcrumbs crumbs;
    public final UITextbox manualPath;
    public final UITextbox search;
    public final UIIcon sortBtn;
    public final UIIcon newBtn;

    /* Layout components */
    public final UIElement leftSidebar;
    public final UIFolderTree tree;
    public final UITextureGrid grid;
    public final UIElement rightSidebar;
    public final UITextureInfoPanel info;

    private final TextureBrowserLayout layout;
    private TextureBrowserToolbar toolbar;

    /* Editor view components */
    public final UIElement editorContainer;
    public final UITextureEditorTools tools;

    private final UIHomeBackground homeBackground = new UIHomeBackground();

    /* Navigation & state */
    private Link currentPath = new Link("", "");
    private final List<TextureEntry> entries = new ArrayList<>();
    private TextureSort sort = TextureSort.NAME;
    private String query = "";
    private long assetRevision = -1L;

    public UITextureBrowser(UITexturePicker picker)
    {
        this.picker = picker;
        TexturePins.migrate();

        /* 1. Tabs bar */
        this.tabs = new UITextureBrowserTabs(this);
        this.tabs.relative(this).x(0).y(0).w(1F).h(UITextureBrowserTabs.TABS_HEIGHT);

        TextureTab initialTab = new TextureTab(this.currentPath);
        this.tabList.add(initialTab);
        this.tabs.sync();

        /* 2. Top Navigation Bar */
        this.topBar = new UIElement();
        this.topBar.relative(this).x(0).y(UITextureBrowserTabs.TABS_HEIGHT).w(1F).h(TOP_BAR_H);

        this.back = TextureEditorStyle.icon(Icons.ARROW_LEFT, UIKeys.TEXTURES_BROWSER_BACK, (b) -> this.goBack());
        this.back.tooltip(UIKeys.TEXTURES_BROWSER_BACK, Direction.BOTTOM);
        this.back.wh(TOP_BAR_H, TOP_BAR_H);

        this.forward = TextureEditorStyle.icon(Icons.ARROW_RIGHT, UIKeys.TEXTURES_BROWSER_FORWARD, b -> this.navigation.move(1));
        this.forward.tooltip(UIKeys.TEXTURES_BROWSER_FORWARD, Direction.BOTTOM);
        this.history = TextureEditorStyle.icon(Icons.ARROW_DOWN, UIKeys.TEXTURES_BROWSER_HISTORY, b -> this.navigation.openHistory());
        this.history.tooltip(UIKeys.TEXTURES_BROWSER_HISTORY, Direction.BOTTOM);
        this.refresh = TextureEditorStyle.icon(Icons.REFRESH, UIKeys.TEXTURES_BROWSER_REFRESH, b -> this.reload());
        this.refresh.tooltip(UIKeys.TEXTURES_BROWSER_REFRESH, Direction.BOTTOM);
        this.view = TextureEditorStyle.icon(Icons.GALLERY, UIKeys.TEXTURES_BROWSER_VIEW, b -> this.navigation.openViewMenu());
        this.view.tooltip(UIKeys.TEXTURES_BROWSER_VIEW, Direction.BOTTOM);
        this.up = TextureEditorStyle.icon(Icons.ARROW_UP, UIKeys.TEXTURES_BROWSER_UP, (b) -> this.goUp());
        this.up.tooltip(UIKeys.TEXTURES_BROWSER_UP, Direction.BOTTOM);
        this.up.wh(TOP_BAR_H, TOP_BAR_H);

        this.crumbs = new UIBreadcrumbs(this);
        this.manualPath = new UITextbox(this::onManualPathSubmit)
        {
            @Override
            public boolean subKeyPressed(UIContext context)
            {
                if (this.isFocused() && context.isPressed(InputCodes.KEY_ESCAPE))
                {
                    UITextureBrowser.this.crumbs.setVisible(true);
                    this.setVisible(false);
                    context.unfocus();

                    return true;
                }

                return super.subKeyPressed(context);
            }
        };
        this.manualPath.delayedInput();
        this.manualPath.setVisible(false);

        this.search = new UITextbox(this::onSearch);
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.tooltip(UIKeys.TEXTURES_BROWSER_SEARCH_HELP);

        this.sortBtn = TextureEditorStyle.icon(Icons.FILTER, UIKeys.TEXTURES_BROWSER_SORT, (b) -> this.openSortMenu());
        this.sortBtn.tooltip(UIKeys.TEXTURES_BROWSER_SORT, Direction.BOTTOM);
        this.sortBtn.wh(TOP_BAR_H, TOP_BAR_H);

        this.newBtn = TextureEditorStyle.icon(Icons.ADD, UIKeys.SELECTION_NEW, this::openNewMenu);
        this.newBtn.tooltip(UIKeys.SELECTION_NEW, Direction.BOTTOM);
        this.newBtn.wh(TOP_BAR_H, TOP_BAR_H);

        this.topBar.add(this.crumbs, this.manualPath, this.search);
        this.layoutTopBar();

        /* 3. Center Grid */
        this.grid = new UITextureGrid(this);

        /* 4. Left Tree Sidebar */
        this.leftSidebar = new UIElement();
        this.tree = new UIFolderTree(this);
        this.tree.full(this.leftSidebar);
        this.leftSidebar.add(this.tree);

        /* 5. Right Info Sidebar */
        this.rightSidebar = new UIElement();
        this.info = new UITextureInfoPanel(this);
        this.info.full(this.rightSidebar);
        this.rightSidebar.add(this.info);

        this.tools = new UITextureEditorTools(this);
        this.editorContainer = this.tools;
        this.editorContainer.setVisible(false);

        this.add(this.tabs, this.topBar, this.editorContainer);
        this.layout = new TextureBrowserLayout(this);

        this.keys().register(Keys.CUT, this.actions::cutSelected).active(() -> !this.isCurrentTabEditor() && !this.grid.getSelected().isEmpty());
        this.keys().register(Keys.COPY, this::copySelected).active(() -> !this.isCurrentTabEditor() && !this.grid.getSelected().isEmpty());
        this.keys().register(Keys.PASTE, this::paste).active(() -> !this.isCurrentTabEditor() && this.canPaste());
        this.keys().register(Keys.DELETE, this::deleteSelected).active(() -> !this.isCurrentTabEditor() && !this.grid.getSelected().isEmpty());
        this.keys().register(Keys.CYCLE_PANELS, () ->
            this.switchTab(MathUtils.cycler(this.currentTabIndex + (Window.isShiftPressed() ? -1 : 1), this.tabList)))
            .inside().category(UIKeys.TEXTURES_KEYS_CATEGORY);

        this.updateLayout();
    }

    public void layoutTopBar()
    {
        if (this.toolbar == null)
        {
            this.toolbar = new TextureBrowserToolbar(this);
        }

        this.toolbar.layout();
    }

    public void updateLayout()
    {
        this.resize();
    }

    @Override
    protected void afterResizeApplied()
    {
        if (this.layout != null)
        {
            this.layout.apply();
        }
    }

    /* Tab management */

    public List<TextureTab> getTabs()
    {
        return this.tabList;
    }

    public int getCurrentTabIndex()
    {
        return this.currentTabIndex;
    }

    public TextureTab getCurrentTab()
    {
        if (this.currentTabIndex >= 0 && this.currentTabIndex < this.tabList.size())
        {
            return this.tabList.get(this.currentTabIndex);
        }

        return null;
    }

    public boolean isCurrentTabEditor()
    {
        TextureTab tab = this.getCurrentTab();

        return tab != null && tab.isEditor();
    }

    public UITextureEditor getCurrentEditor()
    {
        TextureTab tab = this.getCurrentTab();

        return tab != null ? tab.getEditor() : null;
    }

    public boolean canCloseTab()
    {
        return this.tabList.size() > 1 || this.isCurrentTabEditor();
    }

    public void newTab()
    {
        this.openTab(new Link("", ""));
    }

    @Override
    public void openTab(Link path)
    {
        this.saveView();
        TextureTab tab = new TextureTab(path == null ? new Link("", "") : path);

        this.tabList.add(tab);
        this.switchTab(this.tabList.size() - 1);
    }

    public void duplicateTab(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            this.saveView();
            TextureTab copy = this.tabList.get(index).copy();

            this.tabList.add(index + 1, copy);
            this.activateTab(index + 1);
        }
    }

    public void refreshView()
    {
        TextureTab active = this.getCurrentTab();
        boolean isEditor = active != null && active.isEditor();

        this.topBar.setVisible(!isEditor);
        this.leftSidebar.setVisible(!isEditor);
        this.grid.setVisible(!isEditor);
        this.rightSidebar.setVisible(!isEditor);
        this.editorContainer.setVisible(isEditor);

        if (isEditor)
        {
            this.listing.cancel();
            this.tools.showEditor(active.getEditor());
        }
        else if (active != null)
        {
            this.currentPath = active.getPath();
            this.crumbs.setPath(this.currentPath);
            TextureBrowserState.Visit visit = active.getState().current();
            this.query = visit.query;
            this.search.setText(this.query);
            this.grid.setCellSize(this.preferences().cellSize.get());
            this.sort = TextureSort.byId(this.preferences().sort.get());
            this.requestEntries(visit.selected, visit.scroll);
            this.tree.reveal(this.currentPath);


        }

        this.tabs.sync();
        this.resize();
    }

    public void switchTab(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            TextureTab oldTab = this.getCurrentTab();

            if (oldTab != null && oldTab.isEditor())
            {
                oldTab.getEditor().finishStroke();
            }

            this.saveView();
            this.drag.cancel();

            this.activateTab(index);
        }
    }

    public void activateTab(int index)
    {
        this.currentTabIndex = index;
        this.refreshView();
    }

    public void closeTab(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            this.documents.close(List.of(this.tabList.get(index)), () -> {});
        }
    }

    public void closeOtherTabs(int keepIndex)
    {
        if (keepIndex >= 0 && keepIndex < this.tabList.size())
        {
            List<TextureTab> closing = new ArrayList<>(this.tabList);
            closing.remove(keepIndex);
            this.documents.close(closing, () -> {});
        }
    }

    public void closeTabsLeft(int index)
    {
        if (index > 0 && index < this.tabList.size())
        {
            this.documents.close(this.tabList.subList(0, index), () -> {});
        }
    }

    public void closeTabsRight(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            this.documents.close(this.tabList.subList(index + 1, this.tabList.size()), () -> {});
        }
    }

    public void closeDocuments(Runnable onComplete)
    {
        List<TextureTab> editors = new ArrayList<>();

        for (TextureTab tab : this.tabList)
        {
            if (tab.isEditor())
            {
                editors.add(tab);
            }
        }

        this.documents.close(editors, onComplete);
    }

    public void closeAffectedDocuments(List<Link> links, Runnable onComplete)
    {
        this.documents.closeAffected(links, onComplete);
    }

    public void closeAffectedDocuments(List<Link> links, Runnable onComplete, Runnable onCancel)
    {
        this.documents.closeAffected(links, onComplete, onCancel);
    }

    public void relocateDocuments(Link from, Link to)
    {
        this.documents.relocate(from, to);
    }

    public void selectWhenReady(Link link)
    {
        this.pendingSelection = link == null ? List.of() : List.of(link);
        this.pendingScrollToSelection = link != null;
    }

    public void selectByLink(Link link)
    {
        if (this.listing.isLoading())
        {
            this.selectWhenReady(link);
            this.info.set(link);
            return;
        }

        if (link == null)
        {
            this.grid.clearSelection();
            this.info.set(null);
            return;
        }

        TextureTab tab = this.getCurrentTab();

        if (tab != null && !tab.isEditor())
        {
            tab.setSelected(link);
        }

        for (TextureEntry entry : this.entries)
        {
            if (entry.link().equals(link))
            {
                this.grid.select(entry, false);
                this.grid.scrollTo(link);
                this.info.set(link);
                return;
            }
        }

        this.info.set(link);
    }

    public Link getPath()
    {
        return this.currentPath;
    }

    public void setPath(Link path)
    {
        this.navigate(path);
    }

    @Override
    public Link getCurrent()
    {
        return this.currentPath;
    }

    public List<TextureEntry> getEntries()
    {
        return this.entries;
    }

    public void setInfo(Link link)
    {
        this.info.set(link);
    }

    @Override
    public void navigate(Link link)
    {
        this.saveView();
        this.drag.cancel();
        this.currentPath = TextureEntry.folderLink(link);
        TextureTab tab = this.getCurrentTab();

        if (tab != null)
        {
            tab.setPath(this.currentPath);
        }

        BBSSettings.textureBrowser.touch(this.currentPath);
        this.manualPath.setVisible(false);
        this.crumbs.setVisible(true);
        this.refreshView();
    }

    public void pick(Link link)
    {
        if (this.picker != null)
        {
            this.picker.pick(link);
        }
    }

    public void goBack()
    {
        this.navigation.move(-1);
    }

    public void goUp()
    {
        if (this.currentPath.path.isEmpty())
        {
            this.navigate(new Link("", ""));
        }
        else
        {
            Link parent = TextureEntry.folderLink(this.currentPath.parent());

            this.navigate(parent);
        }
    }

    public void editPath()
    {
        this.crumbs.setVisible(false);
        this.manualPath.setVisible(true);
        this.manualPath.setText(this.currentPath.toString());
        this.manualPath.textbox.moveCursorToEnd();

        UIContext context = this.getContext();

        if (context != null)
        {
            context.focus(this.manualPath);
        }
    }

    private void onManualPathSubmit(String text)
    {
        if (!this.manualPath.isVisible())
        {
            return;
        }

        this.crumbs.setVisible(true);
        this.manualPath.setVisible(false);

        if (text != null && !text.trim().isEmpty())
        {
            String trimmed = text.trim();

            if (!trimmed.equals(this.currentPath.toString()))
            {
                this.navigation.submitPath(trimmed);
            }
        }
    }

    private void onSearch(String text)
    {
        this.query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        this.refreshEntries(false);
    }

    private void openSortMenu()
    {
        this.navigation.openSortMenu();
    }

    public void setSort(TextureSort sort)
    {
        this.sort = sort;
        this.preferences().sort.set(sort.id);
        this.refreshEntries(true);
    }

    public void toggleSort()
    {
        this.setSort(TextureSort.values()[(this.sort.ordinal() + 1) % TextureSort.values().length]);
    }

    public TextureBrowserPreferences.Folder preferences()
    {
        return BBSSettings.textureBrowser.folder(this.currentPath);
    }

    public TextureBrowserActions actions()
    {
        return this.actions;
    }

    public void saveView()
    {
        TextureTab tab = this.getCurrentTab();

        if (tab == null || tab.isEditor() || !tab.getPath().equals(this.currentPath))
        {
            return;
        }

        TextureBrowserState.Visit visit = tab.getState().current();
        visit.query = this.query;
        visit.selected = this.listing.isLoading() ? this.pendingSelection : this.grid.getSelected().stream().map(TextureEntry::link).toList();
        visit.scroll = this.listing.isLoading() ? this.pendingScroll : this.grid.scroll.getScroll();
    }

    public void refreshEntries()
    {
        this.refreshEntries(true);
    }

    private void refreshEntries(boolean preserveView)
    {
        List<Link> selected = preserveView ? (this.listing.isLoading() ? this.pendingSelection : this.grid.getSelected().stream().map(TextureEntry::link).toList()) : List.of();
        this.requestEntries(selected, preserveView ? (this.listing.isLoading() ? this.pendingScroll : this.grid.scroll.getScroll()) : 0D);
    }

    private void requestEntries(List<Link> selected, double scroll)
    {
        this.pendingSelection = List.copyOf(selected);
        this.pendingScroll = scroll;
        this.pendingScrollToSelection = false;
        this.grid.clearSelection();
        this.info.set(null);
        this.entries.clear();
        TextureBrowserPreferences.Folder preferences = this.preferences();
        this.listing.request(this.currentPath, this.query, !this.query.isBlank() && preferences.recursive.get(), this.sort, preferences.descending.get());
    }

    public void reload()
    {
        this.images.clear();
        this.refreshEntries();
        this.tree.refresh();
    }

    private void pollListing()
    {
        try
        {
            TextureBrowserListing.Result result = this.listing.poll();

            if (result != null)
            {
                this.entries.addAll(result.entries());
                this.grid.restoreSelection(this.pendingSelection);

                if (this.pendingScrollToSelection && !this.pendingSelection.isEmpty())
                {
                    this.grid.scrollTo(this.pendingSelection.get(0));
                }
                else
                {
                    this.grid.scroll.setScroll(this.pendingScroll);
                }

                this.pendingSelection = List.of();
                this.pendingScrollToSelection = false;
            }
        }
        catch (Exception exception)
        {
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    public void refreshResources()
    {
        long revision = BBSResources.getAssetRevision();

        if (revision != this.assetRevision && !this.isCurrentTabEditor())
        {
            this.assetRevision = revision;
            this.refreshEntries(true);
            this.tree.refresh();
        }
    }

    public void pickTexture(Link link)
    {
        if (this.picker != null)
        {
            this.picker.selectCurrent(link);
        }
    }

    public void openInEditor(Link link)
    {
        this.documents.openInEditor(link);
    }

    public void openNewMenu(UIIcon button)
    {
        this.actions.openNewMenu(button);
    }

    public void fillBlankContextMenu(ContextMenuManager menu)
    {
        this.actions.fillBlankContextMenu(menu);
    }

    public void renameSelected()
    {
        this.grid.beginRename();
    }

    public void duplicateSelected()
    {
        this.actions.duplicateSelected();
    }

    public void deleteSelected()
    {
        this.actions.deleteSelected();
    }

    public void cutSelected()
    {
        this.actions.cutSelected();
    }

    public void copySelected()
    {
        this.actions.copySelected();
    }

    public void paste()
    {
        this.actions.paste();
    }

    public boolean canPaste()
    {
        return this.actions.canPaste();
    }

    @Override
    public void render(UIContext context)
    {
        this.refreshResources();
        this.pollListing();
        this.images.beginFrame();
        this.transfers.poll();
        this.navigation.updateButtons();
        this.toolbar.update();
        TextureBrowserRenderer.renderBackground(this, context);
        super.render(context);
        this.drag.render(context);
    }

    @Override
    protected IUIElement childrenMouseReleased(UIContext context)
    {
        return this.drag.release(context) ? this : super.childrenMouseReleased(context);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.isCurrentTabEditor() && this.area.isInside(context) && (context.mouseButton == 3 || context.mouseButton == 4))
        {
            this.navigation.move(context.mouseButton == 3 ? -1 : 1);
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected IUIElement childrenKeyPressed(UIContext context)
    {
        return this.navigation.keyPressed(context) ? this : super.childrenKeyPressed(context);
    }

    @Override
    public File getImporterPath()
    {
        if (!this.canBeSeen() || this.isCurrentTabEditor())
        {
            return null;
        }

        Link current = this.getPath();

        if (TextureFiles.isReadOnly(current))
        {
            return null;
        }

        File folder = TextureFiles.file(current);

        if (folder != null && !folder.exists())
        {
            folder.mkdirs();
        }

        return folder;
    }

    @Override
    public void onFilesImported()
    {
        this.reload();
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        this.saveView();
        this.listing.cancel();
        this.images.clear();
        this.drag.cancel();
        super.onRemove(parent);
    }

    public UIHomeBackground getHomeBackground()
    {
        return this.homeBackground;
    }
}
