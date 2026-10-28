package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Windows Explorer style texture browser orchestrator.
 */
public class UITextureBrowser extends UIElement implements IFolderTreeHost
{
    public static final int TOP_BAR_H = 24;
    public static final int STATUS_BAR_H = 18;

    public final UITexturePicker picker;

    /* Tabs Bar at the very top (Windows 11 Explorer style) */
    public final UITextureBrowserTabs tabs;
    private final List<TextureTab> tabList = new ArrayList<>();
    private int currentTabIndex = 0;
    private final TextureBrowserActions actions = new TextureBrowserActions(this);
    private final TextureBrowserDocuments documents = new TextureBrowserDocuments(this);

    /* Top navigation toolbar */
    public final UIElement topBar;
    public final UIIcon back;
    public final UIIcon up;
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

        this.back = new UIIcon(Icons.ARROW_LEFT, (b) -> this.goBack());
        this.back.tooltip(UIKeys.GENERAL_CANCEL, Direction.BOTTOM);
        this.back.wh(TOP_BAR_H, TOP_BAR_H);

        this.up = new UIIcon(Icons.ARROW_UP, (b) -> this.goUp());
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

        this.sortBtn = new UIIcon(Icons.FILTER, (b) -> this.openSortMenu());
        this.sortBtn.tooltip(UIKeys.TEXTURES_BROWSER_SORT, Direction.BOTTOM);
        this.sortBtn.wh(TOP_BAR_H, TOP_BAR_H);

        this.newBtn = new UIIcon(Icons.ADD, this::openNewMenu);
        this.newBtn.tooltip(UIKeys.SELECTION_NEW, Direction.BOTTOM);
        this.newBtn.wh(TOP_BAR_H, TOP_BAR_H);

        UIElement navButtons = UI.row(2, this.back, this.up);
        navButtons.relative(this.topBar).x(4).y(0).w(TOP_BAR_H * 2 + 4).h(TOP_BAR_H);

        this.topBar.add(navButtons, this.crumbs, this.manualPath, this.search, this.sortBtn, this.newBtn);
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
        if (this.picker != null && this.picker.isCanBeClosed())
        {
            this.picker.close.wh(UITextureBrowserTabs.TABS_HEIGHT - 2, UITextureBrowserTabs.TABS_HEIGHT - 2).relative(this.tabs).x(1F, -(UITextureBrowserTabs.TABS_HEIGHT + 2)).y(1);

            if (!this.picker.close.hasParent())
            {
                this.tabs.add(this.picker.close);
            }
        }

        int navW = TOP_BAR_H * 2 + 4;
        int rightOffset = 4;

        this.newBtn.wh(TOP_BAR_H - 2, TOP_BAR_H - 2).relative(this.topBar).x(1F, -(rightOffset + TOP_BAR_H - 2)).y(1);
        rightOffset += TOP_BAR_H + 2;

        this.sortBtn.wh(TOP_BAR_H - 2, TOP_BAR_H - 2).relative(this.topBar).x(1F, -(rightOffset + TOP_BAR_H - 2)).y(1);
        rightOffset += TOP_BAR_H + 4;

        if (this.picker != null && this.picker.multi != null && this.picker.multi.hasParent())
        {
            int multiW = 86;
            this.picker.multi.relative(this.topBar).x(1F, -(rightOffset + multiW)).y(2).w(multiW).h(TOP_BAR_H - 4);
            rightOffset += multiW + 4;
        }

        int searchW = 140;
        this.search.relative(this.topBar).x(1F, -(rightOffset + searchW)).y(2).w(searchW).h(TOP_BAR_H - 4).anchorX(0F);
        rightOffset += searchW + 6;

        int leftOffset = navW + 6;
        int centerW = -(leftOffset + rightOffset);

        this.crumbs.relative(this.topBar).x(leftOffset).y(2).w(1F, centerW).h(TOP_BAR_H - 4);
        this.manualPath.relative(this.topBar).x(leftOffset).y(2).w(1F, centerW).h(TOP_BAR_H - 4);

        this.resize();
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
        TextureTab tab = new TextureTab(path == null ? new Link("", "") : path);

