package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;

import java.util.List;
import java.util.function.IntConsumer;

/** The choices of a side of something. */
final class ConstraintAxes
{
    private static final List<String> SIDES = List.of("+X", "+Y", "+Z", "-X", "-Y", "-Z");
    private static final List<String> LINES = List.of("X", "Y", "Z");

    private ConstraintAxes()
    {}

    static UICirculate create(IKey tip, IntConsumer chosen)
    {
        return create(SIDES, tip, chosen);
    }

    /** Without telling one end of the axis from the other. */
    static UICirculate createLines(IKey tip, IntConsumer chosen)
    {
        return create(LINES, tip, chosen);
    }

    private static UICirculate create(List<String> labels, IKey tip, IntConsumer chosen)
    {
        UICirculate axis = new UICirculate((b) -> chosen.accept(b.getValue()));

        labels.forEach((label) -> axis.addLabel(IKey.constant(label)));
        axis.tooltip(tip);

        return axis;
    }

    /** Two that cannot be on the same line: the second one goes to another side when it is. */
    static void keepApart(ValueFloat front, ValueFloat other)
    {
        ConstraintAxis side = ConstraintAxis.at(front.get());

        if (side.isAlong(ConstraintAxis.at(other.get())))
        {
            other.set((float) (side.isAlong(ConstraintAxis.Y) ? ConstraintAxis.Z : ConstraintAxis.Y).ordinal());
        }
    }
}
