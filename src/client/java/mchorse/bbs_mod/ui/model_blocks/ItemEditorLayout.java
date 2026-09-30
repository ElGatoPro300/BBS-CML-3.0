package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.EditorLayoutApplier;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;

import java.util.Collection;
import java.util.Map;

/** Mounts the item viewport and settings through the shared editor layout adapter. */
public final class ItemEditorLayout
{
    private ItemEditorLayout()
    {}

    public static void mount(UIElement root, UIElement preview, UIElement toolbar, UILabel title, Collection<UIElement> sections)
    {
        UIElement content = new UIElement();
        UIElement previewCell = new UIElement();
        UIElement settingsCell = new UIElement();
        EditorLayoutNode layout = new EditorLayoutNode.SplitterNode(false, 0.72F,
            new EditorLayoutNode.PanelNode("preview"), new EditorLayoutNode.PanelNode("settings"));

        content.full(root);
        EditorLayoutApplier.apply(layout, content, Map.of("preview", previewCell, "settings", settingsCell));
        preview.full(previewCell);
        toolbar.resetFlex().relative(settingsCell).xy(0, 28).w(20).h(1F, -28);
        toolbar.column(0).vertical().stretch().height(20);
        title.relative(settingsCell).xy(28, 7).w(1F, -38).h(18);
        previewCell.add(preview);
        settingsCell.add(toolbar, title);

        for (UIElement section : sections)
        {
            section.relative(settingsCell).xy(24, 28).w(1F, -24).h(1F, -28).anchor(0F, 0F);
            settingsCell.add(section);
        }

        content.add(previewCell, settingsCell);
        root.add(content);
    }
}
