package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBonePicker;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The bones the curve of a chain goes through before its target, in order. */
public class UIBoneCurveEditor extends UIElement
{
    private final Supplier<List<String>> reader;
    private final Consumer<List<String>> editor;
    /** Fills the menu of a point, given the bone it has now. */
    private final BiConsumer<UIBonePickerContextMenu, String> menu;
    private final UIElement rows = UI.column(UIConstants.MARGIN);
    private final UIIcon add;

    private List<String> shown;

    public UIBoneCurveEditor(Supplier<List<String>> reader, Consumer<List<String>> editor, BiConsumer<UIBonePickerContextMenu, String> menu)
    {
        this.reader = reader;
        this.editor = editor;
        this.menu = menu;

        UILabel label = UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_CURVE_POINTS, UIConstants.CONTROL_HEIGHT);

        label.labelAnchor(0F, 0.5F).tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_CURVE_POINTS_TOOLTIP);
        this.add = new UIIcon(Icons.ADD, (b) -> this.edit((points) -> points.add("")));
        this.add.tooltip(UIKeys.GENERAL_ADD);

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(UI.labelRow(label, UIConstants.CONTROL_HEIGHT, this.add), this.rows);
    }

    private void edit(Consumer<List<String>> edit)
    {
        List<String> points = new ArrayList<>(this.reader.get());

        edit.accept(points);
        this.editor.accept(List.copyOf(points));
    }

    public void update(boolean enabled)
    {
        List<String> points = this.reader.get();

        if (!points.equals(this.shown))
        {
            this.shown = points;
            this.rows.removeAll();

            for (int i = 0; i < points.size(); i++)
            {
                this.rows.add(this.createRow(i, points.get(i)));
            }
        }

        this.add.setEnabled(enabled);

        for (UIBonePicker picker : this.rows.getChildren(UIBonePicker.class))
        {
            picker.setEnabled(enabled);
        }

        for (UIIcon icon : this.rows.getChildren(UIIcon.class))
        {
            icon.setEnabled(enabled);
        }
    }

    private UIElement createRow(int index, String point)
    {
        UIBonePicker picker = new UIBonePicker((bone) -> this.edit((points) -> points.set(index, bone)));
        UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.edit((points) -> points.remove(index)));

        picker.menu((menu) -> this.menu.accept(menu, point));
        picker.setLabel(IKey.raw(point.isEmpty() ? "-" : point));
        remove.tooltip(UIKeys.GENERAL_REMOVE);

        UIElement row = new UIElement();

        row.row(UIConstants.MARGIN).preferred(0).height(UIConstants.CONTROL_HEIGHT);
        row.add(picker, remove.w(UIConstants.CONTROL_HEIGHT));

        return row;
    }
}
