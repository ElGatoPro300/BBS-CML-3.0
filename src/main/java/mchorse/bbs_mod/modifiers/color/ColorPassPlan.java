package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;

import java.util.ArrayList;
import java.util.List;

/**
 * What a form draws this frame for its colour modifiers: the effects in the order they run (tint, paint, grade; stack
 * order inside each kind), each with the masks that restrict it, then the glows and the luminous paints, which are
 * drawn as passes of their own. Immutable: soft and No-shading forms are drawn later, from queues, so the plan is a
 * snapshot taken when the form is submitted. Pure Java.
 */
public record ColorPassPlan(List<Step> steps)
{
    public static final ColorPassPlan EMPTY = new ColorPassPlan(List.of());

    /** The most effects of each group (the shader's, the glows, the luminous paints) a form runs. */
    public static final int MAX_STEPS = 4;

    /**
     * The order is the one of the master plan. Tint, paint and grade run in the shader before lighting; a glow and a
     * luminous paint are redraws of the form after it.
     */
    public enum Kind
    {
        TINT,
        PAINT,
        GRADE,
        GLOW,
        LUMINOUS;

        /** Whether the shader evaluates it before lighting. */
        public boolean inShader()
        {
            return this == TINT || this == PAINT || this == GRADE;
        }
    }

    public enum TintMode
    {
        MULTIPLY("multiply"),
        ADD("add"),
        REPLACE("replace");

        public final String id;

        TintMode(String id)
        {
            this.id = id;
        }

        /** @return the mode with that id, or {@link #MULTIPLY} when it is unknown */
        public static TintMode fromId(String id)
        {
            for (TintMode mode : values())
            {
                if (mode.id.equals(id))
                {
                    return mode;
                }
            }

            return MULTIPLY;
        }
    }

    /**
     * One effect. A tint, a paint, a glow and a luminous paint hold red, green and blue in {@code a} to {@code c} and
     * their strength or intensity in {@code d}; a glow also holds its radius in {@code e}. A grade holds brightness,
     * contrast, hue (degrees) and saturation.
     *
     * @param masks the masks that restrict it, in stack order; empty means the whole form
     */
    public record Step(Kind kind, float a, float b, float c, float d, float e, TintMode mode, List<ColorMaskLayer> masks)
    {
        public Step
        {
            masks = List.copyOf(masks);
        }

        public Step(Kind kind, float a, float b, float c, float d, TintMode mode, List<ColorMaskLayer> masks)
        {
            this(kind, a, b, c, d, 0F, mode, masks);
        }
    }

    public ColorPassPlan
    {
        steps = List.copyOf(steps);
    }

    public boolean isEmpty()
    {
        return this.steps.isEmpty();
    }

    /** The plan of the effects the shader runs before lighting. */
    public ColorPassPlan shaderSteps()
    {
        return this.only(true, null);
    }

    /** The steps of one kind that is not run by the shader, in order. */
    public List<Step> passes(Kind kind)
    {
        return this.only(false, kind).steps();
    }

    /** A plan with just one step, to draw it on its own. */
    public static ColorPassPlan of(Step step)
    {
        return new ColorPassPlan(List.of(step));
    }

    private ColorPassPlan only(boolean shader, Kind kind)
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (shader ? step.kind().inShader() : step.kind() == kind)
            {
                out.add(step);
            }
        }

        return out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }
}
