package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Model-specific policy for the canonical shared dock. */
final class ModelSettingsDock implements DockLayoutHost
{
    private final UIModelSettingsPanel panel;

    ModelSettingsDock(UIModelSettingsPanel panel)
    {
        this.panel = panel;
    }

    private String layout()
    {
        return this.panel.geometryMode ? "model.geometry.tabs.v3" : "model.settings.tabs.v2";
    }

    private EditorLayoutNode defaults()
    {
        if (this.panel.geometryMode)
        {
            return new EditorLayoutNode.SplitterNode(false, 0.22F, new EditorLayoutNode.PanelNode("uv"),
                new EditorLayoutNode.SplitterNode(false, 0.60F, new EditorLayoutNode.PanelNode("preview"),
                    new EditorLayoutNode.SplitterNode(true, 0.5F, new EditorLayoutNode.StackNode(List.of("general", "equipment", "animations", "properties"), "properties"), new EditorLayoutNode.PanelNode("hierarchy"))));
        }
        return new EditorLayoutNode.SplitterNode(false, 0.68F, new EditorLayoutNode.PanelNode("preview"),
            new EditorLayoutNode.StackNode(List.of("general", "equipment", "animations", "properties"), "general"));
    }

    @Override
    public UIElement getDockParent()
    {
        return this.panel.dockArea;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return this.panel.panels;
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.panel.preview;
    }

    @Override
    public boolean isLayoutLocked()
    {
        return !BBSSettings.editorLayoutSettings.isDockUnlocked(this.layout());
    }

    void toggleLock()
    {
        BBSSettings.editorLayoutSettings.setDockUnlocked(this.layout(), this.isLayoutLocked());
    }

    void reset()
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(this.layout(), Set.of());
        this.setLayoutRoot(defaults());
    }

    @Override
    public EditorLayoutNode getLayoutRoot()
    {
        return BBSSettings.editorLayoutSettings.getOrCreateLayout(this.layout(), this::defaults);
    }

    @Override
    public void setLayoutRoot(EditorLayoutNode root)
    {
        BBSSettings.editorLayoutSettings.setLayout(this.layout(), root);
    }

    @Override
    public List<EditorLayoutNode.SplitterNode> getSplitters()
    {
        List<EditorLayoutNode.SplitterNode> result = new ArrayList<>();
        EditorLayoutNode.collectSplitters(this.getLayoutRoot(), result);
        return result;
    }

    @Override
    public void setSplitterRatio(int index, float ratio)
    {
        this.getSplitters().get(index).setRatio(ratio);
    }

    @Override
    public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
    {
        Set<String> present = new HashSet<>();
        EditorLayoutNode.collectPanelIds(root, present);
        for (String id : this.panel.panels.keySet())
        {
            if (!present.contains(id) && !this.getHiddenDockPanels().contains(id))
            {
                root = root == null ? new EditorLayoutNode.PanelNode(id)
                    : EditorLayoutNode.copyWithInsertSplitAtRoot(root, id, 1, 0.7F);
            }
        }
        return root;
    }

    @Override
    public Icon getDockPanelIcon(String id)
    {
        return "preview".equals(id) ? Icons.VIDEO_CAMERA : Icons.GEAR;
    }

    @Override
    public IKey getDockPanelLabel(String id)
    {
        return switch (id)
        {
            case "uv" -> IKey.constant("UV");
            case "hierarchy" -> UIKeys.MODELS_GEOMETRY_HIERARCHY;
            case "properties" -> UIKeys.UI_CREATOR_GEOMETRY;
            case "general" -> UIKeys.MODELS_GENERAL;
            case "equipment" -> UIKeys.MODEL_BLOCKS_EQUIPMENT;
            case "animations" -> UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS;
            default -> UIKeys.FILM_WORKSPACE_PREVIEW;
        };
    }

    @Override
    public Set<String> getHiddenDockPanels()
    {
        return BBSSettings.editorLayoutSettings.getHiddenPanels(this.layout());
    }

    @Override
    public void setHiddenDockPanels(Set<String> hidden)
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(this.layout(), hidden);
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return this.panel.getData() != null;
    }

    void activate(String id)
    {
        this.setLayoutRoot(EditorLayoutNode.copyWithStackActivePanel(this.getLayoutRoot(), id, id));
    }

    @Override
    public void onDockLayoutApplied()
    {
        for (DockStackInfo stack : DockStackCollector.collect(this.getLayoutRoot()))
        {
            if (stack.panelIds.contains("properties"))
            {
                this.onDockPanelActivated(stack.activePanelId);
            }
        }
    }

    @Override
    public void onDockPanelActivated(String panelId)
    {
        boolean geometry = "properties".equals(panelId);
        if (geometry || "general".equals(panelId) || "equipment".equals(panelId) || "animations".equals(panelId))
        {
            if (geometry != this.panel.geometryMode)
            {
                this.getDockContext().defer(() ->
                {
                    this.panel.activateProperties(panelId);
                });
            }
            else
            {
                this.panel.showEquipmentPreview("equipment".equals(panelId));
            }
        }
    }

    @Override
    public void onSplitterDragEnd()
    {
        this.setLayoutRoot(this.getLayoutRoot());
    }

    @Override
    public void requestDockResize()
    {
        this.panel.resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.panel.getContext();
    }
}
