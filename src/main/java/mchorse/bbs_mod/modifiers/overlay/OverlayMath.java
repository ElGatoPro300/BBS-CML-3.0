package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;

/**
 * What an overlay does to a transform, in one place: the overlay tracks of a form and the Overlay Transform modifier both
 * add with it, so a track and a modifier with the same values give the same result. Translation and pivot add, the scale
 * adds what is above or below 1 (an overlay at 1 changes nothing) and the rotations add. Domain-pure.
 */
public final class OverlayMath
{
    private OverlayMath()
    {
    }

    /** Adds the overlay to the target. */
    public static void add(Transform target, Transform overlay)
    {
        target.translate.add(overlay.translate);
        target.scale.add(overlay.scale).sub(1F, 1F, 1F);
        target.addRotation(overlay);
        target.pivot.add(overlay.pivot);
    }

    /**
     * Adds the values of an Overlay Transform to the target, as much as the weight says (0 changes nothing, 1 adds all of it).
     *
     * @param channels the values in the order of {@link OverlayTransformChannels#ALL}, rotations in degrees
     */
    public static void add(Transform target, float[] channels, float weight)
    {
        add(target, delta(channels, weight));
    }

    /** The overlay that stands for the values of an Overlay Transform at a weight. */
    public static Transform delta(float[] channels, float weight)
    {
        Transform delta = new Transform();
        int t = OverlayTransformChannels.TRANSLATE_AT;
        int r = OverlayTransformChannels.ROTATE_AT;
        int q = OverlayTransformChannels.ROTATE2_AT;
        int s = OverlayTransformChannels.SCALE_AT;
        int p = OverlayTransformChannels.PIVOT_AT;

        delta.translate.set(channels[t] * weight, channels[t + 1] * weight, channels[t + 2] * weight);
        delta.rotate.set(MathUtils.toRad(channels[r]) * weight, MathUtils.toRad(channels[r + 1]) * weight, MathUtils.toRad(channels[r + 2]) * weight);
        delta.rotate2.set(MathUtils.toRad(channels[q]) * weight, MathUtils.toRad(channels[q + 1]) * weight, MathUtils.toRad(channels[q + 2]) * weight);
        delta.scale.set(1F + (channels[s] - 1F) * weight, 1F + (channels[s + 1] - 1F) * weight, 1F + (channels[s + 2] - 1F) * weight);
        delta.pivot.set(channels[p] * weight, channels[p + 1] * weight, channels[p + 2] * weight);

        return delta;
    }
}
