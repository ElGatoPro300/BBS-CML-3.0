package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.smear.SmearCopiesMenu;
import mchorse.bbs_mod.modifiers.types.variables.RuleReach;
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
import mchorse.bbs_mod.ui.framework.elements.buttons.UICategoryTab;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;
import java.util.function.Consumer;

/**
 * The stack of a form in its editor: a header that says what is seen ({@link ModifierView}), a section for the modifiers and one for the
 * constraints, each with its buttons and its list, and the inspector of what is picked. One panel serves the tabs of both families, so
 * going from one to the other keeps what each list has picked, scrolled and folded.
 */
public class UIModifierStackPanel extends UIElement
{
    public final UIModifierPreviewControls previewControls;

    private final UITabStrip header;
    private final UIModifierSection modifiers;
    private final UIModifierSection constraints;
    private final List<UIModifierSection> sections;

    private Form form;
    private ModifierView view = ModifierView.MODIFIERS;
    private final Consumer<ModifierView> select;
    /** The section where something was picked last. */
    private UIModifierSection active;
    /** Optional: mark form undo unmergeable around structural binding writes. */
    private Runnable markUndoUnmergeable;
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
            ModifierFamily family = ModifierFamily.of(modifier);
            UIModifierSection section = UIModifierStackPanel.this.section(family);

            if (!section.isVisible() && ModifiersFeatures.isEnabled(family))
            {
                UIModifierStackPanel.this.select.accept(ModifierView.of(family));
            }

