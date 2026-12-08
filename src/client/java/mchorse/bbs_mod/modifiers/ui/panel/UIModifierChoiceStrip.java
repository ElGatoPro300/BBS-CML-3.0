package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcons;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The icon strip of a short choice of a modifier inspector (every option visible, one click to pick it), the way the
 * particle editor shows its modes. It replaces a {@code UICirculate} as it is: same {@code getValue} / {@code setValue}
 * and the same callback, so the panel keeps writing the choice as before (keyed through the sink or stored).
 * <p>
 * A strip shows the tooltip of the option under the mouse, not one of its own, so a description given with
 * {@link #tooltip(ITooltip)} is put under the name of every option.
 */
public class UIModifierChoiceStrip extends UIIcons
{
    private static final IKey OPTION_WITH_DESCRIPTION = IKey.constant("%s\n\n%s");

    private final List<Icon> icons = new ArrayList<>();
    private final List<IKey> labels = new ArrayList<>();
    private IKey description;

    public UIModifierChoiceStrip(Consumer<UIIcons> callback)
    {
        super(callback);
    }

    /** Adds an option: its icon and its name, in the order of the values. */
    public UIModifierChoiceStrip option(Icon icon, IKey label)
    {
        this.icons.add(icon);
        this.labels.add(label);
        this.rebuild();

        return this;
    }

    @Override
    public UIElement tooltip(ITooltip tooltip)
    {
        if (tooltip instanceof LabelTooltip label)
        {
            this.description = label.label;
            this.rebuild();

            return this;
        }

        return super.tooltip(tooltip);
    }

    private void rebuild()
    {
        this.items.clear();

        for (int i = 0; i < this.icons.size(); i++)
        {
            IKey label = this.labels.get(i);

            this.addItem(this.icons.get(i), this.description == null ? label : OPTION_WITH_DESCRIPTION.format(label, this.description));
        }
    }
}
