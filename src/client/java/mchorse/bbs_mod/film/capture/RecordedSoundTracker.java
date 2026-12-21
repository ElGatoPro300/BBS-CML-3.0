package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.SoundActionClip;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * Follows the sounds a take recorded while they play, to see which of them stop before their file ends (a /stopsound, a mob that dies,
 * a sound that is replaced): the clip of such a sound gets the time it really lasted.
 */
final class RecordedSoundTracker
{
    /** How many ticks early a sound has to stop to count as cut; a sound that ends with its file is noticed about when it ends. */
    private static final int TOLERANCE = 2;

    /** The shortest clip a cut sound gets, so the cut is seen and the clip is not one that lets the sound end with its file. */
    static final int MIN_CUT = 2;

    private final List<Tracked> tracked = new ArrayList<>();

    /** A sound that stopped, and how long it lasted; {@code cut} when it did not reach the end of its file (or its end is not known). */
    record Stopped(int entityId, SoundActionClip clip, int duration, boolean cut, float[] volumes)
    {}

    private record Tracked(int entityId, SoundActionClip clip, SoundInstance instance, int start, int expected, List<Float> volumes)
    {}

    /** @param expected the ticks its file lasts at its own pitch, or 0 when that is not known */
    void add(int entityId, SoundActionClip clip, SoundInstance instance, int start, int expected, float volume)
    {
        List<Float> volumes = new ArrayList<>();

        volumes.add(volume);
        this.tracked.add(new Tracked(entityId, clip, instance, start, expected, volumes));
    }

    /** @return the sounds still playing at the end of a take, with the volumes they had, none of them cut */
    List<Stopped> finish()
    {
        List<Stopped> rest = new ArrayList<>();

        for (Tracked entry : this.tracked)
        {
            rest.add(new Stopped(entry.entityId(), entry.clip(), entry.clip().duration.get(), false, toArray(entry.volumes())));
        }

        this.tracked.clear();

        return rest;
    }

    private static float[] toArray(List<Float> list)
    {
        float[] result = new float[list.size()];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = list.get(i);
        }

        return result;
    }

    void clear()
    {
        this.tracked.clear();
    }

    /** @return the sounds that stopped since the last tick, at the tick they were noticed */
    List<Stopped> poll(int tick)
    {
        List<Stopped> stopped = new ArrayList<>();

        this.tracked.removeIf((entry) ->
        {
            if (tick <= entry.start())
            {
                return false;
            }

            if (MinecraftClient.getInstance().getSoundManager().isPlaying(entry.instance()))
            {
                /* The volume the game gives the sound now, one sample a tick */
                while (entry.volumes().size() < tick - entry.start())
                {
                    entry.volumes().add(entry.volumes().get(entry.volumes().size() - 1));
                }

                entry.volumes().add(entry.instance().getVolume());

                return false;
            }

            int lasted = Math.max(MIN_CUT, tick - entry.start());
            boolean cut = entry.expected() <= 0 || lasted < entry.expected() - TOLERANCE;

            stopped.add(new Stopped(entry.entityId(), entry.clip(), lasted, cut, toArray(entry.volumes())));

            return true;
        });

        return stopped;
    }
}
