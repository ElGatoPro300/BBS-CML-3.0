package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskGroup;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Data-driven component-mask chrome: one compact row per
 * {@link ModifierComponentMaskGroup} derived from the type's options list.
 */
public class UIModifierComponentMaskSection extends UIElement
{
    private static final int AXIS_TOGGLE_WIDTH = 30;
    private static final int GROUP_LABEL_MIN = 40;

    private Modifier modifier;
    private List<String> options = List.of();
    private List<String> defaults = List.of();

    public UIModifierComponentMaskSection()
    {
        this.column(2).vertical().stretch();
    }

    public void bind(Modifier modifier, List<String> options, List<String> defaults)
    {
        this.modifier = modifier;
        this.options = options == null ? List.of() : options;
        this.defaults = defaults == null ? List.of() : defaults;
        this.rebuild();
    }

    public void clearMask()
    {
        this.modifier = null;
        this.options = List.of();
        this.defaults = List.of();
        this.removeAll();
        this.resize();
    }

    private void rebuild()
    {
        this.removeAll();

        if (this.modifier == null || this.options.isEmpty())
        {
            this.resize();

            return;
        }

        Set<String> selected = this.modifier.componentMask.effectiveSelected(this.defaults);
        List<ModifierComponentMaskGroup> groups = ModifierComponentMaskLayout.fromOptions(this.options);

        for (ModifierComponentMaskGroup group : groups)
        {
            this.addMaskRow(group, selected);
        }

        this.resize();
    }

    private void addMaskRow(ModifierComponentMaskGroup group, Set<String> selected)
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
            cells.add(this.componentToggle(componentId, selected));
        }

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, cells.toArray(new UIElement[0]));

        row.row(2).preferred(1);
        this.add(row);
    }

    private UIToggle componentToggle(String componentId, Set<String> selected)
    {
        ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);
        IKey axisLabel = known == null ? IKey.constant(componentId) : this.axisLabel(known.axis);
        int color = known == null ? Colors.WHITE : this.axisColor(known.axis);
        boolean on = selected.contains(componentId);
        UIToggle toggle = new UIToggle(axisLabel, on, (b) -> this.write(componentId, b.getValue()));

        toggle.color(color, true);
        toggle.w(AXIS_TOGGLE_WIDTH);
        toggle.h(UIConstants.CONTROL_HEIGHT);

        return toggle;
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

        /* Unknown / future group ids are technical identifiers (data). */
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

        ModifierComponentMask mask = this.modifier.componentMask;

        /* Materialize defaults into storage the first time the user edits. */
        if (mask.selected.get().isEmpty() && !this.defaults.isEmpty())
        {
            mask.setSelected(new HashSet<>(this.defaults));
        }

        mask.setComponent(componentId, on);
    }
}
