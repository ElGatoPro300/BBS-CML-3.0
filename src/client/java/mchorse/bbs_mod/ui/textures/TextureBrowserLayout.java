package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The browser mounts its three columns in the canonical shared dock. */
public final class TextureBrowserLayout implements DockLayoutHost
{
    private final UITextureBrowser browser;
    private final UIElement workspace = new UIElement();
    private final FilmDockLayout dock;
    private final Map<String, UIElement> panels;
    private EditorLayoutNode root;

    public TextureBrowserLayout(UITextureBrowser browser)
    {
        this.browser = browser;
        this.panels = Map.of("folders", browser.leftSidebar, "textures", browser.grid, "info", browser.rightSidebar);
        this.root = new EditorLayoutNode.SplitterNode(false, 0.2F,
            new EditorLayoutNode.PanelNode("folders"),
            new EditorLayoutNode.SplitterNode(false, 0.75F,
                new EditorLayoutNode.PanelNode("textures"), new EditorLayoutNode.PanelNode("info")));
        this.workspace.add(browser.leftSidebar, browser.grid, browser.rightSidebar);
        browser.add(this.workspace);
        this.dock = new FilmDockLayout(this);
    }

    public void apply()
    {
        int tabs = UITextureBrowserTabs.TABS_HEIGHT;
        int top = UITextureBrowser.TOP_BAR_H;
        int bottom = UITextureBrowser.STATUS_BAR_H;

        this.browser.tabs.relative(this.browser).xy(0, 0).w(1F).h(tabs);
        this.browser.topBar.relative(this.browser).xy(0, tabs).w(1F).h(top);
        this.workspace.relative(this.browser).xy(0, tabs + top).w(1F).h(1F, -(tabs + top + bottom));
        this.browser.editorContainer.relative(this.browser).xy(0, tabs).w(1F).h(1F, -tabs);
        this.workspace.setVisible(!this.browser.isCurrentTabEditor());
        this.workspace.resize();
        this.dock.setup(false);
    }

    @Override
    public UIElement getDockParent()
    {
        return this.workspace;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return this.panels;
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.browser.grid;
    }

    @Override
    public boolean isLayoutLocked()
    {
        return false;
    }

    @Override
    public boolean showStandalonePanelHeaders()
    {
        return false;
    }

    @Override
    public EditorLayoutNode getLayoutRoot()
    {
        return this.root;
    }

    @Override
    public void setLayoutRoot(EditorLayoutNode root)
    {
        this.root = root;
    }

    @Override
    public List<EditorLayoutNode.SplitterNode> getSplitters()
    {
        List<EditorLayoutNode.SplitterNode> splitters = new ArrayList<>();
        EditorLayoutNode.collectSplitters(this.root, splitters);

        return splitters;
    }

    @Override
    public void setSplitterRatio(int index, float ratio)
    {
        this.root = EditorLayoutNode.copyWithSplitterRatios(this.root, Map.of(this.getSplitters().get(index), ratio));
    }

    @Override
    public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
    {
        return root;
    }

    @Override
    public Icon getDockPanelIcon(String panelId)
    {
        return Icons.MATERIAL;
    }

    @Override
    public Set<String> getHiddenDockPanels()
    {
        return Set.of();
    }

    @Override
    public void setHiddenDockPanels(Set<String> hidden)
    {}

    @Override
    public void onDockLayoutApplied()
    {}

    @Override
    public void onSplitterDragEnd()
    {}

    @Override
    public void requestDockResize()
    {
        this.workspace.resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.browser.getContext();
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return !this.browser.isCurrentTabEditor();
    }
}
