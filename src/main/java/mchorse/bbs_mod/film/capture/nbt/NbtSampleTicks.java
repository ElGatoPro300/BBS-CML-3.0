package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * The ticks at which the value of a set of NBT tracks can be another one: every keyframe, and every whole tick inside a
 * segment in which a number moves (a line). A listing of the NBT made at those ticks, held until the next one, shows the
 * same values as the tracks.
 */
public final class NbtSampleTicks
{
    private NbtSampleTicks()
    {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static SortedSet<Float> of(Collection<? extends KeyframeChannel> channels)
    {
        SortedSet<Float> ticks = new TreeSet<>();

        for (KeyframeChannel channel : channels)
        {
            List<Keyframe> keyframes = channel.getKeyframes();

            for (int i = 0; i < keyframes.size(); i++)
            {
                Keyframe a = keyframes.get(i);

                ticks.add(a.getTick());

                if (i + 1 < keyframes.size() && moves(a, keyframes.get(i + 1)))
                {
                    float end = keyframes.get(i + 1).getTick();

                    for (float tick = (float) Math.floor(a.getTick()) + 1F; tick < end; tick += 1F)
                    {
                        ticks.add(tick);
                    }
                }
            }
        }

        return ticks;
    }

    /** Whether the value changes between the two keyframes, and not only at the second one. */
    private static boolean moves(Keyframe<?> a, Keyframe<?> b)
    {
        if (a.getInterpolation().getInterp() == Interpolations.CONST)
        {
            return false;
        }

        if (a.getValue() instanceof NbtTrackValue first && b.getValue() instanceof NbtTrackValue second)
        {
            return first.sameNumberAs(second) && !Objects.equals(first.payload(), second.payload());
        }

        return a.getValue() instanceof Number && !Objects.equals(a.getValue(), b.getValue());
    }
}
