package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

/**
 * Form-editor subsection: shows the modifier stack and drag-reorders it.
 * Add/remove and per-type inspectors land in later phases.
 */
public class UIModifierStackPanel extends UIElement
{
    private static final int VISIBLE_ROWS = 6;

    public final UIModifierList list;
    public final UILabel emptyHint;

    private Form form;

    public UIModifierStackPanel()
    {
        this.list = new UIModifierList(null);
        this.list.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.list.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        this.emptyHint = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY).background();

        this.column(4).vertical().stretch();
        this.add(this.list, this.emptyHint);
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

    private void updateEmptyHint()
    {
        boolean hasForm = this.form != null;
        boolean empty = !hasForm || this.form.modifiers.size() == 0;

        this.emptyHint.setVisible(hasForm && empty);
        this.list.setVisible(hasForm && !empty);
    }
}
