package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.types.AutoInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Value of one component of a track of transforms or poses, which goes between the keyframes that hold it with the curve or
 * the interpolation it has of its own, when it has one. A bone of a pose is told by its name; a track of one transform uses
 * {@link #NO_BONE}.
 */
public final class TransformChannelSampler
{
    public static final String NO_BONE = "";

    private static final PoseTransform EMPTY = new PoseTransform();

    /** The transform of the keyframe, only to be read: a bone the pose does not have is an empty one. */
    public static Transform transformOf(Keyframe<?> frame, String bone)
    {
        return transformOf(frame.getValue(), bone);
    }

    public static Transform transformOf(Object value, String bone)
    {
        if (value instanceof Pose pose)
        {
            PoseTransform transform = pose.transforms.get(bone);

            return transform == null ? EMPTY : transform;
        }

        return (Transform) value;
    }

    public static boolean isTransform(Keyframe<?> frame)
    {
        return frame.getValue() instanceof Pose || frame.getValue() instanceof Transform;
    }

    /** Whether the component of the bone has a key at this keyframe. */
    public static boolean holds(Keyframe<?> frame, String bone, TransformCurveComponent component)
    {
        return frame.keys.has(bone, component) && component.supports(transformOf(frame, bone));
    }

    /** Every bone some keyframe of the channel has a value for. */
    public static Set<String> bones(KeyframeChannel<?> channel)
    {
        Set<String> bones = new HashSet<>();

        for (Keyframe<?> frame : channel.getKeyframes())
        {
            if (frame.getValue() instanceof Pose pose) bones.addAll(pose.transforms.keySet());
            else bones.add(NO_BONE);
        }

        return bones;
    }

    /** The interpolation the component leaves the keyframe with. */
    public static Interpolation interpolation(Keyframe<?> frame, String bone, TransformCurveComponent component)
    {
        KeyframeTimingCurve curve = frame.curves.find(bone, component);

        return curve != null && curve.override.get() ? curve.interp : frame.getInterpolation();
    }

    /** The number at the tick, or NaN when no keyframe holds it. */
    public static float sample(KeyframeChannel<?> channel, String bone, TransformCurveComponent component, float tick)
    {
        Span span = Span.find(channel.getKeyframes(), bone, component, tick);

        return span == null ? Float.NaN : span.number(bone, component, tick);
    }

    /** Puts in the value the components that do not go as the whole keyframes of the segment do. */
    public static void resolve(KeyframeSegment<?> segment, Object value)
    {
        boolean partial = !segment.a.keys.isAll() || !segment.b.keys.isAll() || !segment.preA.keys.isAll() || !segment.postB.keys.isAll();
        boolean curves = !segment.isSame() && !segment.a.curves.isEmpty();

        if (!partial && !curves)
        {
            return;
        }

        if (value instanceof Pose pose)
        {
            Set<String> bones = partial ? bones((KeyframeChannel<?>) segment.a.getParent()) : new HashSet<>(pose.transforms.keySet());

            for (String bone : bones)
            {
                resolve(segment, bone, pose.get(bone), partial, curves);
            }
        }
        else
        {
            resolve(segment, NO_BONE, (Transform) value, partial, curves);
        }
    }

    private static void resolve(KeyframeSegment<?> segment, String bone, Transform result, boolean partial, boolean curves)
    {
        List<? extends Keyframe<?>> keyframes = ((KeyframeChannel<?>) segment.a.getParent()).getKeyframes();
        Transform a = transformOf(segment.a, bone);
        Transform b = transformOf(segment.b, bone);
        String prefix = curves ? KeyframeCurves.prefix(bone) : null;
        float tick = segment.a.getTick() + segment.offset;

        for (TransformCurveComponent component : TransformCurveComponent.ALL)
        {
            if (!component.supports(a) || !component.supports(b))
            {
                continue;
            }

            boolean masked = partial && !(segment.a.keys.has(bone, component) && segment.b.keys.has(bone, component)
                && segment.preA.keys.has(bone, component) && segment.postB.keys.has(bone, component));

            if (!masked)
            {
                KeyframeTimingCurve curve = curves ? segment.a.curves.findEncoded(prefix, component) : null;

                if (curve == null || !curve.enabled.get() && !curve.override.get())
                {
                    continue;
                }
            }

            Span span = masked ? Span.find(keyframes, bone, component, tick) : new Span(segment.preA, segment.a, segment.b, segment.postB);

            if (span == null)
            {
                continue;
            }

            if (component.isNumber()) component.set(result, span.number(bone, component, tick));
            else span.blend(bone, component, tick, result);
        }
    }

    private TransformChannelSampler()
    {}

    /** The keyframes that hold a component around a tick. Both ends are the same keyframe before the first and after the last. */
    private record Span(Keyframe<?> preA, Keyframe<?> a, Keyframe<?> b, Keyframe<?> postB)
    {
        private static Span find(List<? extends Keyframe<?>> keyframes, String bone, TransformCurveComponent component, float tick)
        {
            int index = indexAt(keyframes, tick);
            int a = next(keyframes, index, -1, bone, component);
            int b = next(keyframes, index + 1, 1, bone, component);

            if (a < 0 && b < 0) return null;
            if (a < 0) a = b;
            if (b < 0) b = a;

            Keyframe<?> frameA = keyframes.get(a);
            Keyframe<?> frameB = keyframes.get(b);

            if (a == b)
            {
                return new Span(frameA, frameA, frameA, frameA);
            }

            int preA = next(keyframes, a - 1, -1, bone, component);
            int postB = next(keyframes, b + 1, 1, bone, component);

            return new Span(preA < 0 ? frameA : keyframes.get(preA), frameA, frameB, postB < 0 ? frameB : keyframes.get(postB));
        }

        /** The last keyframe at or before the tick, or -1. */
        private static int indexAt(List<? extends Keyframe<?>> keyframes, float tick)
        {
            int low = 0;
            int high = keyframes.size() - 1;

            while (low <= high)
            {
                int middle = (low + high) >>> 1;

                if (keyframes.get(middle).getTick() <= tick) low = middle + 1;
                else high = middle - 1;
            }

            return high;
        }

        private static int next(List<? extends Keyframe<?>> keyframes, int index, int step, String bone, TransformCurveComponent component)
        {
            for (int i = index; i >= 0 && i < keyframes.size(); i += step)
            {
                if (holds(keyframes.get(i), bone, component))
                {
                    return i;
                }
            }

            return -1;
        }

        private float progress(float tick)
        {
            float duration = this.a.getDuration() > 0F ? this.a.getDuration() : this.b.getTick() - this.a.getTick();

            return duration == 0F ? 0F : MathUtils.clamp((tick - this.a.getTick()) / duration, 0F, 1F);
        }

        private IInterp interp(KeyframeTimingCurve curve)
        {
            Interpolation interpolation = curve != null && curve.override.get() ? curve.interp : this.a.getInterpolation();

            return interpolation.getInterp() instanceof AutoInterp auto
                ? auto.at(this.preA.getTick(), this.a.getTick(), this.b.getTick(), this.postB.getTick())
                : interpolation;
        }

        private float number(String bone, TransformCurveComponent component, float tick)
        {
            float start = component.get(transformOf(this.a, bone));

            if (this.a == this.b)
            {
                return start;
            }

            float end = component.get(transformOf(this.b, bone));
            float x = this.progress(tick);
            KeyframeTimingCurve curve = this.a.curves.find(bone, component);

            if (curve != null && curve.enabled.get())
            {
                return (float) curve.value(start, end, x);
            }

            if ((curve == null || !curve.override.get()) && this.a.curves.hasTiming())
            {
                return (float) (start + (end - start) * this.a.curves.sampleTiming(this.a.getInterpolation(), x));
            }

            Transform preA = transformOf(this.preA, bone);
            Transform postB = transformOf(this.postB, bone);
            float before = component.supports(preA) ? component.get(preA) : start;
            float after = component.supports(postB) ? component.get(postB) : end;

            return (float) this.interp(curve).interpolate(new InterpContext().set(before, start, end, after, x));
        }

        private void blend(String bone, TransformCurveComponent component, float tick, Transform result)
        {
            Transform start = transformOf(this.a, bone);

            if (this.a == this.b)
            {
                component.copy(start, result);

                return;
            }

            Transform end = transformOf(this.b, bone);
            Transform blended = start.copy();
            float x = this.progress(tick);
            KeyframeTimingCurve curve = this.a.curves.find(bone, component);
            boolean own = curve != null && curve.enabled.get();

            if (own || (curve == null || !curve.override.get()) && this.a.curves.hasTiming())
            {
                float progress = (float) (own ? curve.sample(x) : this.a.curves.sampleTiming(this.a.getInterpolation(), x));

                if (component == TransformCurveComponent.ROTATION)
                {
                    blended.quat.set(start.quat).slerp(end.quat, progress);
                }
                else
                {
                    blended.lerp(start, start, end, end, Interpolations.LINEAR, progress);
                }
            }
            else
            {
                blended.lerp(transformOf(this.preA, bone), start, end, transformOf(this.postB, bone), this.interp(curve), x);
            }

            component.copy(blended, result);
        }
    }
}
