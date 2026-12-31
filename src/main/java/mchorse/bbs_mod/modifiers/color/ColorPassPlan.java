package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a form draws this frame for its colour modifiers: the effects in the order they run (the tints, paints and grades
 * in stack order), each with the masks that restrict it, then the glows and the luminous paints, which are
 * drawn as passes of their own. Immutable: soft and No-shading forms are drawn later, from queues, so the plan is a
 * snapshot taken when the form is submitted. Pure Java.
 */
public record ColorPassPlan(List<Step> steps)
{
    public static final ColorPassPlan EMPTY = new ColorPassPlan(List.of());

    /** The most effects of each group (the shader's, the glows, the luminous paints) a form runs. */
    public static final int MAX_STEPS = 4;

    /**
     * Tint, paint and grade run in the shader before lighting, in the order of the stack; a glow and a luminous paint are
     * redraws of the form after it, the glows first.
     */
    public enum Kind
    {
        TINT,
        PAINT,
        GRADE,
        GLOW,
        LUMINOUS,
        /** Not a redraw: it changes the opacity of the form or of some limbs before they are drawn. */
        ALPHA;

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
     * An alpha holds the opacity in {@code a}; its mode is multiply or replace (set). A glow also holds in {@code flatMix} how much of its color is drawn
     * flat (1) instead of multiplying the colors of the form (0), and its mode is replace when its halo is drawn instead of the form.
     *
     * @param masks the masks that restrict it, in stack order; empty means everything it reaches
     * @param limbs the limbs it reaches ({@code limb/<bone>}); empty means the whole form
     * @param reach the render layers the modifier of the step is included in and excludes
     * @param maskReaches the render layers each mask is included in and excludes, one per mask in the same order (empty: every
     *                    mask has the default). A mask that does not reach an element does not restrict the step there
     */
    public record Step(Kind kind, float a, float b, float c, float d, float e, TintMode mode, List<ColorMaskLayer> masks, List<String> limbs, float flatMix, RenderLayerReach reach, List<RenderLayerReach> maskReaches)
    {
        public Step
        {
            masks = List.copyOf(masks);
            limbs = List.copyOf(limbs);
            flatMix = Float.isFinite(flatMix) ? Math.max(0F, Math.min(1F, flatMix)) : 0F;
            reach = reach == null ? RenderLayerReach.DEFAULT : reach;
            maskReaches = maskReaches == null ? List.of() : List.copyOf(maskReaches);

            if (!maskReaches.isEmpty() && maskReaches.size() != masks.size())
            {
                throw new IllegalArgumentException("a step has " + masks.size() + " masks and " + maskReaches.size() + " mask reaches");
            }
        }

        /** A step with the default render layers: the ones the effects of the outline glow and the like make for themselves. */
        public Step(Kind kind, float a, float b, float c, float d, float e, TintMode mode, List<ColorMaskLayer> masks, List<String> limbs, float flatMix)
        {
            this(kind, a, b, c, d, e, mode, masks, limbs, flatMix, RenderLayerReach.DEFAULT, List.of());
        }

        public Step(Kind kind, float a, float b, float c, float d, float e, TintMode mode, List<ColorMaskLayer> masks, List<String> limbs)
        {
            this(kind, a, b, c, d, e, mode, masks, limbs, 0F);
        }

        public Step(Kind kind, float a, float b, float c, float d, float e, TintMode mode, List<ColorMaskLayer> masks)
        {
            this(kind, a, b, c, d, e, mode, masks, List.of());
        }

        public Step(Kind kind, float a, float b, float c, float d, TintMode mode, List<ColorMaskLayer> masks)
        {
            this(kind, a, b, c, d, 0F, mode, masks, List.of());
        }

        /** Whether it is a glow that is only its halo: neither what it reaches nor the redraw over it is drawn. */
        public boolean isHaloOnly()
        {
            return this.kind == Kind.GLOW && this.mode == TintMode.REPLACE;
        }

