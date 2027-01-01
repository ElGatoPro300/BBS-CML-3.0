package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISaveChangesOverlayPanel;
import mchorse.bbs_mod.ui.model.UIFormModelSettings;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

/** Opens the settings of the model of the edited form over the form editor, without leaving it. */
public class FormEditorModelSettingsController
{
    private final UIFormEditor editor;

    private UIFormModelSettings settings;
    private UIIcon openIcon;
    /** What is seen of the form editor when it is not covered, and what its inspector shows. */
    private final List<UIElement> covered = new ArrayList<>();
    private UIFormEditor.InspectorMode inspectorMode;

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
        /* The icons of the editor stand over the view of the model */
        this.settings.onLayout(() ->
        {
            if (this.isOpen())
            {
                this.editor.icons.resize();
            }
        });

        this.openIcon = new UIIcon(Icons.PLAYER, (b) -> this.toggle());
        this.openIcon.tooltip(UIKeys.SELECTION_MODEL_EDITOR, Direction.RIGHT);
        this.openIcon.activePrimary();
        this.openIcon.setEnabled(false);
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
            if (!this.askClose(() -> {}))
            {
                this.close();
            }

            return;
        }

        ModelForm form = this.getEditedModelForm();

        if (form == null || form.model.get() == null || form.model.get().isEmpty())
        {
            return;
        }

        /* The view of a scene is the one of that scene, which is not here */
        if (!this.editor.renderer.hasPreviewScene())
        {
            this.settings.preview().copyView(this.editor.renderer);
        }

        this.cover();
        this.settings.open(form.model.get());
        this.settings.setVisible(true);
        this.settings.setActive(true);
        this.editor.resize();
    }

    /** Hides the form editor: what is under the settings is not to be seen, nor to take clicks and keys. */
    private void cover()
    {
        this.inspectorMode = this.editor.getInspectorMode();

        for (UIElement element : List.of(this.editor.renderer, this.editor.forms, this.editor.rightSidebar, this.editor.statesEditor, this.editor.gizmoToolbar.getRoot()))
        {
            if (element.isVisible())
            {
                element.setVisible(false);
                this.covered.add(element);
            }
        }

        this.editor.toggleSidebar.setEnabled(false);
        this.editor.openStateEditor.setEnabled(false);
    }

    private void uncover()
    {
        this.covered.forEach((element) -> element.setVisible(true));
        this.covered.clear();
        this.editor.toggleSidebar.setEnabled(true);
        this.editor.openStateEditor.setEnabled(true);
        /* With no timeline in sight, the inspector had left the keyframe */
        this.editor.setInspectorMode(this.inspectorMode);
    }

    /**
     * Asks what to do with a geometry that is not saved, before the model editor or the form editor closes.
     *
     * @param next goes on with what was going to be done, once the model editor is closed
     * @return whether it asks: nothing is to be closed yet
     */
    public boolean askClose(Runnable next)
    {
        if (!this.isOpen() || !this.settings.hasUnsavedGeometry())
        {
            return false;
        }

        UISaveChangesOverlayPanel.open(this.editor.getContext(), this.settings.getGeometryFile(), () ->
        {
            if (this.settings.saveAll())
            {
                this.close();
                next.run();
            }
        }, () ->
        {
            this.settings.discardGeometry();
            this.close();
            next.run();
        }, () -> {});

        return true;
    }

    /** Saves the settings that changed and gives the form editor back, as it was. */
    public void close()
    {
        if (!this.isOpen())
        {
            return;
        }

        this.settings.save();
        this.settings.setActive(false);
        this.settings.setVisible(false);
        this.uncover();
        this.editor.resize();
    }
}
