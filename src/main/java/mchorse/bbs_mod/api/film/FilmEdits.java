package mchorse.bbs_mod.api.film;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.values.ValueEditRequest.Origin;
import mchorse.bbs_mod.api.values.ValueTree;
import mchorse.bbs_mod.collab.film.FilmPathResolver;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * Common edits of a film from plain data. They change the film they are given and nothing else, so they are meant for
 * the draft that the edit of the film editor hands out, or for a film an addon loaded on its own.
 *
 * <p>Wrong arguments throw {@link IllegalArgumentException}.</p>
 */
@Experimental
public final class FilmEdits
{
    /**
     * Writes data at a path relative to the film. A group takes the keys that are given and keeps the others; a list is
     * replaced. The first write of a form property makes its channel, when the data says its keyframe type.
     *
     * @return the data the value has now: a value can ignore or limit what it does not accept, so compare it
     */
    public static BaseType set(Film film, List<String> path, BaseType data)
    {
        if (path.isEmpty() || data == null)
        {
            throw new IllegalArgumentException("A path below the film and data are required");
        }

        List<String> full = new ArrayList<>(path);

        /* With the id of the film in front, a film named like one of its own values cannot be taken for it */
        if (film.getId() != null && !film.getId().isEmpty())
        {
            full.add(0, film.getId());
        }

        if (!FilmPathResolver.applyAtPath(film, full, data.copy(), Origin.LOCAL))
        {
            throw new IllegalArgumentException("No value at " + path);
        }

        return ValueTree.read(film, path);
    }

    /**
     * Adds a clip to the camera of a film or to the actions of a replay.
     *
     * @param type the id of the clip in the factory of these clips
     * @param layer the layer, or a negative number for the first free one
     * @param data the other properties of the clip, or null for its defaults
     */
    public static Clip addClip(Clips clips, String type, int tick, int duration, int layer, MapType data)
    {
        Link link = Link.create(type);

        if (!clips.getFactory().getKeys().contains(link))
        {
            throw new IllegalArgumentException("Unknown clip type " + type);
        }

        Clip clip = clips.getFactory().create(link);

        if (data != null)
        {
            clip.fromData(data.copy());
        }

        clip.tick.set(tick);
        clip.duration.set(duration);
        clip.layer.set(Math.max(0, layer));

        if (layer < 0)
        {
            clip.layer.set(clips.findFreeLayer(clip));
        }

        clips.addClip(clip);

        return clip;
    }

    /**
     * Finds the channel of a replay by its id: one of its own (x, yaw, sneaking...) or a property of its form, which is
     * made when it has none yet.
     */
    public static KeyframeChannel<?> getChannel(Replay replay, String id)
    {
        if (replay.keyframes.get(id) instanceof KeyframeChannel<?> channel)
        {
            return channel;
        }

        KeyframeChannel<?> channel = replay.properties.getOrCreate(replay.form.get(), id);

        if (channel == null)
        {
            throw new IllegalArgumentException("Unknown channel " + id);
        }

        return channel;
    }

    /**
     * Puts a keyframe at a tick, or changes the one that is there.
     *
     * @param value the data of the value, as the keyframe type of the channel writes it
     * @param interpolation an id of {@link Interpolations#MAP}, or null to keep the default
     */
    public static <T> Keyframe<T> insertKeyframe(KeyframeChannel<T> channel, float tick, BaseType value, String interpolation)
    {
        if (value == null || !Float.isFinite(tick))
        {
            throw new IllegalArgumentException("A keyframe needs a finite tick and a value");
        }

        IInterp interp = interpolation == null ? null : Interpolations.MAP.get(interpolation);

        if (interpolation != null && interp == null)
        {
            throw new IllegalArgumentException("Unknown interpolation " + interpolation);
        }

        Keyframe<T> keyframe = channel.get(channel.insert(tick, channel.getFactory().fromData(value)));

        if (interp != null)
        {
            keyframe.getInterpolation().setInterp(interp);
        }

        return keyframe;
    }

    /** Removes the keyframes from one tick to another, both included. @return how many there were */
    public static int removeKeyframes(KeyframeChannel<?> channel, float from, float to)
    {
        int removed = 0;

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            float tick = channel.get(i).getTick();

            if (tick >= from && tick <= to)
            {
                channel.remove(i);
                removed += 1;
            }
        }

        return removed;
    }

    private FilmEdits()
    {}
}
