package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One foldable Replay binding: header actions + numeric toggles or pose mask/bones.
 */
public class UIModifierReplayBindingRow extends UIElement
{
    private static final int BONE_ROWS = 6;
    private static final int AXIS_TOGGLE_WIDTH = 30;

    private final ModifierReplayBinding binding;
    private final Form form;
    private final String instanceId;
    private final ModifierAnimatableSink sink;
    private final Runnable markUndo;
    private final Runnable onRemove;
    private final Runnable onMoveUp;
    private final Runnable onMoveDown;

    private boolean expanded = true;
    private final UIIcon fold;
    private final UILabel title;
    private final UIIcon moveUp;
    private final UIIcon moveDown;
    private final UIIcon remove;
    private final UIElement header;
    private final UIElement body;
    private boolean orphan;
    private boolean suppressBoneSync;
    private boolean suppressWeightSync;

    public UIModifierReplayBindingRow(
        ModifierReplayBinding binding,
        Form form,
        String instanceId,
        ModifierAnimatableSink sink,
        Runnable markUndo,
        Runnable onRemove,
        Runnable onMoveUp,
        Runnable onMoveDown
    )
    {
        this.binding = binding;
        this.form = form;
        this.instanceId = instanceId == null ? "" : instanceId;
        this.sink = sink;
        this.markUndo = markUndo;
        this.onRemove = onRemove;
        this.onMoveUp = onMoveUp;
        this.onMoveDown = onMoveDown;

        this.fold = new UIIcon(Icons.ARROW_DOWN, (b) -> this.toggleExpanded());
        this.fold.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.title = UI.label(IKey.EMPTY, UIConstants.CONTROL_HEIGHT).labelAnchor(0F, 0.5F);
        this.moveUp = new UIIcon(Icons.MOVE_UP, (b) ->
        {
            if (this.onMoveUp != null)
            {
                this.onMoveUp.run();
            }
        });
        this.moveDown = new UIIcon(Icons.MOVE_DOWN, (b) ->
        {
            if (this.onMoveDown != null)
            {
                this.onMoveDown.run();
            }
        });
        this.remove = new UIIcon(Icons.REMOVE, (b) ->
        {
            if (this.onRemove != null)
            {
                this.onRemove.run();
            }
        });
        this.moveUp.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.moveDown.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.remove.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_REMOVE);

        this.header = UI.row(
            2, 0, UIConstants.CONTROL_HEIGHT,
            this.fold, this.title, this.moveUp, this.moveDown, this.remove
        );
        this.header.row(2).preferred(1);

        this.body = new UIElement();
        this.body.column(2).vertical().stretch();

