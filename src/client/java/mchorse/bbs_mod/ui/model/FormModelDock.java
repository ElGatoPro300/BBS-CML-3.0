package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.List;
import java.util.Map;

/** The dock of the model editor inside the form editor. Its layout is its own: moving a panel here leaves the dashboard as it is. */
final class FormModelDock extends ModelDock
{
    private final UIFormModelSettings view;

    FormModelDock(UIFormModelSettings view)
    {
        this.view = view;
    }

    @Override
    protected String layout()
    {
        return "model.form.tabs.v1";
    }

    @Override
    protected EditorLayoutNode defaults()
    {
        return new EditorLayoutNode.SplitterNode(false, 0.68F, new EditorLayoutNode.PanelNode("preview"),
            new EditorLayoutNode.StackNode(List.of("general", "equipment", "animations"), "general"));
    }

    @Override
    public UIElement getDockParent()
    {
        return this.view.dockArea;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return this.view.panels;
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.view.preview();
    }

    @Override
    public void onDockLayoutApplied()
    {
        this.view.updateEquipmentPreview();
    }

    @Override
    public void requestDockResize()
    {
        this.view.resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.view.getContext();
    }
}
