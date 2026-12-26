package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Changes to the keyframes of transforms and poses that hold only some components (see {@link KeyedComponents}). */
public final class TransformKeys
{
    private static final TransformCurveComponent[] ANGLES = {
        TransformCurveComponent.ROTATE_X, TransformCurveComponent.ROTATE_Y, TransformCurveComponent.ROTATE_Z,
        TransformCurveComponent.ROTATE2_X, TransformCurveComponent.ROTATE2_Y, TransformCurveComponent.ROTATE2_Z
    };

    private static Transform writable(Object value, String bone)
    {
        return value instanceof Pose pose ? pose.get(bone) : (Transform) value;
    }

    private static Set<String> bonesOf(Keyframe<?> frame)
    {
        Set<String> bones = frame.keys.bones();

        if (frame.getValue() instanceof Pose pose) bones.addAll(pose.transforms.keySet());
        else bones.add(TransformChannelSampler.NO_BONE);

        return bones;
    }

    public static void set(Keyframe<?> frame, String bone, TransformCurveComponent component, float value)
    {
        component.set(writable(frame.getValue(), bone), value);
    }

    /** Edits the value of the keyframe, which holds from then on the components that changed. */
    public static <T> void edit(Keyframe<T> frame, Consumer<T> mutation)
    {
        if (frame.keys.isAll())
        {
            mutation.accept(frame.getValue());

            return;
        }

        Keyframe<T> before = new Keyframe<>("", frame.getFactory(), frame.getTick(), frame.getFactory().copy(frame.getValue()));

        mutation.accept(frame.getValue());

        Set<String> bones = bonesOf(before);

        bones.addAll(bonesOf(frame));

        for (String bone : bones)
        {
            Transform a = TransformChannelSampler.transformOf(before, bone);
            Transform b = TransformChannelSampler.transformOf(frame, bone);

            for (TransformCurveComponent component : TransformCurveComponent.ALL)
            {
                if (component.supports(b) && (!component.supports(a) || !component.isSame(a, b)))
                {
                    frame.keys.set(bone, component, true);
                }
            }
        }
    }

    /** Gives the components a keyframe does not hold the value they have at its tick, which is what an editor shows of them. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void refresh(KeyframeChannel channel)
    {
        Set<String> bones = null;

        for (Keyframe<?> frame : (List<Keyframe<?>>) channel.getKeyframes())
        {
            if (frame.keys.isAll() || !TransformChannelSampler.isTransform(frame))
            {
                continue;
            }

            if (bones == null)
            {
                bones = TransformChannelSampler.bones(channel);
            }

            Object sampled = channel.interpolate(frame.getTick());

            for (String bone : bones)
            {
                Transform from = writable(sampled, bone);
                Transform to = writable(frame.getValue(), bone);

                for (TransformCurveComponent component : TransformCurveComponent.ALL)
                {
                    if (!frame.keys.has(bone, component) && component.supports(from) && component.supports(to))
                    {
                        component.copy(from, to);
                    }
                }
            }
        }
    }

    /** Takes the key of the component out of the keyframe to one of its own, on the same tick, unless it is alone there. */
    public static <T> Keyframe<T> detach(KeyframeChannel<T> channel, Keyframe<T> frame, String bone, TransformCurveComponent component)
    {
        if (frame.keys.isOnly(bone, component))
        {
            return frame;
        }

        Keyframe<T> own = only(frame, bone, component);

        frame.keys.set(bone, component, false);
        channel.add(own);

        return own;
    }

    /** A copy of the keyframe that holds only the component. */
    public static <T> Keyframe<T> only(Keyframe<T> frame, String bone, TransformCurveComponent component)
    {
        Keyframe<T> own = new Keyframe<>("", frame.getFactory());

        own.copy(frame);
        own.keys.setOnly(bone, component);

        return own;
    }

    /** Puts what the first keyframe holds, with the way it leaves from it, in the second one. */
    public static <T> void merge(Keyframe<T> from, Keyframe<T> into)
    {
        if (from.keys.isAll())
        {
            float tick = into.getTick();

            into.copy(from);
            into.setTick(tick);

            return;
        }

        for (String bone : bonesOf(from))
        {
            for (TransformCurveComponent component : TransformCurveComponent.ALL)
            {
                if (TransformChannelSampler.holds(from, bone, component))
                {
                    component.copy(TransformChannelSampler.transformOf(from, bone), writable(into.getValue(), bone));
                    into.keys.set(bone, component, true);
                    copyCurve(from, into, bone, component);
                }
            }
        }
    }

    /** Gives the keyframe of a bone's own track what a keyframe of the whole pose holds of the bone, and the curves it has. */
    public static void extractBone(Keyframe<?> pose, String bone, Keyframe<?> into)
    {
        into.keys.setAll();
        into.curves.removeAll();

        if (pose.curves.hasTiming())
        {
            into.curves.getOrCreateTiming().fromData(pose.curves.findTiming().toData());
        }

        for (TransformCurveComponent component : TransformCurveComponent.ALL)
        {
            KeyframeTimingCurve curve = pose.curves.find(bone, component);

            into.keys.set(TransformChannelSampler.NO_BONE, component, pose.keys.has(bone, component));

            if (curve != null)
            {
                into.curves.getOrCreate(TransformChannelSampler.NO_BONE, component).fromData(curve.toData());
            }
        }
    }

