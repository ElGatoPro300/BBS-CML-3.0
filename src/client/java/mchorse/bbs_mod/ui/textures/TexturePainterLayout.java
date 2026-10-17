package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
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

/** Paint panels mount in the canonical dock with independent scrolling and adjustable groups. */
public final class TexturePainterLayout implements DockLayoutHost
{
    private final UITextureEditorTools tools;
    private final UIElement workspace = new UIElement();
    private final FilmDockLayout dock;
    private final Map<String, UIElement> panels;
    private EditorLayoutNode root;

    public TexturePainterLayout(UITextureEditorTools tools, UIElement canvas, UIElement color, UIElement palette, UIElement layers, UIElement preview)
    {
        this.tools = tools;
        this.panels = Map.of("canvas", canvas, "color", color, "palette", palette, "layers", layers, "preview", preview);
        this.root = new EditorLayoutNode.SplitterNode(false, 0.74F,
            new EditorLayoutNode.PanelNode("canvas"), new EditorLayoutNode.SplitterNode(true, 0.58F,
                new EditorLayoutNode.StackNode(List.of("color", "palette"), "color"),
                new EditorLayoutNode.StackNode(List.of("layers", "preview"), "layers")));
        this.workspace.add(canvas, color, palette, layers, preview);
        tools.add(this.workspace);
        this.dock = new FilmDockLayout(this);
    }

    public void apply(int toolbarHeight)
    {
        this.workspace.relative(this.tools).y(toolbarHeight).w(1F).h(1F, -toolbarHeight - 18);
        this.workspace.resize();
        this.dock.setup(false);
    }

    public void activatePreview()
    {
        this.root = EditorLayoutNode.copyWithStackActivePanel(this.root, "preview", "preview");
        this.dock.setup(true);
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
        return this.panels.get("canvas");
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
        return switch (panelId)
        {
            case "color" -> Icons.EYEDROPPER;
            case "palette" -> Icons.MATERIAL;
            case "layers" -> Icons.IMAGE;
            case "preview" -> Icons.PLAYER;
            default -> Icons.IMAGE;
        };
    }

    @Override
    public IKey getDockPanelLabel(String panelId)
    {
        return switch (panelId)
        {
            case "color" -> UIKeys.TEX_COLOR_TITLE;
            case "palette" -> UIKeys.TEX_PALETTE_TITLE;
            case "layers" -> UIKeys.TEX_LAYERS;
            case "preview" -> UIKeys.TEX_MODEL_PREVIEW;
            default -> null;
        };
    }

    @Override
    public int getDockTabBackground()
    {
        return TextureEditorStyle.PANEL;
    }

    @Override
    public int getDockTabActiveBackground()
    {
        return TextureEditorStyle.BAR;
    }

    @Override
    public int getDockTabAccent()
    {
        return TextureEditorStyle.ACCENT;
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
        return this.tools.getContext();
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return true;
    }
}
