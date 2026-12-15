package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * How the tracks of the capture of the NBT and of the data tracker write a value: a state holds until the next
 * keyframe, so no keyframe blends with another, except the numbers that move smoothly (float and double), which are
 * lines, and a number that goes on at the same step, which stretches the last line.
 */
final class TrackKeyframes
{
    private TrackKeyframes()
    {}

    static void insert(KeyframeChannel<Object> channel, float tick, Object value)
    {
        if (value instanceof Float || value instanceof Double || value instanceof NbtTrackValue track && track.enabled() && track.isReal())
        {
            channel.insertLinear(tick, value);

            return;
        }

        /* An integer that goes on at a step of one is a counter: the same line, once the check says it gives back every tick */
        if (channel.canExtendLine(tick, value))
        {
            channel.extendLine(tick, value);

            return;
        }

        int index = channel.insert(tick, value);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }
}
