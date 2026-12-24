package mchorse.bbs_mod.modifiers.types.outlinepercube;

import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * What an outline goes around, in the inspector of the Outline (Geometry) and of the Visual outline: a choice of around the form, a value in between
 * or around every cube, and the opacity of the inner lines of the value in between. It is one keyed number (see {@link OutlinePerCube}), written
 * through the sink of the timeline or stored in the form editor. The panel lays its two rows out among its own.
 */
public final class UIOutlinePerCube
{
    /** The choices of the strip, in order. */
    private static final int FORM = 0;
    private static final int MIX = 1;
    private static final int CUBES = 2;

    public final UIModifierChoiceStrip strip;
    public final UITrackpad opacity;
    public final UIElement stripRow;
    public final UIElement opacityRow;

    private final UnaryOperator<Float> read;
    private final Supplier<ModifierAnimatableSink> sink;
    private final Runnable refresh;

    private ValueFloat value;
    private boolean mixed;
    private boolean lines;

    /**
     * @param trackpad a trackpad of the keyed parameter {@link OutlinePerCube#PARAM}: it writes through the sink, or gives the value to the consumer in the form editor
     * @param read     the value of the parameter at the playhead, or the stored one it is given in the form editor
     * @param sink     the sink of the timeline, {@code null} in the form editor
     * @param refresh  lays the rows of the panel out again, after a choice
     */
    public UIOutlinePerCube(Function<Consumer<Float>, UITrackpad> trackpad, UnaryOperator<Float> read, Supplier<ModifierAnimatableSink> sink, Runnable refresh)
    {
        this.read = read;
        this.sink = sink;
        this.refresh = refresh;

        this.strip = new UIModifierChoiceStrip((b) -> this.choose(b.getValue()));
        this.strip.option(Icons.OUTLINE, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("form"));
        this.strip.option(Icons.FADING, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("mix"));
        this.strip.option(Icons.LIMB, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_VALUE.get("cubes"));
        this.strip.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("per_cube"));

        /* The row stays while it is dragged to an end: the strip shows the choice it got to */
        this.opacity = trackpad.apply((v) ->
        {
            if (this.value != null)
            {
                this.value.set(v);
                this.strip.setValue(choiceOf(v));
            }
        });
        this.opacity.limit(OutlinePerCube.AROUND_FORM, OutlinePerCube.AROUND_CUBES);
        this.opacity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_DESCRIPTION);

        this.stripRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE, this.strip);
        this.opacityRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_INNER_OPACITY, this.opacity);
    }

    private static int choiceOf(float value)
    {
        return OutlinePerCube.isMixed(value) ? MIX : OutlinePerCube.snap(value) == OutlinePerCube.AROUND_FORM ? FORM : CUBES;
    }

    /** @param value the stored value of the modifier that is shown, or {@code null} */
    public void bind(ValueFloat value)
    {
        this.value = value;
    }

    /** Shows the value. The panel lays its rows out after this (see {@link #shows} and {@link #dim}). */
    public void fill()
    {
        if (this.value == null)
        {
            return;
        }

        float current = this.read.apply(this.value.get());

        this.mixed = OutlinePerCube.isMixed(current);
        this.lines = OutlinePerCube.snap(current) > OutlinePerCube.AROUND_FORM;
        this.strip.setValue(choiceOf(current));
        this.opacity.setValue(current);
    }

    /** @return whether the value that is shown has lines between the cubes: it is not the one that goes only around the form */
    public boolean hasLines()
    {
        return this.lines;
    }

    /** @return whether a row of the panel is laid out: all but the opacity, which the form editor leaves out at the two ends */
    public boolean shows(UIElement row)
    {
        return row != this.opacityRow || this.mixed || this.sink.get() != null;
    }

    /** In a film the opacity keeps its row at the two ends, dimmed. */
    public void dim(ModifierModeRows rows)
    {
        rows.dim(!this.mixed, this.opacityRow);
    }

    private void choose(int choice)
    {
        if (this.value == null)
        {
            return;
        }

        float next = choice == FORM ? OutlinePerCube.AROUND_FORM : OutlinePerCube.AROUND_CUBES;

        if (choice == MIX)
        {
            float current = this.read.apply(this.value.get());

            /* A value that is in between already is kept */
            next = OutlinePerCube.isMixed(current) ? current : OutlinePerCube.DEFAULT_MIX;
        }

        ModifierAnimatableSink target = this.sink.get();

        if (target != null)
        {
            target.writeFloat(OutlinePerCube.PARAM, next);
        }
        else
        {
            this.value.set(next);
        }

        this.fill();
        this.refresh.run();
    }
}
