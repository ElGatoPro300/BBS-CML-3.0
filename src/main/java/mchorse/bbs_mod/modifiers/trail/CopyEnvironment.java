package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.array.ArrayTransform;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.function.DoubleFunction;

/**
 * What the adapter that draws the copies hands to the generators when they build their level of the nesting:
 * the axes a Trail is spaced on, the size of the form and the offset objects of the Arrays. Any part may be
 * {@code null}: a Trail then spaces on plain time and an Array uses 1 block and no object. Zero-UI.
 *
 * @param axes     the axis of each Trail
 * @param formSize size of the form in blocks (X, Y, Z)
 * @param objects  the offset object of each Array
 * @param formPosition the world position of the form at a time, or {@code null}: with it a Trail spaced by distance follows the path of each
 *                 copy of an Array that comes after it (the form plus the place of the copy) instead of the path of the form alone
 */
public record CopyEnvironment(TrailAxisProvider axes, double[] formSize, ObjectOffsets objects, DoubleFunction<double[]> formPosition)
{
    /** Without the position of the form. */
    public CopyEnvironment(TrailAxisProvider axes, double[] formSize, ObjectOffsets objects)
    {
        this(axes, formSize, objects, null);
    }

    /** Only the axes of the Trails. */
    public static CopyEnvironment of(TrailAxisProvider axes)
    {
        return new CopyEnvironment(axes, null, null);
    }

    /** Gives the transform of the offset object of an Array relative to the form that carries it, at a time. */
    @FunctionalInterface
    public interface ObjectOffsets
    {
        /**
         * @param context the keys the options of the generator are read from, with the tick they are read at
         * @return the object over time, or {@code null} when the generator has none
         */
        DoubleFunction<ArrayTransform> of(Modifier generator, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);
    }
}
