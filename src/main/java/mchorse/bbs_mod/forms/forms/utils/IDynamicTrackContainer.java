package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.List;
import java.util.function.Predicate;

/**
 * A value of a form that holds a number of entries that is not fixed (the materials of a model, the emitters of a
 * Particle group), each one with its own channels. Every visible channel of every entry is a track of the form, with the
 * path {@code <container id>/<entry>/<channel>}.
 */
public interface IDynamicTrackContainer
{
    /** @return the tracks of the visible channels of every entry, each as {@code <entry>/<channel>} */
    List<String> getTrackPaths();

    /**
     * The tracks the timeline lists, when it can tell which ones have keys. By default all of them; a container with many entries
     * leaves out the ones that would only be empty.
     *
     * @param hasKeys whether the track, as {@code <entry>/<channel>}, has keys
     */
    default List<String> getTrackPaths(Predicate<String> hasKeys)
    {
        return this.getTrackPaths();
    }

    /**
     * @return whether {@link #getTrackPaths(Predicate)} lists one entry at a time, so the other ones can only be reached in a timeline
     *         with a control that goes through them
     */
    default boolean isPaged()
    {
        return false;
    }

    /**
     * @return the channel of the entry, made when the entry is not there yet; {@code null} when the path cannot be
     *         the one of an entry
     */
    BaseValueBasic<?> findTrack(String entry, String channel);
}
