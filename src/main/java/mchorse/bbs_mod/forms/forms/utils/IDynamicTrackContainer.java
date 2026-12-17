package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.List;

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
     * @return the channel of the entry, made when the entry is not there yet; {@code null} when the path cannot be
     *         the one of an entry
     */
    BaseValueBasic<?> findTrack(String entry, String channel);
}
