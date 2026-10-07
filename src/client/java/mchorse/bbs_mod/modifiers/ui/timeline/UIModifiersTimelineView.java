package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

/**
 * Shared Modifiers timeline: mirrors form stack, edits {@link ModifierKeyframeMaps}.
 */
public class UIModifiersTimelineView extends UIElement
{
    private static final int VISIBLE_ROWS = 8;

    public final UILabel emptyHint;
    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;
    public final UIKeyframeEditor keyframeEditor;

    private final ModifierTimelineHost host;

    private Form lastForm;
    private ModifierKeyframeMaps lastMaps;
    private String lastFingerprint = "";

    public UIModifiersTimelineView(ModifierTimelineHost host)
    {
        this.host = host;
        this.trackModel = new ModifierTrackListModel();

        this.emptyHint = UI.label(UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY).background();

        this.tracks = new UIModifierList((selected) ->
        {
        });
        this.tracks.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.tracks.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        UIKeyframeEditor editor = new UIKeyframeEditor(this.host.createKeyframesView())
            .target(this.host.getEditTarget())
            .editPanelTopOffset(this.host.getEditPanelTopOffset())
            .editPanelProvider(this::createModifierInspector);

        if (this.host.getPickListener() != null)
        {
            editor.pickListener(this.host.getPickListener());
        }

        this.keyframeEditor = editor;
        this.keyframeEditor.setUndoId(this.host.getUndoId());
        this.keyframeEditor.view.duration(this.host.getDuration());
        this.keyframeEditor.view.backgroundRenderer(context ->
            this.host.renderBackground(context, this.keyframeEditor.view)
        );

        this.context(this::fillContextMenu);
        this.tracks.context(this::fillContextMenu);
        this.emptyHint.context(this::fillContextMenu);
        this.keyframeEditor.view.context(this::fillContextMenu);

        this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
        this.emptyHint.relative(this).x(0).y(0).w(1F).h(1F);
        this.tracks.setVisible(false);

        this.add(this.keyframeEditor, this.emptyHint, this.tracks);
        this.updateEmptyHint();
    }

    public int getLabelWidth()
    {
        return this.keyframeEditor.view.getLabelWidth();
    }

    /**
     * Re-bind tracks from the host form stack and keyframe maps.
     */
    public void sync()
    {
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        this.trackModel.bind(form == null ? null : form.modifiers);

        String fingerprint = this.trackModel.orderFingerprint();

        if (form == this.lastForm && maps == this.lastMaps && fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        boolean resetView = this.lastForm == null || this.lastFingerprint.isEmpty();

        this.lastForm = form;
        this.lastMaps = maps;
        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getStack());
        this.updateEmptyHint();
        this.updateKeyframeSheets(form, maps);

        if (resetView && !this.trackModel.isEmpty())
        {
            this.keyframeEditor.view.resetView();
        }
    }

    public void forceResync()
    {
        this.lastFingerprint = "";
        this.sync();
    }

    @Override
    public void render(UIContext context)
    {
        this.sync();
        super.render(context);
    }

    private void updateKeyframeSheets(Form form, ModifierKeyframeMaps maps)
    {
        this.keyframeEditor.view.removeAllSheets();

        if (form == null || maps == null || this.trackModel.isEmpty())
        {
            return;
        }

        List<UIKeyframeSheet> sheets = ModifierKeyframeSheetBuilder.buildSheets(form.modifiers, maps);

        for (UIKeyframeSheet sheet : sheets)
        {
            this.keyframeEditor.view.addSheet(sheet);
        }

        this.keyframeEditor.view.organizeTracks();
    }

    /**
     * Compact-package inspector: same {@link UIModifierPanel} as the form editor
     * (scope, filter, amount/speed defaults). Timeline keys remain on the channel.
     */
    private UIElement createModifierInspector(Keyframe keyframe)
    {
        Form form = this.host.getForm();
        UIKeyframeSheet sheet = this.keyframeEditor.getSheet(keyframe);

        if (form == null || sheet == null)
        {
            return null;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        Modifier modifier = form.modifiers.findByInstanceId(instanceId);

        if (modifier == null)
        {
            return null;
        }

        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        if (descriptor == null)
        {
            return null;
        }

        UIModifierPanel panel = descriptor.createEditorPanel(modifier);

        if (panel == null)
        {
            return null;
        }

        panel.setForm(form);
        panel.fill(modifier);

        return panel;
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        Form form = this.host.getForm();

        if (form == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context != null && !this.trackModel.isEmpty())
        {
            UIKeyframeSheet sheet = this.keyframeEditor.view.getDopeSheet().getSheet(context.mouseY);

            if (sheet != null)
            {
                String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
                Modifier modifier = form.modifiers.findByInstanceId(instanceId);

                if (modifier != null)
                {
                    int index = form.modifiers.getAllTyped().indexOf(modifier);

                    if (index > 0)
                    {
                        menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                        {
                            form.modifiers.moveModifier(index, index - 1);
                            this.afterStackChange();
                        });
                    }

                    if (index < form.modifiers.size() - 1)
                    {
                        menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                        {
                            form.modifiers.moveModifier(index, index + 1);
                            this.afterStackChange();
                        });
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                    {
                        form.modifiers.removeModifier(modifier);
                        ModifierKeyframeUiCleanup.removeChannelsForModifier(this.getContext(), form, modifier);
                        this.afterStackChange();
                    });
                }
            }
        }

        menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, () -> this.openPicker(form));
    }

    private void openPicker(Form form)
    {
        UIContext context = this.getContext();

        if (context == null || form == null)
        {
            return;
        }

        context.replaceContextMenu(new UIModifierPickerMenu(
            FormCapabilitiesBuilder.from(form),
            this::addModifierType,
            null
        ));
    }

    private void addModifierType(Link type)
    {
        Form form = this.host.getForm();

        if (form == null || type == null)
        {
            return;
        }

        form.modifiers.addModifier(ModifierRegistry.INSTANCE.create(type));
        this.afterStackChange();
    }

    private void afterStackChange()
    {
        this.forceResync();
        this.host.onModified();
    }

    private void updateEmptyHint()
    {
        boolean empty = this.trackModel.isEmpty();

        this.emptyHint.setVisible(empty);
        this.keyframeEditor.setVisible(!empty);
        this.tracks.setVisible(false);
    }
}
