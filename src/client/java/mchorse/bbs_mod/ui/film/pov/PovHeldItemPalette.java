package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.function.Consumer;

/** Single held-item document using the existing form editor's picking, gizmos and undo. */
public final class PovHeldItemPalette extends UIFormPalette
{
    private BaseType original;

    public static PovHeldItemPalette open(UIElement parent, ItemForm item, PovHeldItemPreviewScene scene,
        Consumer<ItemForm> callback)
    {
        if (parent.getContext() == null || !parent.getRoot().getChildren(UIFormPalette.class).isEmpty()) return null;
        parent.getContext().unfocus();
        PovHeldItemPalette palette = new PovHeldItemPalette(form -> callback.accept((ItemForm) form));
        palette.original = item.toData();
        palette.full(parent);
        parent.add(palette);
        palette.setSelected(item);
        palette.edit(true);
        palette.editor.renderer.setPreviewScene(scene);
        palette.resize();
        return palette;
    }

    private PovHeldItemPalette(Consumer<Form> callback)
    {
        super(callback);
    }

    @Override
    protected UIFormEditor createEditor()
    {
        return new HeldEditor(this);
    }

    @Override
    public void accept(Form form)
    {}

    @Override
    public void exit()
    {
        this.toggleEditor();
    }

    @Override
    public void toggleEditor()
    {
        if (!this.editor.isEditing())
        {
            super.toggleEditor();
            return;
        }
        if (this.editor.modelSettings.askClose(this::toggleEditor)) return;
        Form edited = this.editor.finish();
        if (!this.original.equals(edited.toData())) this.callback.accept(edited);
        this.removeFromParent();
    }

    private static final class HeldEditor extends UIFormEditor
    {
        private HeldEditor(UIFormPalette palette)
        {
            super(palette);
            this.openStateEditor.removeFromParent();
            this.toggleSidebar.removeFromParent();
            this.formModeBtn.removeFromParent();
            this.keyframeModeBtn.removeFromParent();
        }

        @Override
        protected UIForm createFormPanel(Form form)
        {
            return new HeldForm();
        }

        @Override
        public void resize()
        {
            this.forms.setVisible(false);
            this.rightSidebar.setVisible(!this.modelSettings.isOpen());
            super.resize();
            this.forms.setVisible(false);
        }
    }

    private static final class HeldForm extends UIForm<ItemForm>
    {
        private final UIItemStack stack;

        private HeldForm()
        {
            this.registerDefaultPanels();
            this.defaultPanel = this.generalPanel;
            this.stack = new UIItemStack(item -> this.form.stack.set(item.copy()));
            this.generalPanel.options.removeAll();
            this.generalPanel.options.add(this.stack, this.generalPanel.transform);
        }

        @Override
        public void startEdit(ItemForm form)
        {
            super.startEdit(form);
            this.stack.setStack(form.stack.get());
        }
    }
}
