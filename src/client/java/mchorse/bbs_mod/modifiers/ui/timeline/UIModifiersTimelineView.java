package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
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
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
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
    private final ModifierTrackHeaderChrome headerChrome;

    private Form lastForm;
    private ModifierKeyframeMaps lastMaps;
    private String lastFingerprint = "";

    public UIModifiersTimelineView(ModifierTimelineHost host)
    {
        this.host = host;
        this.trackModel = new ModifierTrackListModel();
        this.headerChrome = new ModifierTrackHeaderChrome(
            () -> this.trackModel.getStack(),
            this::forceResync,
            this::afterStackChange
        );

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
        this.keyframeEditor.view.trackHeaderChrome(this.headerChrome);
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

        String fingerprint = this.trackModel.orderFingerprint() + "\0" + this.expandFingerprint();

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

        List<UIKeyframeElement> elements = ModifierKeyframeSheetBuilder.buildElements(
            form.modifiers,
            maps,
            (instanceId) -> BBSSettings.editorLayoutSettings != null
                && BBSSettings.editorLayoutSettings.isModifierTrackExpanded(instanceId)
        );

        for (UIKeyframeElement element : elements)
        {
            this.keyframeEditor.view.addElement(element);
        }
    }

    private String expandFingerprint()
    {
        if (BBSSettings.editorLayoutSettings == null || this.trackModel.isEmpty())
        {
            return "";
        }

        StringBuilder builder = new StringBuilder();

        for (Modifier modifier : this.trackModel.getStack().getAllTyped())
        {
            String id = modifier.instanceId.get();

            if (BBSSettings.editorLayoutSettings.isModifierTrackExpanded(id))
            {
                builder.append(id).append('\n');
            }
        }

        return builder.toString();
    }

    /**
     * Same chrome as the form editor, but animatable params write keys at the
     * playhead via {@link ModifierAnimatableSink} (form defaults stay intact).
     */
    private UIElement createModifierInspector(Keyframe keyframe)
    {
        Form form = this.host.getForm();
        UIKeyframeSheet sheet = this.keyframeEditor.getSheet(keyframe);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (form == null || sheet == null || maps == null)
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

        panel.setAnimatableSink(new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> this.keyframeEditor.view.getTick()
        ));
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

                    ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

                    if (maps != null)
                    {
                        menu.action(Icons.CLOSE, UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_KEYS, () ->
                        {
                            maps.removeChannelsForInstance(modifier.instanceId.get());
                            this.afterStackChange();
                        });
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                    {
                        form.modifiers.removeModifier(modifier);

                        if (BBSSettings.editorLayoutSettings != null)
                        {
                            BBSSettings.editorLayoutSettings.setModifierTrackExpanded(modifier.instanceId.get(), false);
                        }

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
