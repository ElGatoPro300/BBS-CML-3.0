package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;

import java.util.List;

/**
 * What a plan becomes for a program that cannot take its effects: changes of the whole texture before the draw. They have no masks and no tint, so
 * only the first grade and the first paint that no mask restricts are run. Pure Java.
 */
public final class ColorTexturePasses
{
    private ColorTexturePasses()
    {}

    /**
     * @return the passes in the order they run, none when there is nothing to change. One pass paints and then grades, so a paint above a grade is
     *         one pass and a grade above a paint is two
     */
    public static List<ColorEffects> of(ColorPassPlan plan)
    {
        ColorPassPlan.Step grade = null;
        ColorPassPlan.Step paint = null;
        boolean gradeFirst = false;

        for (ColorPassPlan.Step step : plan.steps())
        {
            if (!step.masks().isEmpty())
            {
                continue;
            }

            if (step.kind() == ColorPassPlan.Kind.GRADE && grade == null)
            {
                grade = step;
                gradeFirst = paint == null;
            }
            else if (step.kind() == ColorPassPlan.Kind.PAINT && paint == null)
            {
                paint = step;
            }
        }

        if (grade == null && paint == null)
        {
            return List.of();
        }

        if (gradeFirst && paint != null)
        {
            return List.of(pass(grade, null), pass(null, paint));
        }

        return List.of(pass(grade, paint));
    }

    private static ColorEffects pass(ColorPassPlan.Step grade, ColorPassPlan.Step paint)
    {
        ColorEffects none = ColorEffects.DEFAULT;
        SurfaceColor surface = paint == null ? none.paint() : new SurfaceColor(paint.a(), paint.b(), paint.c(), paint.d(), SpatialColorMask.DISABLED);

        return grade == null
            ? new ColorEffects(none.brightness(), none.contrast(), none.hue(), none.saturation(), none.mask(), surface, none.glow())
            : new ColorEffects(grade.a(), grade.b(), grade.c(), grade.d(), none.mask(), surface, none.glow());
    }
}
