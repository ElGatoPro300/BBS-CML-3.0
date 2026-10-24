package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;

import java.util.List;

/**
 * What a form draws this frame for its colour modifiers: the effects in the order they run (tints, then grades; stack
 * order inside each kind), each with the masks that restrict it. Immutable: soft and No-shading forms are drawn later,
 * from queues, so the plan is a snapshot taken when the form is submitted. Pure Java.
 */
public record ColorPassPlan(List<Step> steps)
{
    public static final ColorPassPlan EMPTY = new ColorPassPlan(List.of());

    /** The most effects a form runs; the shader evaluates a bounded array. */
    public static final int MAX_STEPS = 4;

    public enum Kind
    {
        TINT,
        GRADE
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
     * One effect. A tint holds red, green, blue and strength in {@code a} to {@code d}; a grade holds brightness,
     * contrast, hue (degrees) and saturation.
     *
     * @param masks the masks that restrict it, in stack order; empty means the whole form
     */
    public record Step(Kind kind, float a, float b, float c, float d, TintMode mode, List<ColorMaskLayer> masks)
    {
        public Step
        {
            masks = List.copyOf(masks);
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
}
