package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.smear.SmearCopiesMenu;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.ModifierOwnershipUi;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierInspectorFrame;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierFolderActions;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierFolderHeader;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Form-editor subsection: stack list, Add picker, and per-type inspector.
 */
public class UIModifierStackPanel extends UIElement
{
    private static final int VISIBLE_ROWS = 6;
    private static final int MIN_ROWS = 3;
    private static final int MAX_ROWS = 30;
    private static final int RESIZER_H = 6;

    /** The height of the list the author chose (without the margins and the bar), kept for the session; 0 = the default. */
    private static int savedListHeight;
    private static final int LIST_INSET = 2;

    public final UIButton addButton;
    public final UIButton removeButton;
    public final UIElement listZone;
    public final UIModifierList list;
    public final UILabel emptyHint;
    public final UIModifierPreviewControls previewControls;

    private Form form;
    private UIElement inspector;
    /** Optional: mark form undo unmergeable around structural binding writes. */
    private Runnable markUndoUnmergeable;
    private final ModifierFolderActions folderActions;
    private final ModifierStackEditor stackEditor = new ModifierStackEditor()
    {
        @Override
        public void write(Runnable change)
        {
            UIModifierStackPanel.this.guardedWrite(change);
        }

        @Override
        public void show(Modifier modifier)
        {
            UIModifierStackPanel.this.clearInspector();
            UIModifierStackPanel.this.refresh();
            UIModifierStackPanel.this.list.pickModifier(modifier);
        }
    };

