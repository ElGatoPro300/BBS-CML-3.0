package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierStackPanel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;

/**
 * Form-editor tab hosting the modifier stack (Add / Remove / inspector).
 */
public class UIModifiersFormPanel extends UIFormPanel
{
    public final UIModifierStackPanel stack;

    public UIModifiersFormPanel(UIForm editor)
    {
        super(editor);

        this.stack = new UIModifierStackPanel();
        this.stack.setMarkUndoUnmergeable(() ->
        {
            if (this.editor != null && this.editor.editor != null)
            {
                this.editor.editor.markNextUndoUnmergeable();
            }
        });
        this.options.add(this.stack);
    }

    @Override
    public void startEdit(Form form)
    {
        super.startEdit(form);
        this.stack.setForm(form);
        this.stack.setPreviewClock(this.editor != null && this.editor.editor != null ? this.editor.editor.getPreviewClock() : null);
    }
}
