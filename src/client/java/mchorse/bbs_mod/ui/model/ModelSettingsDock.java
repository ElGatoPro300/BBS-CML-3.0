package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.List;
import java.util.Map;

/** The dock of the model editor of the dashboard, which has two layouts: the settings and the geometry. */
final class ModelSettingsDock extends ModelDock
{
    private final UIModelSettingsPanel panel;

    ModelSettingsDock(UIModelSettingsPanel panel)
    {
        this.panel = panel;
    }

    @Override
    protected String layout()
    {
        return this.panel.geometryMode ? "model.geometry.tabs.v3" : "model.settings.tabs.v2";
    }

    @Override
    protected EditorLayoutNode defaults()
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