        /** Whether it applies to the limb ({@code null}: asking about the part of the form no limb effect reaches). */
        public boolean reaches(String limb)
        {
            return this.limbs.isEmpty() || (limb != null && this.limbs.contains(limb));
        }

        /** The step as it is drawn on a limb: the masks that name other limbs weigh nothing there. */
        public Step on(String limb)
        {
            boolean restricted = false;

            for (ColorMaskLayer mask : this.masks)
            {
                restricted |= !mask.reaches(limb);
            }

            if (!restricted)
            {
                return this;
            }

            List<ColorMaskLayer> layers = new ArrayList<>();

            for (ColorMaskLayer mask : this.masks)
            {
                layers.add(mask.reaches(limb) ? mask : mask.silenced());
            }

            return new Step(this.kind, this.a, this.b, this.c, this.d, this.e, this.mode, layers, this.limbs, this.flatMix, this.reach, this.maskReaches);
        }

        /**
         * @param element the render layers an element belongs to
         * @return this step when it and every mask reach the element, {@code null} when the step does not reach it, and
         *         otherwise the step without the masks that do not reach it (a mask that does not reach an element does not
         *         restrict the effect there: it is drawn in full)
         */
        public Step forElement(RenderLayerSet element)
        {
            if (!this.reach.reaches(element))
            {
                return null;
            }

            if (this.maskReaches.isEmpty())
            {
                return this;
            }

            List<ColorMaskLayer> layers = new ArrayList<>();
            List<RenderLayerReach> reaches = new ArrayList<>();

            for (int i = 0; i < this.masks.size(); i++)
            {
                if (this.maskReaches.get(i).reaches(element))
                {
                    layers.add(this.masks.get(i));
                    reaches.add(this.maskReaches.get(i));
                }
            }

            if (layers.size() == this.masks.size())
            {
                return this;
            }

            return new Step(this.kind, this.a, this.b, this.c, this.d, this.e, this.mode, layers, this.limbs, this.flatMix, this.reach, reaches);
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

    /** @return whether a halo is drawn instead of the whole form; one that reaches some limbs only takes the place of them */
    public boolean isHaloOnly()
    {
        for (Step step : this.steps)
        {
            if (step.isHaloOnly() && step.limbs().isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    /** @return the plan with only its luminous paints, which a shader pack draws after the frame is composed */
    public ColorPassPlan luminousOnly()
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.kind() == Kind.LUMINOUS)
            {
                out.add(step);
            }
        }

        return out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** @return the plan without its luminous paints */
    public ColorPassPlan withoutLuminous()
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.kind() != Kind.LUMINOUS)
            {
                out.add(step);
            }
        }

        return out.size() == this.steps.size() ? this : out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** @return the plan with only its glows */
    public ColorPassPlan glowOnly()
    {
        List<Step> out = new ArrayList<>();
        /* The other glows shine on the form, which is not drawn */
        boolean haloOnly = this.isHaloOnly();

        for (Step step : this.steps)
        {
            if (step.kind() == Kind.GLOW && (!haloOnly || step.isHaloOnly()))
            {
                out.add(step);
            }
        }

        return out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** @return the plan with only the passes that are drawn over the form (its glows and its luminous paints), none of the effects the shader runs */
    public ColorPassPlan addedOnly()
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.kind() == Kind.GLOW || step.kind() == Kind.LUMINOUS)
            {
                out.add(step);
            }
        }