        this.column(2).vertical().stretch();
        this.add(this.header, this.body);
        this.refreshTitle();
        this.rebuildBody();
    }

    public void setMoveEnabled(boolean up, boolean down)
    {
        this.moveUp.setEnabled(up);
        this.moveDown.setEnabled(down);
    }

    private void toggleExpanded()
    {
        this.expanded = !this.expanded;
        this.fold.both(this.expanded ? Icons.ARROW_DOWN : Icons.ARROW_RIGHT);
        this.body.setVisible(this.expanded);
        this.resize();

        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
    }

    private void refreshTitle()
    {
        String path = this.binding.targetPath.get();
        String family = this.binding.timelineFamily.get();

        this.orphan = this.isOrphan(path);

        IKey label = path == null || path.isEmpty()
            ? UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_MISSING
            : IKey.constant(path);

        if (family != null && !family.isEmpty())
        {
            this.title.label = UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_FAMILY.format(label, IKey.constant(family));
        }
        else
        {
            this.title.label = label;
        }

        this.title.tooltip(this.orphan ? UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND : IKey.EMPTY);
    }

    private boolean isOrphan(String path)
    {
        if (path == null || path.isEmpty())
        {
            return true;
        }

        if (this.binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
        {
            return false;
        }

        return this.resolveProperty() == null;
    }

    private BaseValueBasic resolveProperty()
    {
        if (this.form == null)
        {
            return null;
        }

        String path = this.binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return null;
        }

        return FormUtils.getProperty(this.form, path);
    }

    private void rebuildBody()
    {
        this.body.removeAll();

        if (this.binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
        {
            this.mountPoseBody();
        }
        else
        {
            this.mountNumericBody();
        }

        this.body.setVisible(this.expanded);
        this.resize();
    }

    private void mountNumericBody()
    {
        this.body.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNELS));

        List<String> options = this.numericChannelOptions();
        Set<String> selected = new HashSet<>(this.binding.channels.get());

        for (String channelId : options)
        {
            boolean on = selected.contains(channelId) || selected.contains("*");
            String id = channelId;
            UIToggle toggle = new UIToggle(
                IKey.constant(channelId),
                on,
                (b) -> this.writeChannel(id, b.getValue(), options)
            );

            this.body.add(toggle);
        }

        this.mountCompactChannelWeight(options, selected);
    }

    private void mountCompactChannelWeight(List<String> options, Set<String> selected)
    {
        if (!this.shouldOfferCompactWeight() || options.isEmpty())
        {
            return;
        }

        String primary = selected.contains("*")
            ? "*"
            : options.stream().filter(selected::contains).findFirst().orElse(null);

        if (primary == null)
        {
            return;
        }

        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), primary);
        float weight = this.sink.readFloat(param, 1F);
        UITrackpad trackpad = new UITrackpad((v) -> this.writeCompactWeight(param, v.floatValue()));

        trackpad.limit(0D, 1D);
        this.wireSinkTrackpad(trackpad);
        this.suppressWeightSync = true;

        try
        {
            trackpad.setValue(weight);
        }
        finally
        {
            this.suppressWeightSync = false;
        }

        this.body.add(UI.labelRow(
            UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
                IKey.constant(this.binding.targetPath.get()),
                IKey.constant(primary)
            ),
            trackpad
        ));
    }

    private boolean shouldOfferCompactWeight()
    {
        if (this.sink == null)
        {
            return false;
        }

        if (BBSSettings.modifiersShowCompanionTracks == null
            || !BBSSettings.modifiersShowCompanionTracks.get())
        {
            return false;
        }

        ModifierKeyframeMaps maps = this.sink.getMaps();

        if (maps == null || this.instanceId.isEmpty())
        {
            return false;
        }

        /* Compact bank: single weight chrome; expanded uses Binding companion tracks. */
        return maps.getActiveBank(this.instanceId) == ModifierKeyframeBank.COMPACT;
    }

    private List<String> numericChannelOptions()
    {
        LinkedHashSet<String> options = new LinkedHashSet<>();
        BaseValueBasic property = this.resolveProperty();

        if (property != null)
        {
            Object runtime = property.get();

            if (runtime instanceof ShapeKeys shapeKeys)
            {
                options.addAll(shapeKeys.shapeKeys.keySet());
            }
            else
            {
                options.add("*");
            }
        }

        for (String channel : this.binding.channels.get())
        {
            if (channel != null && !channel.isEmpty())
            {
                options.add(channel);
            }
        }

        if (options.isEmpty())
        {
            options.add("*");
        }

        return new ArrayList<>(options);
    }

    private void writeChannel(String channelId, boolean on, List<String> options)
    {
        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> next = new HashSet<>(this.binding.channels.get());

        if ("*".equals(channelId) || options.size() == 1 && options.contains("*"))
        {
            next.clear();

            if (on)
            {
                next.add("*");
            }
        }
        else
        {
            next.remove("*");

            if (on)
            {
                next.add(channelId);
            }
            else
            {
                next.remove(channelId);
            }
        }

        this.binding.channels.set(next);
        this.syncKeyedChannel(channelId, on, options);
    }

    private void syncKeyedChannel(String channelId, boolean on, List<String> options)
    {
        if (this.sink == null)
        {
            return;
        }

        String id = "*".equals(channelId) || options.size() == 1 && options.contains("*")
            ? "*"
            : channelId;
        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), id);

        if (param.isEmpty())
        {
            return;
        }

        if (on)
        {
            this.sink.writeFloat(param, 1F);
        }
        else
        {
            this.sink.clearFloatChannel(param);
        }
    }

    private void writeCompactWeight(String param, float value)
    {
        if (this.suppressWeightSync || this.sink == null || param == null || param.isEmpty())
        {
            return;
        }

        this.sink.writeFloat(param, value);
    }

    private void wireSinkTrackpad(UITrackpad trackpad)
    {
        trackpad.getEvents().register(UITrackpadDragStartEvent.class, (e) ->
        {
            if (this.sink != null)
            {
                this.sink.beginEdit();
            }
        });
        trackpad.getEvents().register(UITrackpadDragEndEvent.class, (e) ->
        {
            if (this.sink != null)
            {
                this.sink.endEdit();
            }
        });
    }

    private void mountPoseBody()
    {
        this.body.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_MASKS));
        this.mountPoseMaskToggles();
        this.body.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_BONES));

        UIBoneTreeList bones = new UIBoneTreeList((selected) -> this.writeBones(selected));

        bones.checks();
        bones.background();
        bones.h(UIStringList.DEFAULT_HEIGHT * BONE_ROWS);
        this.fillPoseBones(bones);
        this.body.add(bones);
    }

    private void mountPoseMaskToggles()
    {
        Set<String> selected = this.binding.channels.get();
        LinkedHashSet<String> ids = new LinkedHashSet<>(ModifierTransformComponent.SHAKE_DEFAULT_IDS);

        for (String id : selected)
        {
            if (ModifierTransformComponent.fromId(id) != null)
            {
                ids.add(id);
            }
        }

        List<UIElement> cells = new ArrayList<>();

        for (String componentId : ids)
        {
            boolean on = selected.contains(componentId);
            String id = componentId;
            UIToggle toggle = new UIToggle(
                IKey.constant(shortAxis(componentId)),
                on,
                (b) -> this.writePoseMask(id, b.getValue())
            );

            toggle.w(AXIS_TOGGLE_WIDTH);
            cells.add(toggle);
        }

        this.body.add(UI.row(2, 0, UIConstants.CONTROL_HEIGHT, cells.toArray(new UIElement[0])));
    }

    private static String shortAxis(String componentId)
    {
        ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);

        if (known == null)
        {
            return componentId;
        }

        return known.axis.name();
    }

    private void writePoseMask(String componentId, boolean on)
    {
        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> next = new HashSet<>(this.binding.channels.get());

        if (on)
        {
            next.add(componentId);
        }
        else
        {
            next.remove(componentId);
        }

        this.binding.channels.set(next);

        if (this.sink != null)
        {
            String param = ModifierKeyframePaths.replayMaskParam(
                this.binding.bindingId.get(), componentId
            );

            if (!param.isEmpty())
            {
                if (on)
                {
                    this.sink.writeFloat(param, 1F);
                }
                else
                {
                    this.sink.clearFloatChannel(param);
                }
            }
        }
    }

    private void fillPoseBones(UIBoneTreeList list)
    {
        this.suppressBoneSync = true;

        try
        {
            Set<String> selected = this.binding.bones.get();
            Set<String> known = new HashSet<>();

            if (this.form instanceof ModelForm modelForm)
            {
                ModelInstance model = ModelFormRenderer.getModel(modelForm);

                if (model != null)
                {
                    list.fillBones(model.model, model.getEffectiveDisabledBones());
                    known.addAll(list.getList());
                }
                else
                {
                    list.clear();
                }
            }
            else
            {
                list.clear();
            }

            Set<String> orphans = new HashSet<>();

            for (String bone : selected)
            {
                if (bone != null && !bone.isEmpty() && !known.contains(bone))
                {
                    orphans.add(bone);
                    list.addCustomRow(bone, bone, 0, true);
                }
            }

            list.orphans(orphans, (id) -> UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND);

            if (!orphans.isEmpty())
            {
                list.finishCustomFill();
            }

            List<String> current = new ArrayList<>();

            for (String bone : selected)
            {
                if (bone != null && !bone.isEmpty())
                {
                    current.add(bone);
                }
            }

            list.setCurrent(current);
        }
        finally
        {
            this.suppressBoneSync = false;
        }
    }

    private void writeBones(List<String> selected)
    {
        if (this.suppressBoneSync)
        {
            return;
        }

        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> previous = new HashSet<>(this.binding.bones.get());
        Set<String> next = selected == null ? Set.of() : new HashSet<>(selected);

        this.binding.bones.set(next);

        if (this.sink == null)
        {
            return;
        }

        for (String bone : next)
        {
            if (bone == null || bone.isEmpty() || previous.contains(bone))
            {
                continue;
            }

            String param = ModifierKeyframePaths.replayBoneParam(this.binding.bindingId.get(), bone);

            if (!param.isEmpty())
            {
                this.sink.writeFloat(param, 1F);
            }
        }

        for (String bone : previous)
        {
            if (bone == null || bone.isEmpty() || next.contains(bone))
            {
                continue;
            }

            String param = ModifierKeyframePaths.replayBoneParam(this.binding.bindingId.get(), bone);

            if (!param.isEmpty())
            {
                this.sink.clearFloatChannel(param);
            }
        }
    }

    @Override
    public void render(UIContext context)
    {
        if (this.orphan)
        {
            context.batcher.box(
                this.header.area.x,
                this.header.area.y,
                this.header.area.ex(),
                this.header.area.ey(),
                Colors.setA(Colors.RED, 0.28F)
            );
        }
        else
        {
            int wash = familyWash(this.binding.timelineFamily.get());

            if (wash != 0)
            {
                context.batcher.box(
                    this.header.area.x,
                    this.header.area.y,
                    this.header.area.ex(),
                    this.header.area.ey(),
                    wash
                );
            }
        }

        super.render(context);
    }

    private static int familyWash(String family)
    {
        if (family == null || family.isEmpty())
        {
            return 0;
        }

        int hash = family.hashCode();
        int r = 40 + (hash & 0x3F);
        int g = 40 + ((hash >> 6) & 0x3F);
        int b = 40 + ((hash >> 12) & 0x3F);

        return Colors.setA((r << 16) | (g << 8) | b, 0.22F);
    }
}
