package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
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
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compact Translate / Rotate / Scale / Pivot mask rows (icon + label + X/Y/Z
 * toggles), matching {@code UIPropTransform} density. Shown only when the type
 * exposes mask options.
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

        this.addMaskRow(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_TRANSLATE,
            ModifierTransformComponent.TRANSLATE_X,
            ModifierTransformComponent.TRANSLATE_Y,
            ModifierTransformComponent.TRANSLATE_Z,
            selected);
        this.addMaskRow(Icons.REFRESH, UIKeys.TRANSFORMS_ROTATE,
            ModifierTransformComponent.ROTATE_X,
            ModifierTransformComponent.ROTATE_Y,
            ModifierTransformComponent.ROTATE_Z,
            selected);
        this.addMaskRow(Icons.SCALE, UIKeys.TRANSFORMS_SCALE,
            ModifierTransformComponent.SCALE_X,
            ModifierTransformComponent.SCALE_Y,
            ModifierTransformComponent.SCALE_Z,
            selected);
        this.addMaskRow(Icons.SPHERE, UIKeys.TRANSFORMS_PIVOT,
            ModifierTransformComponent.PIVOT_X,
            ModifierTransformComponent.PIVOT_Y,
            ModifierTransformComponent.PIVOT_Z,
            selected);

        this.resize();
    }

    private void addMaskRow(
        Icon iconAsset,
        IKey groupLabel,
        ModifierTransformComponent x,
        ModifierTransformComponent y,
        ModifierTransformComponent z,
        Set<String> selected
    )
    {
        if (!this.options.contains(x.id) && !this.options.contains(y.id) && !this.options.contains(z.id))
        {
            return;
        }

        UIIcon icon = new UIIcon(iconAsset, null);

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.setEnabled(false);
        icon.disabledColor = Colors.WHITE;
        icon.hoverColor = Colors.WHITE;

        UILabel label = UI.label(groupLabel, UIConstants.CONTROL_HEIGHT).labelAnchor(0F, 0.5F);

        label.minW(GROUP_LABEL_MIN);

        UIToggle tx = this.axisToggle(x, selected, Colors.RED);
        UIToggle ty = this.axisToggle(y, selected, Colors.GREEN);
        UIToggle tz = this.axisToggle(z, selected, Colors.BLUE);

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, icon, label, tx, ty, tz);

        row.row(2).preferred(1);
        this.add(row);
    }

    private UIToggle axisToggle(ModifierTransformComponent component, Set<String> selected, int color)
    {
        boolean on = selected.contains(component.id);
        UIToggle toggle = new UIToggle(this.axisLabel(component), on, (b) -> this.write(component.id, b.getValue()));

        toggle.color(color, true);
        toggle.w(AXIS_TOGGLE_WIDTH);
        toggle.h(UIConstants.CONTROL_HEIGHT);

        return toggle;
    }

    private IKey axisLabel(ModifierTransformComponent component)
    {
        switch (component)
        {
            case TRANSLATE_X:
            case ROTATE_X:
            case SCALE_X:
            case PIVOT_X:
                return UIKeys.GENERAL_X;
            case TRANSLATE_Y:
            case ROTATE_Y:
            case SCALE_Y:
            case PIVOT_Y:
                return UIKeys.GENERAL_Y;
            default:
                return UIKeys.GENERAL_Z;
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
