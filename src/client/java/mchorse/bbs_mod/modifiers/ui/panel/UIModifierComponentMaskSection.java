package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Short-label X/Y/Z rows for transform component groups (Translate / Rotate /
 * Scale / Pivot). Shown only when the type exposes mask options.
 */
public class UIModifierComponentMaskSection extends UIElement
{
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

        this.addGroup(UIKeys.TRANSFORMS_TRANSLATE,
            ModifierTransformComponent.TRANSLATE_X,
            ModifierTransformComponent.TRANSLATE_Y,
            ModifierTransformComponent.TRANSLATE_Z,
            selected);
        this.addGroup(UIKeys.TRANSFORMS_ROTATE,
            ModifierTransformComponent.ROTATE_X,
            ModifierTransformComponent.ROTATE_Y,
            ModifierTransformComponent.ROTATE_Z,
            selected);
        this.addGroup(UIKeys.TRANSFORMS_SCALE,
            ModifierTransformComponent.SCALE_X,
            ModifierTransformComponent.SCALE_Y,
            ModifierTransformComponent.SCALE_Z,
            selected);
        this.addGroup(UIKeys.TRANSFORMS_PIVOT,
            ModifierTransformComponent.PIVOT_X,
            ModifierTransformComponent.PIVOT_Y,
            ModifierTransformComponent.PIVOT_Z,
            selected);

        this.resize();
    }

    private void addGroup(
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

        UIToggle tx = this.axisToggle(x, selected, Colors.RED);
        UIToggle ty = this.axisToggle(y, selected, Colors.GREEN);
        UIToggle tz = this.axisToggle(z, selected, Colors.BLUE);

        this.add(UI.labelRow(groupLabel, UI.row(4, tx, ty, tz)));
    }

    private UIToggle axisToggle(ModifierTransformComponent component, Set<String> selected, int color)
    {
        boolean on = selected.contains(component.id);
        UIToggle toggle = new UIToggle(this.axisLabel(component), on, (b) -> this.write(component.id, b.getValue()));

        toggle.color(color, true);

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
