package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.ui.stack.ModifierView;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierStackPanel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;

import java.util.EnumMap;
import java.util.Map;

/**
 * The tabs of the modifiers and of the constraints of a form. Both show the same stack panel, which goes to the one that is opened, and the
 * header of the panel and the tabs follow each other: choosing a family opens its tab, while seeing both stays in the tab it was chosen from.
 */
public final class ModifierFormTabs
{
    private final UIForm editor;
    private final UIModifierStackPanel stack;
    private final Map<ModifierFamily, UIFormPanel> panels = new EnumMap<>(ModifierFamily.class);

    public ModifierFormTabs(UIForm editor)
    {
        this.editor = editor;
        this.stack = new UIModifierStackPanel(this::choose);
        this.stack.setMarkUndoUnmergeable(() ->
        {
            if (this.editor.editor != null)
            {
                this.editor.editor.markNextUndoUnmergeable();
            }
        });
    }

    public void register(ModifierFamily family, UIFormPanel panel)
    {
        this.panels.put(family, panel);
    }

    public UIFormPanel get(ModifierFamily family)
    {
        return this.panels.get(family);
    }

    /** The family a panel is the tab of, or {@code null}. */
    public ModifierFamily familyOf(UIFormPanel panel)
    {
        for (Map.Entry<ModifierFamily, UIFormPanel> entry : this.panels.entrySet())
        {
            if (entry.getValue() == panel)
            {
                return entry.getKey();
            }
        }

        return null;
    }

    public void startEdit(Form form)
    {
        this.stack.setForm(form);
        this.stack.setPreviewClock(this.editor.editor != null ? this.editor.editor.getPreviewClock() : null);
    }

    /** Called with every panel the editor opens; the ones that are not of a family are ignored. */
    public void opened(UIFormPanel panel)
    {
        ModifierFamily family = this.familyOf(panel);

        if (family == null)
        {
            return;
        }

        if (this.stack.getParent() != panel.options)
        {
            this.stack.removeFromParent();
            panel.options.prepend(this.stack);
        }

        this.stack.showView(ModifierView.of(family));
    }

    private void choose(ModifierView view)
    {
        UIFormPanel panel = view.family == null ? null : this.panels.get(view.family);

        if (panel == null)
        {
            this.stack.showView(view);
        }
        else
        {
            this.editor.setPanel(panel);
        }
    }
}
