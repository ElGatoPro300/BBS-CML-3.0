package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Vector2i;

import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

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

    public final UIDraggable leftSplitter;
    public final UIDraggable rightSplitter;

    /* Editor view components */
    public final UIElement editorContainer;
    public final UIElement savebar;
    public final UIColor primary;
    public final UIColor secondary;
    public final UIIcon undoIcon;
    public final UIIcon redoIcon;
    public final UIIcon saveIcon;
    public final UIIcon resizeIcon;
    public final UIIcon extractIcon;
    public final UITrackpad brightness;
    public final UITrackpad brushSize;

    private final UIHomeBackground homeBackground = new UIHomeBackground();

    /* Navigation & state */
    private Link currentPath = new Link("", "");
    private final List<TextureEntry> entries = new ArrayList<>();
    private TextureSort sort = TextureSort.NAME;
    private String query = "";

    private float leftWidth = 140F;
    private float rightWidth = 160F;

    public UITextureBrowser(UITexturePicker picker)
    {
        this.picker = picker;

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
        this.up.tooltip(L10n.lang("bbs.ui.textures.browser.up"), Direction.BOTTOM);
        this.up.wh(TOP_BAR_H, TOP_BAR_H);

        this.crumbs = new UIBreadcrumbs(this);
        this.manualPath = new UITextbox(this::onManualPathSubmit)
        {
            @Override
            public boolean subKeyPressed(UIContext context)
            {
                if (this.isFocused() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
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

        this.sortBtn = new UIIcon(Icons.FILTER, (b) -> this.toggleSort());
        this.sortBtn.tooltip(L10n.lang("bbs.ui.textures.browser.sort"), Direction.BOTTOM);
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

        /* 6. Splitters */
        this.leftSplitter = new UIDraggable((context) ->
        {
            this.leftWidth = MathUtils.clamp(context.mouseX - this.area.x, 80F, 300F);
            this.updateLayout();
        });
        this.leftSplitter.hoverOnly().rendering((ctx) -> {});

        this.rightSplitter = new UIDraggable((context) ->
        {
            this.rightWidth = MathUtils.clamp(this.area.ex() - context.mouseX, 100F, 300F);
            this.updateLayout();
        });
        this.rightSplitter.hoverOnly().rendering((ctx) -> {});

        /* 7. Editor Container and Tools */
        this.editorContainer = new UIElement();
        this.editorContainer.relative(this).x(0).y(UITextureBrowserTabs.TABS_HEIGHT).w(1F).h(1F, -UITextureBrowserTabs.TABS_HEIGHT);
        this.editorContainer.setVisible(false);

        this.savebar = new UIElement();
        this.savebar.relative(this.editorContainer).x(0).y(0).w(1F).h(UIConstants.CONTROL_HEIGHT + UIConstants.MARGIN * 2).row(UIConstants.MARGIN).resize().height(UIConstants.CONTROL_HEIGHT).padding(UIConstants.MARGIN);

        this.primary = new UIColor((c) -> {}).noLabel();
        this.primary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.primary.setColor(0);
        this.secondary = new UIColor((c) -> {}).noLabel();
        this.secondary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.secondary.setColor(Colors.WHITE);

        this.resizeIcon = new UIIcon(Icons.FULLSCREEN, (b) ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            if (ed != null)
            {
                ed.openResizeOverlay();
            }
        });
        this.resizeIcon.tooltip(UIKeys.TEXTURES_RESIZE, Direction.BOTTOM);
        this.extractIcon = new UIIcon(Icons.UPLOAD, (b) ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            if (ed != null)
            {
                ed.openExtractOverlay();
            }
        });
        this.extractIcon.tooltip(UIKeys.TEXTURES_EXTRACT_FRAMES_TITLE, Direction.BOTTOM);

        this.undoIcon = new UIIcon(Icons.UNDO, (b) ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            if (ed != null)
            {
                ed.undo();
            }
        });
        this.undoIcon.tooltip(UIKeys.TEXTURES_KEYS_UNDO, Direction.BOTTOM);
        this.redoIcon = new UIIcon(Icons.REDO, (b) ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            if (ed != null)
            {
                ed.redo();
            }
        });
        this.redoIcon.tooltip(UIKeys.TEXTURES_KEYS_REDO, Direction.BOTTOM);

        this.saveIcon = new UIIcon(() ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            return ed != null && ed.isDirty() ? Icons.SAVE : Icons.SAVED;
        }, (b) ->
        {
            UITextureEditor ed = this.getCurrentEditor();
            if (ed != null)
            {
                ed.openSaveOverlay();
            }
        });

        this.savebar.add(this.primary, this.secondary, this.undoIcon, this.redoIcon, this.saveIcon, this.resizeIcon, this.extractIcon);

        this.brightness = new UITrackpad();
        this.brightness.limit(0, 1).setValue(0.7);
        this.brightness.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);
        this.brightness.relative(this.editorContainer).x(1F, -10).y(1F, -10).w(130).anchor(1F, 1F);

        this.brushSize = new UITrackpad((v) -> this.setBrushSize(v.intValue()));
        this.brushSize.integer().limit(1, 64, true).setValue(1);
        this.brushSize.tooltip(UIKeys.TEXTURES_BRUSH_SIZE, Direction.TOP);
        this.brushSize.relative(this.editorContainer).x(1F, -10).y(1F, -40).w(130).anchor(1F, 1F);

        this.editorContainer.add(this.savebar, this.brightness, this.brushSize);

        this.add(this.tabs, this.topBar, this.leftSidebar, this.grid, this.rightSidebar, this.leftSplitter, this.rightSplitter, this.editorContainer);

        this.keys().register(Keys.COPY, this::copySelected).active(() -> !this.isCurrentTabEditor() && !this.grid.getSelected().isEmpty());
        this.keys().register(Keys.PASTE, this::paste).active(() -> !this.isCurrentTabEditor() && this.canPaste());
        this.keys().register(Keys.DELETE, this::deleteSelected).active(() -> !this.isCurrentTabEditor() && !this.grid.getSelected().isEmpty());

        Supplier<Boolean> isEditorActive = this::isCurrentTabEditor;
        IKey pixelCategory = UIKeys.TEXTURES_KEYS_CATEGORY;

        this.keys().register(Keys.PIXEL_SWAP, this::swapColors).inside().active(isEditorActive).category(pixelCategory);
        this.keys().register(Keys.PIXEL_PICK, this::pickColor).inside().active(isEditorActive).category(pixelCategory);
        this.keys().register(Keys.PIXEL_FILL, this::fillColor).inside().active(isEditorActive).category(pixelCategory);
        this.keys().register(Keys.PIXEL_BRUSH_DEC, () -> this.adjustBrushSize(-1)).inside().active(isEditorActive).category(pixelCategory);
        this.keys().register(Keys.PIXEL_BRUSH_INC, () -> this.adjustBrushSize(1)).inside().active(isEditorActive).category(pixelCategory);
        this.keys().register(Keys.CLOSE, () ->
        {
            if (this.isCurrentTabEditor())
            {
                this.closeTab(this.currentTabIndex);
            }
            else if (this.picker != null && this.picker.isCanBeClosed())
            {
                this.picker.close();
            }
        });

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
        int tabsH = UITextureBrowserTabs.TABS_HEIGHT;
        int topH = TOP_BAR_H;
        int bottomH = STATUS_BAR_H;
        int contentY = tabsH + topH;
        int contentH = -(contentY + bottomH);

        this.tabs.relative(this).x(0).y(0).w(1F).h(tabsH);
        this.topBar.relative(this).x(0).y(tabsH).w(1F).h(topH);

        this.leftSidebar.relative(this).x(0).y(contentY).w((int) this.leftWidth).h(1F, contentH);
        this.leftSplitter.relative(this).x((int) this.leftWidth - 2).y(contentY).w(6).h(1F, contentH);

        int rightX = (int) this.rightWidth;
        int gridX = (int) this.leftWidth + 2;
        int gridW = -(gridX + rightX + 2);

        this.grid.relative(this).x(gridX).y(contentY).w(1F, gridW).h(1F, contentH);
        this.rightSplitter.relative(this).x(1F, -rightX - 4).y(contentY).w(6).h(1F, contentH);
        this.rightSidebar.relative(this).x(1F, -rightX).y(contentY).w(rightX).h(1F, contentH);

        this.editorContainer.relative(this).x(0).y(tabsH).w(1F).h(1F, -tabsH);

        this.resize();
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
        this.leftSplitter.setVisible(!isEditor);
        this.grid.setVisible(!isEditor);
        this.rightSplitter.setVisible(!isEditor);
        this.rightSidebar.setVisible(!isEditor);
        this.editorContainer.setVisible(isEditor);

        if (isEditor)
        {
            UITextureEditor editor = active.getEditor();
            List<IUIElement> children = this.editorContainer.getChildren();

            if (!children.isEmpty() && children.get(0) instanceof UITextureEditor currentInContent)
            {
                this.editorContainer.remove(currentInContent);
            }

            if (editor != null)
            {
                editor.removeFromParent();
                this.editorContainer.prepend(editor);
                editor.full(this.editorContainer);
                editor.setBrushSize((int) this.brushSize.getValue());
            }

            this.editorContainer.resize();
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
    }

    public void switchTab(int index)
    {
        if (index >= 0 && index < this.tabList.size())
        {
            TextureTab oldTab = this.getCurrentTab();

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
            TextureTab tab = this.tabList.get(index);
            Link editedLink = tab.getEditorLink();
            Link selectedLink = tab.getSelected() != null ? tab.getSelected() : editedLink;

            if (tab.isEditor())
            {
                tab.closeEditor();
            }

            if (this.tabList.size() == 1)
            {
                Link fallbackPath = selectedLink != null ? selectedLink.parent() : new Link("", "");
                tab.setPath(this.currentPath != null && !this.currentPath.path.isEmpty() ? this.currentPath : fallbackPath);
                tab.setSelected(selectedLink);
                this.refreshView();
                return;
            }

            this.tabList.remove(index);

            if (this.currentTabIndex >= this.tabList.size())
            {
                this.currentTabIndex = this.tabList.size() - 1;
            }
            else if (this.currentTabIndex == index)
            {
                this.currentTabIndex = Math.max(0, index - 1);
            }
            else if (this.currentTabIndex > index)
            {
                this.currentTabIndex--;
            }

            TextureTab targetTab = this.getCurrentTab();

            if (targetTab != null && selectedLink != null && !targetTab.isEditor())
            {
                targetTab.setSelected(selectedLink);
            }

            this.switchTab(this.currentTabIndex);
        }
    }

    public void closeOtherTabs(int keepIndex)
    {
        if (keepIndex >= 0 && keepIndex < this.tabList.size())
        {
            TextureTab keep = this.tabList.get(keepIndex);

            for (int i = 0; i < this.tabList.size(); i++)
            {
                if (i != keepIndex)
                {
                    TextureTab tab = this.tabList.get(i);

                    if (tab.isEditor())
                    {
                        tab.closeEditor();
                    }
                }
            }

            this.tabList.clear();
            this.tabList.add(keep);
            this.switchTab(0);
        }
    }

    public void closeTabsLeft(int index)
    {
        while (index > 0 && this.tabList.size() > 1)
        {
            TextureTab tab = this.tabList.remove(0);

            if (tab.isEditor())
            {
                tab.closeEditor();
            }

            index--;

            if (this.currentTabIndex > 0)
            {
                this.currentTabIndex--;
            }
        }

        this.switchTab(this.currentTabIndex);
    }

    public void closeTabsRight(int index)
    {
        while (this.tabList.size() > index + 1)
        {
            TextureTab tab = this.tabList.remove(this.tabList.size() - 1);

            if (tab.isEditor())
            {
                tab.closeEditor();
            }
        }

        if (this.currentTabIndex >= this.tabList.size())
        {
            this.currentTabIndex = this.tabList.size() - 1;
        }

        this.switchTab(this.currentTabIndex);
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
        this.query = text == null ? "" : text.trim().toLowerCase();
        this.refreshEntries();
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
        this.entries.clear();

        if (this.currentPath.source.isEmpty())
        {
            for (String source : BBSMod.getProvider().getSourceKeys())
            {
                if (this.query.isEmpty() || source.toLowerCase().contains(this.query))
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

                    if (this.query.isEmpty() || entry.name().toLowerCase().contains(this.query))
                    {
                        this.entries.add(entry);
                    }
                }
            }
        }

        this.entries.sort(this.sort::compare);
        this.grid.scroll.setScroll(0);
    }

    public void pickTexture(Link link)
    {
        if (this.picker != null)
        {
            this.picker.selectCurrent(link);
        }
    }

    private void swapColors()
    {
        int swap = this.primary.picker.color.getRGBColor();

        this.primary.setColor(this.secondary.picker.color.getRGBColor());
        this.secondary.setColor(swap);
    }

    private void pickColor()
    {
        UITextureEditor editor = this.getCurrentEditor();

        if (editor == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (editor.area.isInside(context))
        {
            Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);
            Color color = editor.getPixels().getColor(pixel.x, pixel.y);

            if (color != null)
            {
                this.primary.setColor(color.getRGBColor());
            }
        }
    }

    private void fillColor()
    {
        UITextureEditor editor = this.getCurrentEditor();

        if (editor == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (editor.area.isInside(context))
        {
            Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);

            editor.fillColor(pixel, this.primary.picker.color, Window.isShiftPressed());
        }
    }

    private void adjustBrushSize(int delta)
    {
        int n = MathUtils.clamp((int) this.brushSize.getValue() + delta, 1, 64);

        if (n == (int) this.brushSize.getValue())
        {
            return;
        }

        this.brushSize.setValue(n);
        this.setBrushSize(n);
    }

    private void setBrushSize(int size)
    {
        UITextureEditor editor = this.getCurrentEditor();

        if (editor != null)
        {
            editor.setBrushSize(size);
        }
    }

    private UITextureEditor createEditor(Link link, Pixels pixels)
    {
        UITextureEditor editor = new UITextureEditor().saveCallback((savedLink) ->
        {
            if (this.picker != null && this.picker.callback != null)
            {
                this.picker.callback.accept(savedLink);
            }
        });

        editor.renameCallback((newLink) ->
        {
            TextureTab current = this.getCurrentTab();

            if (current != null && current.isEditor())
            {
                current.setEditorLink(newLink);
                this.tabs.sync();
            }
        });

        editor.colorSupplier(() -> this.primary.picker.color);
        editor.backgroundSupplier(() -> (float) this.brightness.getValue());
        editor.setBrushSize((int) this.brushSize.getValue());
        editor.setDocument(link, pixels);
        editor.full(this.editorContainer);

        return editor;
    }

    public void openInEditor(Link link)
    {
        if (link == null)
        {
            return;
        }

        for (int i = 0; i < this.tabList.size(); i++)
        {
            TextureTab tab = this.tabList.get(i);

            if (tab.isEditor() && link.equals(tab.getEditorLink()))
            {
                this.switchTab(i);
                return;
            }
        }

        Texture t = BBSModClient.getTextures().getTexture(link);
        Pixels pixels = Texture.pixelsFromTexture(t);

        if (pixels == null)
        {
            return;
        }

        UITextureEditor editor = this.createEditor(link, pixels);
        TextureTab currentTab = this.getCurrentTab();

        if (currentTab != null && !currentTab.isEditor())
        {
            currentTab.setSelected(link);
            currentTab.setEditor(link, pixels, editor);
            editor.setEditing(true);
            this.refreshView();
        }
        else
        {
            TextureTab newTab = new TextureTab(link.parent());

            newTab.setSelected(link);
            newTab.setEditor(link, pixels, editor);
            editor.setEditing(true);
            this.tabList.add(newTab);
            this.switchTab(this.tabList.size() - 1);
        }
    }

    private void openNewMenu(UIIcon button)
    {
        ContextMenuManager menu = new ContextMenuManager();

        menu.action(Icons.FOLDER, L10n.lang("bbs.ui.textures.browser.new_folder"), this::createFolder);
        menu.action(Icons.IMAGE, L10n.lang("bbs.ui.textures.browser.new_texture"), this::createTexture);

        File file = TextureFiles.file(this.currentPath);

        if (file != null && file.exists())
        {
            menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file.isDirectory() ? file : file.getParentFile()));
        }

        UIContext context = this.getContext();

        if (context != null)
        {
            context.replaceContextMenu(menu.create());
        }
    }

    public void fillBlankContextMenu(ContextMenuManager menu)
    {
        menu.action(Icons.ADD, L10n.lang("bbs.ui.textures.browser.new_folder"), this::createFolder);
        menu.action(Icons.IMAGE, L10n.lang("bbs.ui.textures.browser.new_texture"), this::createTexture);

        if (this.canPaste())
        {
            menu.action(Icons.PASTE, UIKeys.GENERAL_PASTE, this::paste);
        }

        menu.action(Icons.REFRESH, L10n.lang("bbs.ui.textures.browser.refresh"), this::refreshEntries);
    }

    private void createFolder()
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            L10n.lang("bbs.ui.textures.browser.new_folder"),
            L10n.lang("bbs.ui.textures.browser.enter_folder_name"),
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    TextureFiles.createFolder(this.currentPath, name.trim());
                    this.refreshEntries();
                    this.tree.refresh();
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), prompt);
    }

    private void createTexture()
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            L10n.lang("bbs.ui.textures.browser.new_texture"),
            L10n.lang("bbs.ui.textures.browser.enter_texture_name"),
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    Link created = TextureFiles.createTexture(this.currentPath, name.trim(), 64, 64);

                    this.refreshEntries();

                    if (created != null)
                    {
                        this.openInEditor(created);
                    }
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), prompt);
    }

    public void renameSelected()
    {
        List<TextureEntry> selected = this.grid.getSelected();

        if (selected.isEmpty())
        {
            return;
        }

        TextureEntry entry = selected.get(0);
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.GENERAL_RENAME,
            L10n.lang("bbs.ui.textures.browser.enter_new_name"),
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    TextureFiles.rename(entry.link(), name.trim());
                    this.refreshEntries();
                    this.tree.refresh();
                }
            }
        );
        prompt.text.setText(entry.name());

        UIOverlay.addOverlay(this.getContext(), prompt);
    }

    public void duplicateSelected()
    {
        for (TextureEntry entry : this.grid.getSelected())
        {
            TextureFiles.duplicate(entry.link());
        }

        this.refreshEntries();
    }

    public void deleteSelected()
    {
        List<TextureEntry> selected = this.grid.getSelected();

        if (selected.isEmpty())
        {
            return;
        }

        UIConfirmOverlayPanel confirm = new UIConfirmOverlayPanel(
            UIKeys.GENERAL_REMOVE,
            L10n.lang("bbs.ui.textures.browser.confirm_delete"),
            (yes) ->
            {
                if (yes)
                {
                    for (TextureEntry entry : selected)
                    {
                        TextureFiles.delete(entry.link());
                    }

                    this.refreshEntries();
                    this.tree.refresh();
                    this.grid.clearSelection();
                    this.info.set(null);
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), confirm);
    }

    public void copySelected()
    {
        List<TextureEntry> selected = this.grid.getSelected();

        if (!selected.isEmpty())
        {
            Window.setClipboard(selected.get(0).link().toString());
        }
    }

    public boolean canPaste()
    {
        String clip = Window.getClipboard();

        return clip != null && clip.startsWith("assets:") && TextureFiles.isTexture(Link.create(clip));
    }

    public void paste()
    {
        String clip = Window.getClipboard();

        if (clip != null && !clip.isEmpty())
        {
            Link from = Link.create(clip);

            TextureFiles.copy(from, this.currentPath);
            this.refreshEntries();
        }
    }

    @Override
    public void render(UIContext context)
    {
        /* 1. Base Aurora Surface / Background (managed by BBSSettings) */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        boolean isEditor = this.isCurrentTabEditor();

        if (!isEditor)
        {
            /* 2. Sidebars subtle column tint & divider lines */
            int sidebarWash = 0x22000000;
            int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

            context.batcher.box(this.leftSidebar.area.x, this.leftSidebar.area.y, this.leftSidebar.area.ex(), this.leftSidebar.area.ey(), sidebarWash);
            context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.ex(), this.rightSidebar.area.ey(), sidebarWash);

            context.batcher.box(this.leftSidebar.area.ex() - 1, this.leftSidebar.area.y, this.leftSidebar.area.ex(), this.leftSidebar.area.ey(), outline);
            context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.x + 1, this.rightSidebar.area.ey(), outline);

            /* 3. Top nav toolbar background & border */
            int navBg = 0x1e000000;
            context.batcher.box(this.topBar.area.x, this.topBar.area.y, this.topBar.area.ex(), this.topBar.area.ey(), navBg);
            context.batcher.box(this.topBar.area.x, this.topBar.area.ey() - 1, this.topBar.area.ex(), this.topBar.area.ey(), outline);

            /* 4. Bottom status bar background & border */
            int statusBg = 0x28000000;
            context.batcher.box(this.area.x, this.area.ey() - STATUS_BAR_H, this.area.ex(), this.area.ey(), statusBg);
            context.batcher.box(this.area.x, this.area.ey() - STATUS_BAR_H, this.area.ex(), this.area.ey() - STATUS_BAR_H + 1, outline);

            /* Status bar along the bottom */
            FontRenderer font = context.batcher.getFont();
            int statusY = this.area.ey() - STATUS_BAR_H + (STATUS_BAR_H - font.getHeight()) / 2 + 1;
            int statusX = this.area.x + 8;
            String countStr = this.entries.size() + " " + L10n.lang("bbs.ui.textures.browser.items").get();
            List<TextureEntry> sel = this.grid.getSelected();

            if (!sel.isEmpty())
            {
                countStr += " | " + sel.size() + " " + L10n.lang("bbs.ui.textures.browser.selected").get();

                if (sel.size() == 1)
                {
                    countStr += " (" + sel.get(0).name() + ")";
                }
            }

            context.batcher.textShadow(countStr, statusX, statusY, Colors.LIGHTER_GRAY);
        }

        super.render(context);

        if (isEditor)
        {
            UITextureEditor editor = this.getCurrentEditor();

            if (editor != null && editor.area.isInside(context) && editor.getPixels() != null)
            {
                Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);
                Color color = editor.getPixels().getColor(pixel.x, pixel.y);

                int r = 0;
                int g = 0;
                int b = 0;
                int a = 0;

                if (color != null)
                {
                    r = (int) Math.floor(color.r * 255);
                    g = (int) Math.floor(color.g * 255);
                    b = (int) Math.floor(color.b * 255);
                    a = (int) Math.floor(color.a * 255);
                }

                String[] information = {
                    editor.getPixels().width + "x" + editor.getPixels().height + " (" + pixel.x + ", " + pixel.y + ")",
                    "\u00A7cR\u00A7aG\u00A79B\u00A7rA (" + r + ", " + g + ", " + b + ", " + a + ")",
                };

                int x = this.area.x + 10;
                int y = this.area.ey() - context.batcher.getFont().getHeight() - 10 - (information.length - 1) * 14;

                for (String line : information)
                {
                    context.batcher.textCard(line, x, y);

                    y += 14;
                }
            }
        }
    }

    public UIHomeBackground getHomeBackground()
    {
        return this.homeBackground;
    }
}