        return out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** @return the plan without its glows */
    public ColorPassPlan withoutGlow()
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.kind() != Kind.GLOW)
            {
                out.add(step);
            }
        }

        return out.size() == this.steps.size() ? this : out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** The plan of the effects the shader runs before lighting. */
    public ColorPassPlan shaderSteps()
    {
        return this.only(true, null);
    }

    /**
     * The plan without the effects whose masks cannot reach the form, so they cost no pass at all. The bounds are the
     * rest pose of the form and a limb can swing out of them, so the region is grown by half of its largest side.
     */
    public ColorPassPlan visibleIn(ColorBounds bounds)
    {
        if (bounds == null)
        {
            return this;
        }

        double margin = Math.max(bounds.sizeX(), Math.max(bounds.sizeY(), bounds.sizeZ())) / 2D;
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.masks().isEmpty() || ColorMaskComposer.canShow(step.masks(), bounds, bounds, margin))
            {
                out.add(step);
            }
        }

        return out.size() == this.steps.size() ? this : out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** The steps of one kind that is not run by the shader, in order. */
    public List<Step> passes(Kind kind)
    {
        return this.only(false, kind).steps();
    }

    /** The limbs that some effect to draw (not an alpha) reaches on its own; the rest of the form takes {@link #forLimb(String) forLimb(null)}. */
    public Set<String> colorLimbs()
    {
        Set<String> limbs = new LinkedHashSet<>();

        for (Step step : this.steps)
        {
            if (step.kind() != Kind.ALPHA)
            {
                limbs.addAll(step.limbs());

                /* A mask that names limbs makes them a part of their own, even for an effect of the whole form */
                for (ColorMaskLayer mask : step.masks())
                {
                    limbs.addAll(mask.limbs());
                }
            }
        }

        return limbs;
    }

    /**
     * @param element the render layers an element belongs to (the base form, a shell, ...)
     * @return this plan when every step reaches the element with all its masks, otherwise the plan of the steps that do, in the
     *         same order ({@link #EMPTY} when none does); see {@link Step#forElement}
     */
    public ColorPassPlan forElement(RenderLayerSet element)
    {
        List<Step> out = new ArrayList<>();
        boolean same = true;

        for (Step step : this.steps)
        {
            Step reached = step.forElement(element);

            same &= reached == step;

            if (reached != null)
            {
                out.add(reached);
            }
        }

        return same ? this : out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** What is drawn on one limb: the effects to draw (not the alphas) that reach it, in order. */
    public ColorPassPlan forLimb(String limb)
    {
        List<Step> out = new ArrayList<>();

        for (Step step : this.steps)
        {
            if (step.kind() != Kind.ALPHA && step.reaches(limb))
            {
                out.add(step.on(limb));
            }
        }

        return out.isEmpty() ? EMPTY : new ColorPassPlan(out);
    }

    /** The opacity of the form after the alphas that reach the whole form, in order. */
    public float alphaOfForm(float alpha)
    {
        return this.alphaOf(alpha, null, true);
    }

    /** The opacity of a limb after the alphas that name it, in order (the ones of the whole form are not applied again). */
    public float alphaOfLimb(String limb, float alpha)
    {
        return this.alphaOf(alpha, limb, false);
    }

    /** @return the limbs ({@code limb/<bone>}) that some alpha names, whose opacity is their own */
    public Set<String> alphaLimbs()
    {
        Set<String> limbs = new LinkedHashSet<>();

        for (Step step : this.steps)
        {
            if (step.kind() == Kind.ALPHA)
            {
                limbs.addAll(step.limbs());
            }
        }

        return limbs;
    }

    /** Whether some alpha reaches a limb on its own. */
    public boolean hasLimbAlpha()
    {
        for (Step step : this.steps)
        {
            if (step.kind() == Kind.ALPHA && !step.limbs().isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    private float alphaOf(float alpha, String limb, boolean whole)
    {
        float result = alpha;
        boolean applied = false;

        for (Step step : this.steps)
        {
            if (step.kind() != Kind.ALPHA || step.limbs().isEmpty() != whole || (!whole && !step.limbs().contains(limb)))
            {
                continue;
            }

            /* The second value of an alpha that sets the opacity is how much stays of the one there was */
            result = step.mode() == TintMode.REPLACE ? step.a() + (result - step.a()) * step.b() : result * step.a();
            applied = true;
        }

        return applied ? Math.max(0F, Math.min(1F, result)) : alpha;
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
