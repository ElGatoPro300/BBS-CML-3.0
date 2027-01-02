package mchorse.bbs_mod.ui.forms;

import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.util.function.Consumer;

public class UIFormPalette extends UIElement implements IUIFormList
{
    public UIFormList list;
    public UIFormEditor editor;

    public Consumer<Form> callback;

    private final UIHomeBackground homeBackground = new UIHomeBackground();

    private UIFormCategory lastSelected;
    private Runnable onClose;
    private Runnable saveAction;
    private boolean background = true;
    private boolean cantExit;
    private boolean immersive;
    private boolean canModify;

    public static UIFormPalette open(UIElement parent, boolean editing, Form form, Consumer<Form> callback)
    {
        return open(parent, editing, form, false, callback);
    }

    public static UIFormPalette open(UIElement parent, boolean editing, Form form, boolean ignore, Consumer<Form> callback)
    {
        UIContext context = parent.getContext();

        if (!ignore)
        {
            if (!parent.getRoot().getChildren(UIFormPalette.class).isEmpty() || context == null)
            {
                return null;
            }
        }

        context.unfocus();

        UIFormPalette palette = new UIFormPalette(callback);

        palette.resetFlex().full(parent);
        palette.resize();

        parent.add(palette);

        palette.setSelected(form);
        palette.edit(editing);

        return palette;
    }

    public UIFormPalette(Consumer<Form> callback)
    {
        this.callback = callback;

        this.list = new UIFormList(this);
        this.list.full(this);

        this.editor = this.createEditor();
        this.editor.full(this);
        this.editor.setVisible(false);

        this.add(this.list, this.editor);

        this.eventPropagataion(EventPropagation.BLOCK_INSIDE).markContainer();

        this.keys().register(Keys.FORMS_EDIT, () ->
        {
            if (!this.editor.isEditing())
            {
                this.toggleEditor();
            }
        });

        /* The palette blocks the keys inside it, so the save shortcut of the panel below would never get here */
        this.keys().register(Keys.SAVE, this::save).active(() -> this.saveAction != null);
    }

    /**
     * Makes the save shortcut work while the palette is open: the form being edited is handed to the callback, as when the editor
     * closes, and then the given action runs.
     */
    public UIFormPalette onSave(Runnable saveAction)
    {
        this.saveAction = saveAction;

        return this;
    }

    private void save()
    {
        if (this.editor.isEditing() && this.editor.form != null)
        {
            this.accept(this.editor.form);
        }

        this.saveAction.run();
    }

    protected UIFormEditor createEditor()
    {
        return new UIFormEditor(this);
    }

    public void noBackground()
    {
        this.background = false;
    }

    public void cantExit()
    {
        this.cantExit = true;

        this.list.close.removeFromParent();
        this.eventPropagataion(EventPropagation.PASS);
    }

    public void canModify()
    {
        this.canModify = true;
    }

    public boolean isImmersive()
    {
        return this.immersive;
    }

    public void immersive()
    {
        this.immersive = true;
    }

    public UIFormPalette updatable()
    {
        this.editor.renderer.updatable();

        return this;
    }

    public UIFormPalette onClose(Runnable onClose)
    {
        this.onClose = onClose;

        return this;
    }

    public void edit(boolean editing)
    {
        if (editing != this.editor.isEditing())
        {
            this.toggleEditor();
        }
    }

    @Override
    public void exit()
    {
        if (!this.editor.isEditing())
        {
            if (!this.cantExit)
            {
                this.removeFromParent();

                if (this.onClose != null)
                {
                    this.onClose.run();
                    this.onClose = null;
                }
            }
        }
        else
        {
            this.toggleEditor();
        }
    }

    @Override
    public void toggleEditor()
    {
        boolean entering = !this.editor.isEditing();

        if (!entering && this.editor.modelSettings.askClose(this::toggleEditor))
        {
            return;
        }

        if (entering)
        {
            if (!BbsOpClientState.canUsePanels() || !BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR))
            {
                return;
            }

            Form selected = this.list.getSelected();

            if (selected instanceof ModelForm modelForm)
            {
                String modelId = modelForm.model.get();

                if (modelId != null && !AssetLockClient.canEdit(AssetLockType.MODEL, modelId))
                {
                    return;
                }
            }
        }

        this.events.emit(new UIToggleEditorEvent(this, entering));

        if (entering)
        {
            Form form = this.list.getSelected();

            if (this.editor.edit(form))
            {
                this.lastSelected = this.list.getSelectedCategory();
            }
        }
        else
        {
            Form form = this.editor.finish();

            if (this.canModify && BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR) && this.lastSelected.category.canModify(form))
            {
                int index = this.lastSelected.category.getForms().indexOf(this.lastSelected.selected);

                if (index >= 0)
                {
                    this.lastSelected.category.replaceForm(index, form);
                }
            }

            this.list.setSelected(form);
            this.accept(form);

            this.lastSelected = null;
        }

        this.list.setVisible(!this.editor.isEditing());
        this.editor.setVisible(this.editor.isEditing());
    }

    @Override
    public void accept(Form form)
    {
        if (this.callback != null)
        {
            this.callback.accept(form);
        }
    }

    public void setSelected(Form form)
    {
        this.list.setSelected(form);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            boolean wasEditing = this.editor.isEditing();

            this.exit();

            if (!this.cantExit)
            {
                return true;
            }

            if (wasEditing)
            {
                return true;
            }
        }

        return false;
    }

    public UIHomeBackground getHomeBackground()
    {
        return this.homeBackground;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.background)
        {
            if (!this.immersive || this.list.isVisible())
            {
                this.homeBackground.render(context, this.area);
            }
        }

        super.render(context);
    }
}
