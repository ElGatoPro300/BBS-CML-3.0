package mchorse.bbs_mod.ui.morphing;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.EditorLayoutApplier;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.Map;

/** Mounts the morph list and world preview using the shared editor layout. */
public final class MorphPreviewLayout
{
    private MorphPreviewLayout()
    {}

    public static void mount(UIFormList list, UIMorphPreviewCard preview)
    {
        UIElement content = new UIElement();
        UIElement formsCell = new UIElement();
        UIElement previewCell = new UIElement();
        EditorLayoutNode layout = new EditorLayoutNode.SplitterNode(false, 0.74F,
            new EditorLayoutNode.PanelNode("forms"), new EditorLayoutNode.PanelNode("preview"));

        content.relative(list).x(10).y(UIFormList.TOP_BAR_H + 4).w(1F, -20).h(1F, -(UIFormList.TOP_BAR_H + 12));
        EditorLayoutApplier.apply(layout, content, Map.of("forms", formsCell, "preview", previewCell));
        list.forms.removeFromParent();
        list.forms.relative(formsCell).xy(0, 0).w(1F, -4).h(1F);
        preview.relative(previewCell).x(4).w(1F, -4).h(1F);
        formsCell.add(list.forms);
        previewCell.add(preview);
        content.add(formsCell, previewCell);
        list.add(content);
        list.bar.relative(list).xy(0, 0).w(1F).h(UIFormList.TOP_BAR_H);
    }
}