            UIModifierStackPanel.this.clearInspector(section);
            UIModifierStackPanel.this.refresh(section);
            section.list.pickModifier(modifier);
        }
    };

    /** @param select told what is chosen in the header; whoever holds the panel answers with {@link #showView}, as a family can have its own tab */
    public UIModifierStackPanel(Consumer<ModifierView> select)
    {
        this.setUndoId("modifier_stack");

        this.select = select;
        this.header = this.createHeader();
        this.modifiers = this.createSection(ModifierFamily.MODIFIER);
        this.constraints = this.createSection(ModifierFamily.CONSTRAINT);
        this.sections = List.of(this.modifiers, this.constraints);
        this.active = this.modifiers;
        this.previewControls = new UIModifierPreviewControls();

        this.column(4).vertical().stretch();
        this.add(this.header, this.modifiers, this.constraints, this.previewControls);
        this.showView(this.view);
    }

    private UITabStrip createHeader()
    {
        UITabStrip header = new UITabStrip(ScrollDirection.HORIZONTAL);

        header.active(() -> this.view.ordinal()).background(() -> 0xff10151e).fixed();
        header.row(0);
        header.h(TimelineChrome.HEADER_HEIGHT);

        for (ModifierView view : ModifierView.values())
        {
            UICategoryTab tab = new UICategoryTab(view.icon, view.label, view.label, () -> this.view == view, () -> this.select.accept(view));

            tab.wh(0, TimelineChrome.HEADER_HEIGHT);
            header.addTab(tab);
        }

        return header;
    }

    private UIModifierSection createSection(ModifierFamily family)
    {
        UIModifierSection[] made = new UIModifierSection[1];
        UIModifierSection section = new UIModifierSection(
            family, () -> this.openPicker(made[0]), () -> this.removeSelected(made[0]), (selected) -> this.onSelection(made[0], selected)
        );

        made[0] = section;
        section.list.context((menu) -> this.fillContextMenu(section, menu));
        section.list.setOnReordered(() -> this.onFoldersChanged(section));
        section.list.setBeforeReorder(this::markUnmergeable);

        return section;
    }

    private UIModifierSection section(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? this.constraints : this.modifiers;
    }

    public ModifierView getView()
    {
        return this.view;
    }

    /** Shows one family or both. What is picked in the other one stays picked, except with both: there is one inspector for the two lists. */
    public void showView(ModifierView view)
    {
        this.view = view;
        this.header.setVisible(ModifiersFeatures.isEnabled() && ModifiersFeatures.areConstraintsEnabled());

        for (UIModifierSection section : this.sections)
        {
            section.setVisible(view.shows(section.family) && ModifiersFeatures.isEnabled(section.family));

            this.readStack(section);

            if (view == ModifierView.ALL && section != this.active)
            {
                this.deselect(section);
            }

            if (section.inspector != null)
            {
                section.inspector.setVisible(section.isVisible());
            }
        }

        this.relayout();
    }

    /** The other tabs change the stack too, as the controls of the IK do. What was picked and is gone is not picked any more. */
    private void readStack(UIModifierSection section)
    {
        if (this.form == null || !section.list.isStale())
        {
            return;
        }

        int picked = this.form.modifiers.getAllTyped().indexOf(section.list.getSelectedModifier());

        section.list.refreshFromStack();
        this.deselect(section);

        if (picked >= 0)
        {
            section.list.pickModifier(picked);
        }
    }

    public void setPreviewClock(ModifierPreviewClock clock)
    {
        this.previewControls.setClock(clock);
        this.update();
    }

    public void setForm(Form form)
    {
        this.form = form;

        for (UIModifierSection section : this.sections)
        {
            this.clearInspector(section);
            section.list.setSource(form == null ? null : form.modifiers, form == null ? null : form.modifierFolders);
        }

        this.update();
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
     * selected modifier, the state of its render layers section and whether both families were seen are kept in the undo snapshot and set again after the rebuild.
     */
    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putInt("index", this.active.list.getSelectedStackIndex());
        data.putBool("layers", this.active.inspector != null && this.active.inspector.isLayersOpen());
        data.putBool("all", this.view == ModifierView.ALL);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getBool("all"))
        {
            this.showView(ModifierView.ALL);
        }

        int index = data.getInt("index");

        if (this.form == null || index < 0 || index >= this.form.modifiers.size())
        {
            return;
        }

        UIModifierSection section = this.section(ModifierFamily.of(this.form.modifiers.getAllTyped().get(index)));

        if (section.list.pickModifier(index) && section.inspector != null)
        {
            section.inspector.setLayersOpen(data.getBool("layers"));
        }
    }

    /** The folders of a family of the form (the form side only: this editor has no context stack). */
    private ModifierFolderEditor folderEditor(UIModifierSection section)
    {
        return new ModifierFolderEditor(this.form.modifiers, null, this.form.modifierFolders, null, null, section.family);
    }

    private ModifierFolderActions folderActions(UIModifierSection section)
    {
        return new ModifierFolderActions(this::getContext, this::guardedWrite, () -> this.onFoldersChanged(section), this::removeFolderMember);
    }

    private void fillContextMenu(UIModifierSection section, ContextMenuManager menu)
    {
        if (this.form == null)
        {
            return;
        }

        ModifierFolderEditor editor = this.folderEditor(section);
        ModifierFolderActions actions = this.folderActions(section);
        ModifierListRow row = section.list.rowAtCursor(this.getContext());
        List<Modifier> host = this.form.modifiers.getAllTyped();

        if (row != null && row.modifier() instanceof SmearModifier smear && SmearCopies.trailOf(smear, host) != null)
        {
            menu.action(Icons.ONION_SKIN, SmearCopiesMenu.label(), () -> SmearCopiesMenu.change(this.getContext(), this.form, smear, host, null, this.stackEditor));
        }

        if (row != null && row.header())
        {
            boolean locked = row.definition() != null && row.definition().locked();

            actions.fillFolder(menu, editor, row.folder(), ModifierFolderHeader.colorOf(row.folder(), row.definition() == null ? -1 : row.definition().color()), locked, true);
        }
        else if (row != null)
        {
            actions.fillModifier(menu, editor, row.modifier());
        }

        actions.fillAdd(menu, editor);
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
    private void onFoldersChanged(UIModifierSection section)
    {
        Modifier selected = section.list.getSelectedModifier();
        String folder = section.list.getSelectedFolder();

        this.clearInspector(section);
        this.refresh(section);

        if (selected != null)
        {
            section.list.pickModifier(selected);
        }
        else if (folder != null)
        {
            section.list.selectFolderRow(folder);
            this.update();
        }
    }

    /** Removes a modifier of a removed folder as the Remove button does (promoted into the contexts when keyed). */
    private void removeFolderMember(Modifier modifier)
    {
        ModifierOwnershipUi.removeOrPromoteFromForm(this.getContext(), this.form, modifier);
    }

    private void refresh(UIModifierSection section)
    {
        section.list.refreshFromStack();
        this.update();
    }

    private void openPicker(UIModifierSection section)
    {
        UIContext context = this.getContext();

        if (this.form == null || context == null)
        {
            return;
        }

        context.replaceContextMenu(new UIModifierPickerMenu(
            FormCapabilitiesBuilder.from(this.form),
            this.form.modifiers.getKind(),
            section.family,
            (type) -> type.supportsStack(this.form.modifiers.getKind()),
            (type) -> this.addModifierType(section, type),
            null
        ));
    }

    private void addModifierType(UIModifierSection section, Link type)
    {
        if (this.form == null || type == null)
        {
            return;
        }

        Modifier created = ModifierRegistry.INSTANCE.create(type);

        created.configureForForm(this.form);

        List<Modifier> host = RuleReach.above(this.form);

        host.addAll(this.form.modifiers.getAllTyped());
        created.configureForHost(section.family, host);

        this.form.modifiers.addModifier(created);
        this.refresh(section);
        section.list.pickModifier(this.form.modifiers.size() - 1);
    }

    private void removeSelected(UIModifierSection section)
    {
        if (this.form == null)
        {
            return;
        }

        String folder = section.list.getSelectedFolder();

        if (folder != null)
        {
            this.folderActions(section).removeFolder(this.folderEditor(section), folder);

            return;
        }

        Modifier current = section.list.getSelectedModifier();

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

        this.refresh(section);
        this.deselect(section);
        this.update();
    }

    private void onSelection(UIModifierSection section, List<Modifier> selected)
    {
        this.clearInspector(section);
        this.active = section;

        if (this.view == ModifierView.ALL)
        {
            this.deselect(section == this.modifiers ? this.constraints : this.modifiers);
        }

        Modifier modifier = this.form == null || selected == null || selected.isEmpty() ? null : selected.get(0);
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        UIModifierPanel panel = descriptor == null ? null : descriptor.createEditorPanel(modifier);

        if (panel == null)
        {
            this.update();

            return;
        }

        panel.setForm(this.form);
        panel.setHostModifiers(() -> this.form == null ? List.of() : this.form.modifiers.getAllTyped());
        panel.setTrackPickInteraction(null, this.markUndoUnmergeable);
        panel.setStackEditor(this.stackEditor);
        panel.fill(modifier);
        section.inspector = new UIModifierInspectorFrame(panel, ModifierRegistry.INSTANCE.get(modifier.getType()));
        section.inspector.setVisible(section.isVisible());
        this.add(section.inspector);
        this.update();
        this.relayout();
    }

    private void relayout()
    {
        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
    }

    private void deselect(UIModifierSection section)
    {
        this.clearInspector(section);
        section.list.deselect();
        section.update(this.form != null);
    }

    private void clearInspector(UIModifierSection section)
    {
        if (section.inspector != null)
        {
            section.inspector.removeFromParent();
            section.inspector = null;
        }
    }

    private void update()
    {
        for (UIModifierSection section : this.sections)
        {
            section.update(this.form != null);
        }

        this.previewControls.setVisible(this.form != null && this.previewControls.hasClock());
    }
}
