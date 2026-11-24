package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskGroup;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Mounts and persists the Pose-track body (transform component mask toggles, bone tree list,
 * per-bone phase rows, and focused companion weight) for {@link UIModifierReplayBindingRow}.
 */
final class ModifierReplayPoseBody
{
    private static final int BONE_ROWS = 6;
    private static final int AXIS_TOGGLE_WIDTH = 30;
    private static final int GROUP_LABEL_MIN = 40;

    private final UIModifierReplayBindingRow row;
    private final ModifierReplayBinding binding;
    private final Form form;
    private final ModifierAnimatableSink sink;
    private final Runnable markUndo;
    private boolean suppressBoneSync;

    ModifierReplayPoseBody(
        UIModifierReplayBindingRow row,
        ModifierReplayBinding binding,
        Form form,
        ModifierAnimatableSink sink,
        Runnable markUndo
    )
    {
        this.row = row;
        this.binding = binding;
        this.form = form;
        this.sink = sink;
        this.markUndo = markUndo;
    }

    void mount(boolean forceWeightChrome, String focusedWeightParam)
    {
        this.row.mountBindingPhaseRow();
        this.row.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_MASKS));
        this.mountPoseMaskToggles();
        this.row.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_BONES));

        UIBoneTreeList bones = new UIBoneTreeList(this::writeBones);

        bones.checks();
        bones.background();
        bones.h(UIStringList.DEFAULT_HEIGHT * BONE_ROWS);
        this.fillPoseBones(bones);
        this.row.fields.add(bones);
        this.mountPoseBonePhaseRows(bones);
        this.mountFocusedPoseCompanionWeight(forceWeightChrome, focusedWeightParam);
    }

    /** Pose bone / mask weight when the side panel was opened from that companion track. */
    private void mountFocusedPoseCompanionWeight(boolean forceWeightChrome, String focusedWeightParam)
    {
        if (!forceWeightChrome || focusedWeightParam.isEmpty() || this.sink == null)
        {
            return;
        }

        if (!focusedWeightParam.contains("/bones/") && !focusedWeightParam.contains("/mask/"))
        {
            return;
        }

        int slash = focusedWeightParam.lastIndexOf('/');
        String leafId = slash == -1 ? focusedWeightParam : focusedWeightParam.substring(slash + 1);

        this.row.mountWeightTrackpad(focusedWeightParam, IKey.constant(leafId));
    }

    /** Per-bone Phase for selected pose bones (always visible with sink; not companion-gated). */
    private void mountPoseBonePhaseRows(UIBoneTreeList bones)
    {
        if (this.sink == null || bones == null)
        {
            return;
        }

        String bindingId = this.binding.bindingId.get();
        Set<String> selected = this.binding.bones.get();

        if (selected == null || selected.isEmpty())
        {
            return;
        }

        List<String> sorted = new ArrayList<>(selected);

        sorted.sort(String::compareTo);

        for (String bone : sorted)
        {
            if (bone == null || bone.isEmpty())
            {
                continue;
            }

            String param = ModifierKeyframePaths.phaseBindingBoneParam(bindingId, bone);

            if (param.isEmpty())
            {
                continue;
            }

            UITrackpad trackpad = new UITrackpad((v) ->
            {
                if (this.sink != null)
                {
                    this.sink.writeFloat(param, v.floatValue());
                }
            });

            trackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE_TOOLTIP, Direction.BOTTOM);
            this.row.wireSinkTrackpad(trackpad, param);
            trackpad.setValue(this.sink.readFloat(param, 0F));
            this.row.fields.add(UI.labelRow(
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_PHASE,
                    IKey.constant(bone)
                ),
                trackpad
            ));
        }
    }

    private void mountPoseMaskToggles()
    {
        Set<String> selected = this.binding.channels.get();
        LinkedHashSet<String> options = new LinkedHashSet<>(
            KeyframeFactories.POSE.listOverlayChannels(null)
        );

        for (String id : selected)
        {
            if (id != null && !id.isEmpty())
            {
                options.add(id);
            }
        }

        for (ModifierComponentMaskGroup group : ModifierComponentMaskLayout.fromOptions(options))
        {
            this.addPoseMaskGroupRow(group, selected);
        }
    }

    private void addPoseMaskGroupRow(ModifierComponentMaskGroup group, Set<String> selected)
    {
        if (group.componentIds.isEmpty())
        {
            return;
        }

        UIIcon icon = new UIIcon(this.iconForMaskGroup(group.groupId), null);

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.setEnabled(false);
        icon.disabledColor = Colors.WHITE;
        icon.hoverColor = Colors.WHITE;

        UILabel label = UI.label(this.labelForMaskGroup(group.groupId), UIConstants.CONTROL_HEIGHT)
            .labelAnchor(0F, 0.5F);

        label.minW(GROUP_LABEL_MIN);

        List<UIElement> cells = new ArrayList<>();

        cells.add(icon);
        cells.add(label);

        for (String componentId : group.componentIds)
        {
            ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);
            IKey axisLabel = known == null ? IKey.constant(componentId) : this.axisLabel(known.axis);
            int color = known == null ? Colors.WHITE : this.axisColor(known.axis);
            boolean on = selected.contains(componentId);
            String id = componentId;
            UIToggle toggle = new UIToggle(axisLabel, on, (b) -> this.writePoseMask(id, b.getValue()));

            toggle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_TOGGLE_TOOLTIP, Direction.BOTTOM);
            toggle.color(color, true);
            toggle.w(AXIS_TOGGLE_WIDTH);
            toggle.h(UIConstants.CONTROL_HEIGHT);
            cells.add(toggle);
        }

        UIElement rowEl = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, cells.toArray(new UIElement[0]));

        rowEl.row(2).preferred(1);
        this.row.fields.add(rowEl);
    }

    private Icon iconForMaskGroup(String groupId)
    {
        if (ModifierTransformComponent.GROUP_TRANSLATE.equals(groupId))
        {
            return Icons.ALL_DIRECTIONS;
        }

        if (ModifierTransformComponent.GROUP_ROTATE.equals(groupId))
        {
            return Icons.REFRESH;
        }

        if (ModifierTransformComponent.GROUP_SCALE.equals(groupId))
        {
            return Icons.SCALE;
        }

        if (ModifierTransformComponent.GROUP_PIVOT.equals(groupId))
        {
            return Icons.SPHERE;
        }

        return Icons.GEAR;
    }

    private IKey labelForMaskGroup(String groupId)
    {
        if (ModifierTransformComponent.GROUP_TRANSLATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_TRANSLATE;
        }

        if (ModifierTransformComponent.GROUP_ROTATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_ROTATE;
        }

        if (ModifierTransformComponent.GROUP_SCALE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_SCALE;
        }

        if (ModifierTransformComponent.GROUP_PIVOT.equals(groupId))
        {
            return UIKeys.TRANSFORMS_PIVOT;
        }

        return IKey.constant(groupId);
    }

    private IKey axisLabel(Axis axis)
    {
        switch (axis)
        {
            case X:
                return UIKeys.GENERAL_X;
            case Y:
                return UIKeys.GENERAL_Y;
            default:
                return UIKeys.GENERAL_Z;
        }
    }

    private int axisColor(Axis axis)
    {
        switch (axis)
        {
            case X:
                return Colors.RED;
            case Y:
                return Colors.GREEN;
            default:
                return Colors.BLUE;
        }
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
}
