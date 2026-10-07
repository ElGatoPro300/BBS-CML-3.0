package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

/**
 * Form-editor subsection: modifier stack list, reorder, and Add picker.
 * Per-type inspectors land in later phases.
 */
public class UIModifierStackPanel extends UIElement
{
    private static final int VISIBLE_ROWS = 6;

    public final UIButton addButton;
    public final UIModifierList list;
    public final UILabel emptyHint;

    private Form form;

    public UIModifierStackPanel()
    {
        this.addButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_ADD, (b) -> this.openPicker());

        this.list = new UIModifierList(null);
        this.list.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.list.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        this.emptyHint = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY).background();

        this.column(4).vertical().stretch();
        this.add(this.addButton, this.list, this.emptyHint);
    }

    public void setForm(Form form)
    {
        this.form = form;

        if (form == null)
        {
            this.list.setStack(null);
        }
        else
        {
            this.list.setStack(form.modifiers);
        }

        this.updateEmptyHint();
    }

    public void refresh()
    {
        this.list.refreshFromStack();
        this.updateEmptyHint();
    }

    private void openPicker()
    {
        if (this.form == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        context.replaceContextMenu(new UIModifierPickerMenu(
            FormCapabilitiesBuilder.from(this.form),
            this::addModifierType,
            null
        ));
    }

    private void addModifierType(Link type)
    {
        if (this.form == null || type == null)
        {
            return;
        }

        this.form.modifiers.addModifier(ModifierRegistry.INSTANCE.create(type));
        this.refresh();
    }

    private void updateEmptyHint()
    {
        boolean hasForm = this.form != null;
        boolean empty = !hasForm || this.form.modifiers.size() == 0;

        this.addButton.setVisible(hasForm);
        this.addButton.setEnabled(hasForm);
        this.emptyHint.setVisible(hasForm && empty);
        this.list.setVisible(hasForm && !empty);
    }
}
