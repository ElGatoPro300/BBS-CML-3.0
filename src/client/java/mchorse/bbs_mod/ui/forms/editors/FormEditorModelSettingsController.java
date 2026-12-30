package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.model.UIFormModelSettings;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

/** Opens the settings of the model of the edited form over the form editor, without leaving it. */
public class FormEditorModelSettingsController
{
    private final UIFormEditor editor;

    private UIFormModelSettings settings;
    private UIIcon openIcon;
    private boolean sidebarsWereOpen;

    public FormEditorModelSettingsController(UIFormEditor editor)
    {
        this.editor = editor;
    }

    public UIFormModelSettings getView()
    {
        return this.settings;
    }

    public UIIcon getIcon()
    {
        return this.openIcon;
    }

    /** Builds the settings view and the icon that toggles it. */
    public void mount()
    {
        this.settings = new UIFormModelSettings();
        this.settings.full(this.editor);
        this.settings.setVisible(false);

        this.openIcon = new UIIcon(Icons.PLAYER, (b) -> this.toggle());
        this.openIcon.tooltip(UIKeys.SELECTION_MODEL_EDITOR, Direction.RIGHT);
        this.openIcon.activePrimary();
        this.openIcon.setEnabled(false);
    }

    public UIRenderable createBackground()
    {
        return new UIRenderable((UIContext context) ->
        {
            if (this.settings.isVisible())
            {
                context.batcher.box(this.editor.area.x, this.editor.area.y, this.editor.area.ex(), this.editor.area.ey(), Colors.A75);
            }
        });
    }

    public boolean isOpen()
    {
        return this.settings != null && this.settings.isVisible();
    }

    private ModelForm getEditedModelForm()
    {
        return this.editor.editor != null && this.editor.editor.form instanceof ModelForm form && form.hasModelFiles() ? form : null;
    }

    /** Enables the icon only when the edited form has a model, and follows the model when another form is picked. */
    public void refresh()
    {
        if (this.openIcon == null)
        {
            return;
        }

        ModelForm form = this.getEditedModelForm();
        String model = form == null ? null : form.model.get();
        boolean has = model != null && !model.isEmpty();

        this.openIcon.setEnabled(has);

        if (this.isOpen())
        {
            if (has)
            {
                this.settings.save();
                this.settings.open(model);
            }
            else
            {
                this.close();
            }
        }
    }

    public void toggle()
    {
        if (this.isOpen())
        {
            this.close();

            return;
        }

        ModelForm form = this.getEditedModelForm();

        if (form == null || form.model.get() == null || form.model.get().isEmpty())
        {
            return;
        }

        this.sidebarsWereOpen = this.editor.forms.isVisible() || this.editor.rightSidebar.isVisible();

        if (this.sidebarsWereOpen)
        {
            this.editor.sidebars.toggleSidebar();
        }

        this.settings.open(form.model.get());
        this.settings.setVisible(true);
        this.settings.setActive(true);
        this.editor.resize();
    }

    /** Saves what changed and gives the form editor back, restoring the sidebars as they were. */
    public void close()
    {
        if (!this.isOpen())
        {
            return;
        }

        this.settings.save();
        this.settings.setActive(false);
        this.settings.setVisible(false);

        if (this.sidebarsWereOpen && !(this.editor.forms.isVisible() || this.editor.rightSidebar.isVisible()))
        {
            this.editor.sidebars.toggleSidebar();
        }

        this.editor.resize();
    }
}
