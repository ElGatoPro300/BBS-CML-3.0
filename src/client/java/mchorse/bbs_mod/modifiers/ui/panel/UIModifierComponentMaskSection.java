package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskGroup;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Data-driven component-mask chrome: one compact row per
 * {@link ModifierComponentMaskGroup}. Form editor writes the instance mask;
 * timeline sink writes {@code mask/<id>} float weights (toggle ON when
 * {@code w >= 0.5}).
 */
public class UIModifierComponentMaskSection extends UIElement
{
    private static final int AXIS_TOGGLE_WIDTH = 30;
    private static final int GROUP_LABEL_MIN = 40;
    private static final float TOGGLE_ON_THRESHOLD = 0.5F;

    private Modifier modifier;
    private List<String> options = List.of();
    private List<String> defaults = List.of();
    private ModifierAnimatableSink sink;
    private final Map<String, UIToggle> togglesByComponent = new HashMap<>();

    public UIModifierComponentMaskSection()
    {
        this.column(2).vertical().stretch();
    }

    public void bind(Modifier modifier, List<String> options, List<String> defaults)
    {
        this.bind(modifier, options, defaults, null);
    }

    public void bind(
        Modifier modifier,
        List<String> options,
        List<String> defaults,
        ModifierAnimatableSink sink
    )
    {
        List<String> nextOptions = options == null ? List.of() : options;
        List<String> nextDefaults = defaults == null ? List.of() : defaults;

        /* Same row set: only refresh toggle weights (avoids layout thrash on drag). */
        if (modifier == this.modifier
            && sink == this.sink
            && nextOptions.equals(this.options)
            && nextDefaults.equals(this.defaults)
            && !this.togglesByComponent.isEmpty())
        {
            this.refreshToggleStates();

            return;
        }

        this.modifier = modifier;
        this.options = nextOptions;
        this.defaults = nextDefaults;
        this.sink = sink;
        this.rebuild();
    }

    public void clearMask()
    {
        this.modifier = null;
        this.options = List.of();
        this.defaults = List.of();
        this.sink = null;
        this.togglesByComponent.clear();
        this.removeAll();
        this.resize();
    }

    /**
     * Updates toggle ON/OFF from current weights without rebuilding the row tree
     * (timeline playhead / selection sync).
     */
    public void refreshToggleStates()
    {
        if (this.modifier == null || this.togglesByComponent.isEmpty())
        {
            return;
        }

        for (Map.Entry<String, UIToggle> entry : this.togglesByComponent.entrySet())
        {
            boolean on = this.readWeight(entry.getKey()) >= TOGGLE_ON_THRESHOLD;
            UIToggle toggle = entry.getValue();

            if (toggle.getValue() != on)
            {
                toggle.setValue(on);
            }
        }
    }

    private void rebuild()
    {
        this.removeAll();
        this.togglesByComponent.clear();

        if (this.modifier == null || this.options.isEmpty())
        {
            this.resize();

            return;
        }

        List<ModifierComponentMaskGroup> groups = ModifierComponentMaskLayout.fromOptions(this.options);

        for (ModifierComponentMaskGroup group : groups)
        {
            this.addMaskRow(group);
        }

        this.resize();
    }

    private void addMaskRow(ModifierComponentMaskGroup group)
    {
        if (group.componentIds.isEmpty())
        {
            return;
        }

        UIIcon icon = new UIIcon(this.iconForGroup(group.groupId), null);

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.setEnabled(false);
        icon.disabledColor = Colors.WHITE;
        icon.hoverColor = Colors.WHITE;

        UILabel label = UI.label(this.labelForGroup(group.groupId), UIConstants.CONTROL_HEIGHT)
            .labelAnchor(0F, 0.5F);

        label.minW(GROUP_LABEL_MIN);

        List<UIElement> cells = new ArrayList<>();

        cells.add(icon);
        cells.add(label);

        for (String componentId : group.componentIds)
        {
            cells.add(this.componentToggle(componentId));
        }

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, cells.toArray(new UIElement[0]));

        row.row(2).preferred(1);
        this.add(row);
    }

    private UIToggle componentToggle(String componentId)
    {
        ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);
        IKey axisLabel = known == null ? IKey.constant(componentId) : this.axisLabel(known.axis);
        int color = known == null ? Colors.WHITE : this.axisColor(known.axis);
        boolean on = this.readWeight(componentId) >= TOGGLE_ON_THRESHOLD;
        UIToggle toggle = new UIToggle(axisLabel, on, (b) -> this.write(componentId, b.getValue()));

        toggle.color(color, true);
        toggle.w(AXIS_TOGGLE_WIDTH);
        toggle.h(UIConstants.CONTROL_HEIGHT);
        this.togglesByComponent.put(componentId, toggle);

        return toggle;
    }

    private float readWeight(String componentId)
    {
        float formDefault = this.formDefaultWeight(componentId);

        if (this.sink != null)
        {
            return this.sink.readFloat("mask/" + componentId, formDefault);
        }

        return formDefault;
    }

    private float formDefaultWeight(String componentId)
    {
        if (this.modifier == null)
        {
            return 0F;
        }

        Set<String> selected = this.modifier.componentMask.effectiveSelected(this.defaults);

        return selected.contains(componentId) ? 1F : 0F;
    }

    private Icon iconForGroup(String groupId)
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

    private IKey labelForGroup(String groupId)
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

    private void write(String componentId, boolean on)
    {
        if (this.modifier == null)
        {
            return;
        }

        if (this.sink != null)
        {
            this.sink.writeFloat("mask/" + componentId, on ? 1F : 0F);

            return;
        }

        ModifierComponentMask mask = this.modifier.componentMask;
        Set<String> stored = mask.selected.get();

        /* Legacy empty → materialize type defaults before first edit. Explicit
         * mute-all ({@link ModifierComponentMask#EXPLICIT_NONE}) stays muted. */
        if (stored.isEmpty() && !this.defaults.isEmpty())
        {
            mask.setSelected(new HashSet<>(this.defaults));
        }

        mask.setComponent(componentId, on);
    }
}