    public UIModifierStackPanel()
    {
        this.addButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_ADD, (b) -> this.openPicker());
        this.setUndoId("modifier_stack");
        this.removeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, (b) -> this.removeSelected());

        this.list = new UIModifierList((selected) -> this.onSelection(selected));
        this.list.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);
        this.folderActions = new ModifierFolderActions(this::getContext, this::guardedWrite, this::onFoldersChanged, this::removeFolderMember);
        this.list.context(this::fillContextMenu);
        this.list.setOnReordered(this::onFoldersChanged);
        this.list.setBeforeReorder(this::markUnmergeable);

        this.emptyHint = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY)
            .color(Colors.GRAY)
            .labelAnchor(0.5F, 0.5F);

        this.listZone = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int surface = BBSSettings.isSurfaceBlur()
                    ? 0x22000000
                    : BBSSettings.surfaceRecessed();

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), surface);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                    BBSSettings.outlineFor(surface));

                super.render(context);
            }
        };

        /* The height of the list is the one the author dragged it to, kept while the game runs; else six rows */
        int listH = savedListHeight > 0 ? savedListHeight : UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS;

        this.listZone.h(listH + LIST_INSET * 2 + RESIZER_H);
        this.list.relative(this.listZone).xy(LIST_INSET, LIST_INSET).w(1F, -LIST_INSET * 2).h(1F, -LIST_INSET * 2 - RESIZER_H);
        this.emptyHint.relative(this.listZone).xy(LIST_INSET, LIST_INSET).w(1F, -LIST_INSET * 2).h(1F, -LIST_INSET * 2 - RESIZER_H);
        this.listZone.add(this.list, this.emptyHint);
        this.listZone.add(this.createListResizer());

        this.previewControls = new UIModifierPreviewControls();

        this.column(4).vertical().stretch();
        this.add(UI.row(this.addButton, this.removeButton), this.listZone, this.previewControls);
    }

    /** The bar under the list: dragging it up or down sets how many rows the list shows. */
    private UIDraggable createListResizer()
    {
        UIDraggable resizer = new UIDraggable((context) ->
        {
            int rowH = UIStringList.DEFAULT_HEIGHT;
            int height = context.mouseY - this.listZone.area.y - LIST_INSET - RESIZER_H;
            int clamped = Math.max(rowH * MIN_ROWS, Math.min(rowH * MAX_ROWS, height));

            savedListHeight = clamped;
            this.listZone.h(clamped + LIST_INSET * 2 + RESIZER_H);

            if (this.getRoot() != null)
            {
                this.getRoot().resize();
            }
        });

        resizer.cursors(GLFW.GLFW_VRESIZE_CURSOR, GLFW.GLFW_VRESIZE_CURSOR);
        resizer.relative(this.listZone).x(0F).y(1F, -RESIZER_H).w(1F).h(RESIZER_H);
        resizer.rendering((context) ->
        {
            int grip = Colors.setA(Colors.WHITE, resizer.area.isInside(context) ? 0.8F : 0.35F);
            int midX = resizer.area.mx();

            context.batcher.box(midX - 12, resizer.area.my() - 1, midX + 12, resizer.area.my() + 1, grip);
        });

        return resizer;
    }

    public void setPreviewClock(ModifierPreviewClock clock)
    {
        this.previewControls.setClock(clock);
        this.updateEmptyHint();
    }

    public void setForm(Form form)
    {
        this.form = form;
        this.clearInspector();

        if (form == null)
        {
            this.list.setSource(null, null);
        }
        else
        {
            this.list.setSource(form.modifiers, form.modifierFolders);
        }

        this.updateEmptyHint();
    }

    /**
     * Form editor may wire this to {@code UIFormUndoHandler#markNextUndoUnmergeable}.
     */
    public void setMarkUndoUnmergeable(Runnable markUndoUnmergeable)
    {
        this.markUndoUnmergeable = markUndoUnmergeable;
    }

    /**
     * An undo or redo rebuilds the editor of the form (see {@code UIFormEditor#applyAllUndoData}), which empties the stack list and the inspector: the index of the
     * selected modifier and the state of its render layers section are kept in the undo snapshot and picked again after the rebuild.
     */
    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putInt("index", this.list.getSelectedStackIndex());
        data.putBool("layers", this.inspector instanceof UIModifierInspectorFrame frame && frame.isLayersOpen());
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (this.form == null || !this.list.pickModifier(data.getInt("index")))
        {
            return;
        }

        if (this.inspector instanceof UIModifierInspectorFrame frame)
        {
            frame.setLayersOpen(data.getBool("layers"));
        }
    }

    /** The folders of the form (the form side only: this editor has no context stack). */
    private ModifierFolderEditor folderEditor()
    {
        return new ModifierFolderEditor(this.form.modifiers, null, this.form.modifierFolders, null, null);
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        if (this.form == null)
        {
            return;
        }

        ModifierFolderEditor editor = this.folderEditor();
        ModifierListRow row = this.list.rowAtCursor(this.getContext());
        List<Modifier> host = this.form.modifiers.getAllTyped();

        if (row != null && row.modifier() instanceof SmearModifier smear)
        {
            boolean copies = SmearCopies.trailOf(smear, host) != null;

            menu.action(Icons.ONION_SKIN, SmearCopiesMenu.label(copies), () -> SmearCopiesMenu.change(this.getContext(), this.form, smear, host, null, this.stackEditor));
        }

        menu.action(Icons.ONION_SKIN, SmearCopiesMenu.createLabel(), () -> SmearCopiesMenu.create(this.getContext(), this.form, this.form.modifiers, host, null, this.stackEditor));

        if (row != null && row.header())
        {
            boolean locked = row.definition() != null && row.definition().locked();

            this.folderActions.fillFolder(menu, editor, row.folder(), ModifierFolderHeader.colorOf(row.folder(), row.definition() == null ? -1 : row.definition().color()), locked, true);
        }
        else if (row != null)
        {
            this.folderActions.fillModifier(menu, editor, row.modifier());
        }

        this.folderActions.fillAdd(menu, editor);
    }

    /** A folder edit is its own undo step: it never merges with the edit before it. */
    private void markUnmergeable()
    {
        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }
    }

    private void guardedWrite(Runnable write)
    {
        this.markUnmergeable();
        write.run();
    }

    /** After a folder edit the rows are rebuilt; the modifier or the folder that was selected stays selected. */
    private void onFoldersChanged()
    {
        Modifier selected = this.list.getSelectedModifier();
        String folder = this.list.getSelectedFolder();

        this.clearInspector();
        this.refresh();

        if (selected != null)
        {
            this.list.pickModifier(selected);
        }
        else if (folder != null)
        {
            this.list.selectFolderRow(folder);
            this.updateEmptyHint();
        }
    }

    /** Removes a modifier of a removed folder as the Remove button does (promoted into the contexts when keyed). */
    private void removeFolderMember(Modifier modifier)
    {
        ModifierOwnershipUi.removeOrPromoteFromForm(this.getContext(), this.form, modifier);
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
            this.form.modifiers.getKind(),
            (type) -> type.supportsStack(this.form.modifiers.getKind()),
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

        Modifier created = ModifierRegistry.INSTANCE.create(type);

        created.configureForForm(this.form);

        this.form.modifiers.addModifier(created);
        this.refresh();

        int index = this.form.modifiers.size() - 1;

        if (index >= 0)
        {
            this.list.pickModifier(index);
        }
    }

    private void removeSelected()
    {
        if (this.form == null)
        {
            return;
        }

        String folder = this.list.getSelectedFolder();

        if (folder != null)
        {
            this.folderActions.removeFolder(this.folderEditor(), folder);

            return;
        }

        Modifier current = this.list.getSelectedModifier();

        if (current == null)
        {
            return;
        }

        UIContext context = this.getContext();

        /* 4j: keyed contexts → promote clones into context stacks; else hard-remove. */
        boolean hadKeys = ModifierKeyframeUiCleanup.hasKeysForModifier(context, this.form, current);

        if (!ModifierOwnershipUi.removeOrPromoteFromForm(context, this.form, current))
        {
            return;
        }

        if (hadKeys && context != null)
        {
            context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_PROMOTED_TO_CONTEXT);
        }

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
        panel.setHostModifiers(() -> this.form == null ? List.of() : this.form.modifiers.getAllTyped());
        panel.setTrackPickInteraction(null, this.markUndoUnmergeable);
        panel.setStackEditor(this.stackEditor);
        panel.fill(modifier);
        this.inspector = new UIModifierInspectorFrame(panel, ModifierRegistry.INSTANCE.get(modifier.getType()));
        this.add(this.inspector);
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
        boolean empty = !hasForm || (this.form.modifiers.size() == 0 && this.form.modifierFolders.get().isEmpty());
        boolean hasSelection = this.list.getSelectedModifier() != null || this.list.getSelectedFolder() != null;

        this.addButton.setVisible(hasForm);
        this.addButton.setEnabled(hasForm);
        this.removeButton.setVisible(hasForm);
        this.removeButton.setEnabled(hasForm && hasSelection);
        this.listZone.setVisible(hasForm);
        this.previewControls.setVisible(hasForm && this.previewControls.hasClock());
        this.emptyHint.setVisible(hasForm && empty);
        this.list.setVisible(hasForm && !empty);
    }
}
