package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Merges two emitters of a Particle group that is in a film (EM2): reads the tracks of the two as {@link EmitterMerge} wants them, asks it
 * whether they can be one, and writes the result. The merged emitter keeps the id and the start of the earlier one, the other is removed, and it
 * is one step of the undo of the film.
 */
public final class ParticleEmitterMerge
{
    private static final String START = "start";

    private ParticleEmitterMerge()
    {}

    /**
     * What is to be merged.
     *
     * @param first the earlier emitter, which stays
     * @param second the later one, which goes
     * @param a the tracks of the first
     * @param b the tracks of the second
     * @param range the first and last tick of each as {@code {aFrom, aTo, bFrom, bTo}}: all that they hold
     */
    public record Plan(Replay replay, String prefix, ParticleEmitterEntry first, ParticleEmitterEntry second, EmitterMerge.Emitter a, EmitterMerge.Emitter b, float[] range)
    {}

    /** @return the plan for two emitters of a group, or {@code null} when the group is in no replay of the film */
    public static Plan plan(Film film, ParticleGroupForm group, ParticleEmitterEntry x, ParticleEmitterEntry y)
    {
        Replay replay = ParticleStreamConversion.replayOf(film, group);

        if (replay == null)
        {
            return null;
        }

        String path = FormUtils.getPath(group);
        String prefix = path.isEmpty() ? "" : path + "/";
        float[] ra = range(replay, prefix, x);
        float[] rb = range(replay, prefix, y);
        boolean swap = ra[0] > rb[0] || ra[0] == rb[0] && x.start.get() > y.start.get();
        ParticleEmitterEntry first = swap ? y : x;
        ParticleEmitterEntry second = swap ? x : y;

        return new Plan(replay, prefix, first, second, emitter(replay, prefix, first, false), emitter(replay, prefix, second, true),
            new float[] {swap ? rb[0] : ra[0], swap ? rb[1] : ra[1], swap ? ra[0] : rb[0], swap ? ra[1] : rb[1]});
    }

    /** @return the first and the last tick an emitter holds: its start and every key of every track */
    private static float[] range(Replay replay, String prefix, ParticleEmitterEntry entry)
    {
        float from = entry.start.get();
        float to = from;

        for (BaseValue value : entry.getAll())
        {
            for (Object keyframe : channel(replay, prefix, entry, value))
            {
                float tick = ((Keyframe<?>) keyframe).getTick();

                from = Math.min(from, tick);
                to = Math.max(to, tick);
            }
        }

        return new float[] {from, to};
    }

    private static List<?> channel(Replay replay, String prefix, ParticleEmitterEntry entry, BaseValue value)
    {
        KeyframeChannel<?> channel = replay.properties.properties.get(prefix + "emitters/" + entry.getId() + "/" + value.getId());

        return channel == null ? List.of() : channel.getKeyframes();
    }

    /**
     * Reads an emitter. The start is not a track here: the merged emitter has the start of the first. The later emitter, when it is on from its
     * start with no key to say so, gets an on key at its start, so the merged emitter does not give particles off in the hole before it.
     */
    private static EmitterMerge.Emitter emitter(Replay replay, String prefix, ParticleEmitterEntry entry, boolean later)
    {
        Map<String, List<EmitterMerge.Key>> tracks = new LinkedHashMap<>();
        Map<String, Object> bases = new LinkedHashMap<>();

        for (BaseValue value : entry.getAll())
        {
            if (value.getId().equals(START))
            {
                continue;
            }

            List<EmitterMerge.Key> keys = new ArrayList<>();

            for (Object keyframe : channel(replay, prefix, entry, value))
            {
                Keyframe<?> key = (Keyframe<?>) keyframe;

                keys.add(new EmitterMerge.Key(key.getTick(), key, key.getValue(), key));
            }

            if (later && value.getId().equals(EmitterMerge.ENABLED) && holdsOn(entry, keys))
            {
                keys.add(0, new EmitterMerge.Key(entry.start.get(), null, Boolean.TRUE, null));
            }

            tracks.put(value.getId(), keys);

            if (value instanceof BaseValueBasic<?> basic)
            {
                bases.put(value.getId(), basic.get());
            }
        }

        return new EmitterMerge.Emitter(tracks, bases, entry.enabled.get());
    }

    /**
     * Whether the emitter is on from its start up to its first {@code enabled} key: with no key it is on when its own value is, and with keys
     * the channel holds the value of the first one back to the start, so only a first key that is on counts.
     */
    private static boolean holdsOn(ParticleEmitterEntry entry, List<EmitterMerge.Key> keys)
    {
        if (keys.isEmpty())
        {
            return entry.enabled.get();
        }

        return keys.get(0).tick() > entry.start.get() && Boolean.TRUE.equals(keys.get(0).value());
    }

    /** Asks whether the two can be merged, with a stretch of ticks for each. */
    public static EmitterMerge.Verdict test(Plan plan, float aFrom, float aTo, float bFrom, float bTo)
    {
        return EmitterMerge.test(plan.a, aFrom, aTo, plan.b, bFrom, bTo);
    }

    /** Writes the merged tracks into the first emitter and removes the second, as one step of undo. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void apply(Film film, ParticleGroupForm group, Plan plan, EmitterMerge.Verdict verdict)
    {
        if (!verdict.ok())
        {
            return;
        }

        ParticleTransfer.edit(film, (replays) ->
        {
            for (BaseValue value : plan.first.getAll())
            {
                List<EmitterMerge.Key> keys = verdict.merged().get(value.getId());

                if (keys == null || keys.isEmpty())
                {
                    continue;
                }

                KeyframeChannel channel = plan.replay.properties.getOrCreate(group, "emitters/" + plan.first.getId() + "/" + value.getId());

                if (channel == null)
                {
                    continue;
                }

                /* The keys are copied before the channel is emptied, since some of them are its own */
                List<Keyframe> copies = new ArrayList<>();

                for (EmitterMerge.Key key : keys)
                {
                    Keyframe copy = new Keyframe("copy", channel.getFactory(), key.tick(), key.value());

                    if (key.source() instanceof Keyframe source)
                    {
                        copy.copy(source);
                    }

                    copies.add(copy);
                }

                channel.removeAll();

                for (Keyframe copy : copies)
                {
                    channel.get(channel.insert(copy.getTick(), copy.getValue())).copy(copy);
                }
            }

            ParticleTransfer.removeEmitter(plan.replay, plan.prefix, group, plan.second);
        });
    }
}
