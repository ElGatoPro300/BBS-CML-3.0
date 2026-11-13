package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** Pure recording operations; the client supplies values and owns the take lifetime. */
public final class PovRecording
{
    public static <T> void write(KeyframeChannel<T> channel, float tick, T value)
    {
        int size = channel.getKeyframes().size();

        if (size > 1 && tick > channel.get(size - 1).getTick()
            && channel.getFactory().compare(channel.get(size - 1).getValue(), value)
            && channel.getFactory().compare(channel.get(size - 2).getValue(), value))
        {
            channel.get(size - 1).setTick(tick);
            return;
        }

        int index = channel.insert(tick, channel.getFactory().copy(value));
        channel.get(index).getInterpolation().setInterp(Interpolations.LINEAR);
    }

    /** Only channels with captured data replace the inclusive take range. Authored tracks stay intact. */
    public static void merge(BaseValueGroup target, BaseValueGroup capture, float start, float end)
    {
        if (target instanceof Clips || capture instanceof Clips)
        {
            /* Visual clip families have their own interval merge, never numeric child-index matching. */
            return;
        }
        if (target instanceof PovOverlayTracks.Rows destination && capture instanceof PovOverlayTracks.Rows source)
        {
            destination.merge(source, start, end);
            return;
        }
        for (BaseValue value : capture.getAll())
        {
            BaseValue destination = target.get(value.getId());

            if (value instanceof KeyframeChannel<?> channel && destination instanceof KeyframeChannel<?> track)
            {
                mergeChannel(track, channel, start, end);
            }
            else if (value instanceof BaseValueGroup group && destination instanceof BaseValueGroup targetGroup)
            {
                merge(targetGroup, group, start, end);
            }
        }
    }

    public static <T> void mergeChannel(KeyframeChannel<T> target, KeyframeChannel<?> source, float start, float end)
    {
        if (source.isEmpty() || source.getFactory() != target.getFactory())
        {
            return;
        }

        for (int i = target.getKeyframes().size() - 1; i >= 0; i--)
        {
            float tick = target.get(i).getTick();

            if (tick >= start && tick <= end)
            {
                target.remove(i);
            }
        }

        for (Keyframe<?> frame : source.getKeyframes())
        {
            if (frame.getTick() >= start && frame.getTick() <= end)
            {
                Keyframe<T> copy = new Keyframe<>("", target.getFactory());
                copy.fromData(frame.toData());
                target.add(copy);
            }
        }

        target.sort();
    }

    private PovRecording()
    {}
}
