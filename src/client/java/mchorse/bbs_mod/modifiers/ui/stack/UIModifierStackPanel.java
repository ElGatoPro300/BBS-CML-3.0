package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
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

import java.util.List;

/**
 * Form-editor subsection: stack list, Add picker, and per-type inspector.
 */
public class UIModifierStackPanel extends UIElement
{
    private static final int VISIBLE_ROWS = 6;

    public final UIButton addButton;
    public final UIButton removeButton;
    public final UIModifierList list;
    public final UILabel emptyHint;

    private Form form;
    private UIModifierPanel inspector;

    public UIModifierStackPanel()
    {
        this.addButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_ADD, (b) -> this.openPicker());
        this.removeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, (b) -> this.removeSelected());

        this.list = new UIModifierList((selected) -> this.onSelection(selected));
        this.list.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.list.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        this.emptyHint = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY).background();

        this.column(4).vertical().stretch();
        this.add(UI.row(this.addButton, this.removeButton), this.list, this.emptyHint);
    }

    public void setForm(Form form)
    {
        this.form = form;
        this.clearInspector();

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

        int index = this.form.modifiers.size() - 1;

        if (index >= 0)
        {
            this.list.pick(index);
        }
    }

    private void removeSelected()
    {
        if (this.form == null)
        {
            return;
        }

        Modifier current = this.list.getCurrentFirst();

        if (current == null)
        {
            return;
        }

        UIContext context = this.getContext();

        /* Hybrid stack: keep the slot (and timeline track) while any film/state
         * context still has keys for this instance. Clear keys first, then remove. */
        if (ModifierKeyframeUiCleanup.hasKeysForModifier(context, this.form, current))
        {
            if (context != null)
            {
                context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_KEEP_KEYS);
            }

            return;
        }

        this.form.modifiers.removeModifier(current);
        ModifierKeyframeUiCleanup.removeChannelsForModifier(context, this.form, current);
        this.clearInspector();
        this.refresh();
        this.list.deselect();
        this.updateEmptyHint();
    }

    private void onSelection(List<Modifier> selected)
    {
        this.clearInspector();

        if (this.form == null || selected == null || selected.isEmpty())
        {
            this.updateEmptyHint();

            return;
        }

        Modifier modifier = selected.get(0);
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        if (descriptor == null)
        {
            this.updateEmptyHint();

            return;
        }

        UIModifierPanel panel = descriptor.createEditorPanel(modifier);

        if (panel == null)
        {
            this.updateEmptyHint();

            return;
        }

        panel.setForm(this.form);
        panel.fill(modifier);
        this.inspector = panel;
        this.add(panel);
        this.updateEmptyHint();

        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
        else
        {
            this.resize();
        }
    }

    private void clearInspector()
    {
        if (this.inspector != null)
        {
            this.inspector.removeFromParent();
            this.inspector = null;
        }
    }

    private void updateEmptyHint()
    {
        boolean hasForm = this.form != null;
        boolean empty = !hasForm || this.form.modifiers.size() == 0;
        boolean hasSelection = this.list.getCurrentFirst() != null;

        this.addButton.setVisible(hasForm);
        this.addButton.setEnabled(hasForm);
        this.removeButton.setVisible(hasForm);
        this.removeButton.setEnabled(hasForm && hasSelection);
        this.emptyHint.setVisible(hasForm && empty);
        this.list.setVisible(hasForm && !empty);
    }
}