    /** Makes the component leave the second keyframe as it leaves the first one. */
    public static void copyCurve(Keyframe<?> from, Keyframe<?> into, String bone, TransformCurveComponent component)
    {
        KeyframeTimingCurve curve = from.curves.find(bone, component);
        KeyframeTimingCurve own = into.curves.find(bone, component);
        boolean sameTiming = from.curves.hasTiming() && into.curves.hasTiming()
            && from.curves.findTiming().toData().equals(into.curves.findTiming().toData());

        if (curve != null && (curve.enabled.get() || curve.override.get()))
        {
            into.curves.getOrCreate(bone, component).fromData(curve.toData());
        }
        else if (from.curves.hasTiming() && !sameTiming)
        {
            into.curves.getOrCreate(bone, component).fromData(from.curves.findTiming().toData());
        }
        else if (!sameTiming && (into.curves.hasTiming() || !from.getInterpolation().equals(into.getInterpolation())))
        {
            setInterpolation(into, bone, component, from.getInterpolation());
        }
        else if (own != null)
        {
            own.enabled.set(false);
            own.override.set(false);
        }
    }

    /** Sets the interpolation of the component alone, when the keyframe holds others too. */
    public static void setInterpolation(Keyframe<?> frame, String bone, TransformCurveComponent component, Interpolation interpolation)
    {
        if (frame.keys.isOnly(bone, component))
        {
            frame.curves.removeAll();
            frame.getInterpolation().fromData(interpolation.toData());

            return;
        }

        KeyframeTimingCurve curve = frame.curves.getOrCreate(bone, component);

        curve.enabled.set(false);
        curve.override.set(true);
        curve.interp.fromData(interpolation.toData());
    }

    /**
     * Joins the keyframes on the same tick when one of them holds only some components. The preferred ones win where both
     * hold the same.
     *
     * @return the keyframes that hold now what the preferred ones did
     */
    public static <T> List<Keyframe<T>> mergeSameTick(KeyframeChannel<T> channel, List<Keyframe<T>> preferred)
    {
        List<Keyframe<T>> kept = new ArrayList<>();
        List<Keyframe<T>> ordered = new ArrayList<>(channel.getKeyframes());

        ordered.removeIf((frame) -> contains(preferred, frame));
        ordered.addAll(preferred);

        List<Keyframe<T>> result = new ArrayList<>();
        Set<Integer> removed = new HashSet<>();

        for (Keyframe<T> frame : ordered)
        {
            Keyframe<T> target = null;

            for (Keyframe<T> other : result)
            {
                if (other.getTick() == frame.getTick() && (!other.keys.isAll() || !frame.keys.isAll()))
                {
                    target = other;

                    break;
                }
            }

            if (target == null)
            {
                result.add(frame);
                target = frame;
            }
            else
            {
                merge(frame, target);
                removed.add(indexOf(channel.getKeyframes(), frame));
            }

            if (contains(preferred, frame) && !contains(kept, target))
            {
                kept.add(target);
            }
        }

        removed.stream().sorted((a, b) -> b - a).forEach((index) -> channel.remove(index, false));

        return kept;
    }

    /** Puts a copy of the keyframe on the tick. One that holds only some components leaves the others of a keyframe already there. */
    public static <T> Keyframe<T> insertCopy(KeyframeChannel<T> channel, Keyframe<T> source, float tick)
    {
        if (!source.keys.isAll())
        {
            for (Keyframe<T> frame : channel.getKeyframes())
            {
                if (frame.getTick() == tick)
                {
                    merge(source, frame);

                    return frame;
                }
            }
        }

        Keyframe<T> inserted = channel.get(channel.insert(tick, source.getFactory().copy(source.getValue()), false));

        inserted.copy(source);
        inserted.setTick(tick);

        return inserted;
    }

    /** Moves the Euler angles by whole turns so that each keyframe is reached from the one before it by the short way. */
    public static void shortenRotations(List<? extends Keyframe<?>> frames)
    {
        Set<String> bones = new HashSet<>();

        for (Keyframe<?> frame : frames)
        {
            bones.addAll(bonesOf(frame));
        }

        for (String bone : bones)
        {
            for (TransformCurveComponent component : ANGLES)
            {
                Float previous = null;

                for (Keyframe<?> frame : frames)
                {
                    if (!TransformChannelSampler.holds(frame, bone, component))
                    {
                        continue;
                    }

                    float angle = component.get(TransformChannelSampler.transformOf(frame, bone));

                    if (previous != null)
                    {
                        float closest = TransformCurveComponent.closestAngle(previous, angle);

                        if (closest != angle)
                        {
                            angle = closest;
                            set(frame, bone, component, angle);
                        }
                    }

                    previous = angle;
                }
            }
        }
    }

    /* Two keyframes on the same tick can be equal, so they are told apart by identity */

    private static <T> int indexOf(List<Keyframe<T>> frames, Keyframe<T> frame)
    {
        for (int i = 0; i < frames.size(); i++)
        {
            if (frames.get(i) == frame)
            {
                return i;
            }
        }

        return -1;
    }

    private static <T> boolean contains(List<Keyframe<T>> frames, Keyframe<T> frame)
    {
        return indexOf(frames, frame) >= 0;
    }

    private TransformKeys()
    {}
}