        this.tabList.add(tab);
        this.switchTab(this.tabList.size() - 1);
    }

    public void duplicateTab(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            TextureTab copy = this.tabList.get(index).copy();

            this.tabList.add(index + 1, copy);
            this.switchTab(index + 1);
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
            this.tools.showEditor(active.getEditor());
        }
        else if (active != null)
        {
            this.currentPath = active.getPath();
            this.crumbs.setPath(this.currentPath);
            this.search.setText("");
            this.query = "";
            this.refreshEntries();
            this.tree.reveal(this.currentPath);

            if (active.getSelected() != null)
            {
                this.selectByLink(active.getSelected());
            }
            else
            {
                this.grid.clearSelection();
                this.info.set(null);
            }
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

            if (oldTab != null && !oldTab.isEditor() && !this.grid.getSelected().isEmpty())
            {
                oldTab.setSelected(this.grid.getSelected().get(0).link());
            }

            this.currentTabIndex = index;
            this.refreshView();
        }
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

    public void relocateDocuments(Link from, Link to)
    {
        this.documents.relocate(from, to);
    }

    public void selectByLink(Link link)
    {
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
        this.currentPath = path == null ? new Link("", "") : path;

        TextureTab tab = this.getCurrentTab();

        if (tab != null)
        {
            tab.setPath(this.currentPath);
        }

        this.grid.clearSelection();
        this.info.set(null);
        this.crumbs.setPath(this.currentPath);
        this.refreshEntries();
        this.tree.reveal(this.currentPath);
        this.tabs.sync();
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
        if (link == null)
        {
            link = new Link("", "");
        }

        this.currentPath = link;

        TextureTab tab = this.getCurrentTab();

        if (tab != null)
        {
            tab.setPath(link);
        }

        this.grid.clearSelection();
        this.info.set(null);
        this.crumbs.setPath(link);
        this.manualPath.setVisible(false);
        this.crumbs.setVisible(true);

        this.tree.reveal(link);
        this.refreshEntries();
        this.tabs.sync();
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
        TextureTab tab = this.getCurrentTab();

        if (tab != null && tab.getHistoryIndex() > 0)
        {
            tab.setHistoryIndex(tab.getHistoryIndex() - 1);
            Link target = tab.getPath();

            this.currentPath = target;
            this.crumbs.setPath(target);
            this.refreshEntries();
            this.tabs.sync();
        }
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
                this.navigate(Link.create(trimmed));
            }
        }
    }

    private void onSearch(String text)
    {
        this.query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        this.refreshEntries();
    }

    private void openSortMenu()
    {
        ContextMenuManager menu = new ContextMenuManager();
        for (TextureSort order : TextureSort.values())
        {
            menu.action(order.icon, order.label, () ->
            {
                this.sort = order;
                this.sortBtn.tooltip(order.label, Direction.BOTTOM);
                this.refreshEntries();
            });
        }
        this.getContext().replaceContextMenu(menu.create());
    }

    public void toggleSort()
    {
        int next = (this.sort.ordinal() + 1) % TextureSort.values().length;

        this.sort = TextureSort.values()[next];
        this.sortBtn.tooltip(this.sort.label, Direction.BOTTOM);
        this.refreshEntries();
    }

    public void refreshEntries()
    {
        this.refreshEntries(false);
    }

    private void refreshEntries(boolean preserveView)
    {
        List<Link> selected = this.grid.getSelected().stream().map(TextureEntry::link).toList();
        double scroll = this.grid.scroll.getScroll();

        this.entries.clear();

        if (this.currentPath.source.isEmpty())
        {
            for (String source : BBSMod.getProvider().getSourceKeys())
            {
                if (this.query.isEmpty() || source.toLowerCase(Locale.ROOT).contains(this.query))
                {
                    this.entries.add(TextureEntry.source(source));
                }
            }
        }
        else
        {
            for (Link link : BBSMod.getProvider().getLinksFromPath(this.currentPath, false))
            {
                if (link.path.endsWith("/") || TextureFiles.isTexture(link))
                {
                    TextureEntry entry = TextureEntry.of(link);

                    if (this.query.isEmpty() || entry.name().toLowerCase(Locale.ROOT).contains(this.query))
                    {
                        this.entries.add(entry);
                    }
                }
            }
        }

        this.entries.sort(this.sort::compare);
        if (preserveView)
        {
            this.grid.clearSelection();
            this.info.set(null);
            for (TextureEntry entry : this.entries)
            {
                if (selected.contains(entry.link()))
                {
                    this.grid.select(entry, true);
                }
            }
        }
        this.grid.scroll.setScroll(preserveView ? scroll : 0D);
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
        this.actions.renameSelected();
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
        TextureBrowserRenderer.renderBackground(this, context);
        super.render(context);
    }

    public UIHomeBackground getHomeBackground()
    {
        return this.homeBackground;
    }
}
