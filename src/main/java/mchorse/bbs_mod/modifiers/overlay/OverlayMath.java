package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;

/**
 * What an overlay does to a transform, in one place: the overlay tracks of a form and the Transform Overlay modifier both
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
     * Adds the values of an Transform Overlay to the target, as much as the weight says (0 changes nothing, 1 adds all of it).
     *
     * @param channels the values in the order of {@link OverlayTransformChannels#ALL}, rotations in degrees
     */
    public static void add(Transform target, float[] channels, float weight)
    {
        add(target, delta(channels, weight));
    }

    /** Adds the pose of an overlay to the target, bone by bone: what a pose overlay track of a replay does. */
    public static void addPose(Pose target, Pose overlay)
    {
        for (Map.Entry<String, PoseTransform> entry : overlay.transforms.entrySet())
        {
            addBone(target.get(entry.getKey()), entry.getValue(), 1F);
        }
    }

    /**
     * Adds the overlay of one bone to the target, as much as the weight says (0 changes nothing, 1 adds all of it). The rules
     * are the ones of the overlays of 2.2: the texture of the overlay replaces when it has one; with a {@code fix} the bone moves
     * towards the values of the overlay by that weight, without it the translation adds, the scale adds what is above or below
     * 1 and the rotation adds; and the colour multiplies, the lighting adds and the flags join (with a fix the colour and the
     * lighting move towards the overlay's too).
     */
    public static void addBone(PoseTransform target, PoseTransform overlay, float weight)
    {
        PoseTransform value = weight >= 1F ? overlay : weighted(overlay, weight);

        if (value.texture != null)
        {
            target.copyTexture(value);
        }

        if (value.fix != 0)
        {
            target.translate.lerp(value.translate, value.fix);
            target.scale.lerp(value.scale, value.fix);
            target.lerpRotation(value, value.fix);
            target.pivot.lerp(value.pivot, value.fix);
            target.bend.lerp(value.bend, value.fix);
        }
        else
        {
            target.translate.add(value.translate);
            target.scale.add(value.scale).sub(1F, 1F, 1F);
            target.addRotation(value);
            target.pivot.add(value.pivot);
            target.bend.add(value.bend);
        }

        addAppearance(target, value);
    }

    /** The overlay of a bone at a weight: every value halfway to its neutral one, and what cannot be halfway (a texture, a flag) from half on. */
    public static PoseTransform weighted(PoseTransform overlay, float weight)
    {
        PoseTransform out = new PoseTransform();
        Transform rotation = new Transform();

        rotation.lerpRotation(overlay, weight);
        out.translate.set(overlay.translate).mul(weight);
        out.scale.set(1F + (overlay.scale.x - 1F) * weight, 1F + (overlay.scale.y - 1F) * weight, 1F + (overlay.scale.z - 1F) * weight);
        out.pivot.set(overlay.pivot).mul(weight);
        out.bend.set(overlay.bend).mul(weight);
        out.rotate.set(rotation.rotate);
        out.rotate2.set(rotation.rotate2);
        out.quat.set(rotation.quat);
        out.rotationMode = rotation.rotationMode;
        out.fix = overlay.fix * weight;
        out.color.r = 1F + (overlay.color.r - 1F) * weight;
        out.color.g = 1F + (overlay.color.g - 1F) * weight;
        out.color.b = 1F + (overlay.color.b - 1F) * weight;
        out.color.a = 1F + (overlay.color.a - 1F) * weight;
        out.lighting = overlay.lighting * weight;

        if (weight >= 0.5F)
        {
            out.copyTexture(overlay);
            out.noshadingOpacity = overlay.noshadingOpacity;
            out.armorOpacity = overlay.armorOpacity;
        }

        return out;
    }

    private static void addAppearance(PoseTransform target, PoseTransform value)
    {
        if (value.fix != 0)
        {
            target.color.r = Lerps.lerp(target.color.r, value.color.r, value.fix);
            target.color.g = Lerps.lerp(target.color.g, value.color.g, value.fix);
            target.color.b = Lerps.lerp(target.color.b, value.color.b, value.fix);
            target.color.a = Lerps.lerp(target.color.a, value.color.a, value.fix);
            target.lighting = Lerps.lerp(target.lighting, value.lighting, value.fix);
            target.noshadingOpacity = value.fix >= 0.5F ? value.noshadingOpacity : target.noshadingOpacity;
            target.armorOpacity = value.fix >= 0.5F ? value.armorOpacity : target.armorOpacity;
        }
        else
        {
            target.color.mul(value.color);
            target.lighting += value.lighting;
            target.noshadingOpacity |= value.noshadingOpacity;
            target.armorOpacity |= value.armorOpacity;
        }
    }

    /** The overlay that stands for the values of an Transform Overlay at a weight. */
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
