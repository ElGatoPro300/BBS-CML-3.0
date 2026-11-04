package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ordered tracks of one store of the variables timeline: the global tracks of a
 * film or the local tracks of a replay (later of an animation state). Use the
 * track methods below instead of {@code add(...)} so names stay valid and unique.
 *
 * <p>Sparse: the owner writes no key for an empty list ({@link #persists}) and
 * calls {@link #clearIfAbsent} before loading, so films saved before the
 * timeline existed load and save as they were. Tracks loaded with an invalid or
 * repeated name are kept (their data survives); {@link #find} returns the first
 * one and {@link #validNames} leaves the others out. Zero-UI.</p>
 */
public class VariableTracks extends ValueList<VariableTrack>
{
    public VariableTracks(String id)
    {
        super(id);
    }

    /**
     * Whether an owner writes this child: an empty list of tracks is not written.
     * Owners call it from their {@code canPersist}.
     */
    public static boolean persists(BaseValue value)
    {
        return !(value instanceof VariableTracks tracks) || !tracks.isEmpty();
    }

    public int size()
    {
        return this.list.size();
    }

    public boolean isEmpty()
    {
        return this.list.isEmpty();
    }

    public VariableTrack find(String name)
    {
        if (name == null)
        {
            return null;
        }

        for (VariableTrack track : this.list)
        {
            if (track.getName().equals(name))
            {
                return track;
            }
        }

        return null;
    }

    /** The names of the tracks that formulas can read, in order, each once. */
    public List<String> validNames()
    {
        Set<String> names = new LinkedHashSet<>();

        for (VariableTrack track : this.list)
        {
            if (VariableTrackNames.check(track.getName(), null) == VariableTrackNames.Result.OK)
            {
                names.add(track.getName());
            }
        }

        return new ArrayList<>(names);
    }

    /**
     * @param except the track being renamed (its own name is not a duplicate), or {@code null}
     */
    public VariableTrackNames.Result check(String name, VariableTrack except)
    {
        List<String> others = new ArrayList<>();

        for (VariableTrack track : this.list)
        {
            if (track != except)
            {
                others.add(track.getName());
            }
        }

        return VariableTrackNames.check(name, others);
    }

    /** Adds a track with a random colour; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name)
    {
        return this.addTrack(name, VariableTrack.randomColor(ThreadLocalRandom.current()));
    }

    /** Adds a track at the end; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name, int color)
    {
        if (this.check(name, null) != VariableTrackNames.Result.OK)
        {
            return null;
        }

        VariableTrack track = new VariableTrack(String.valueOf(this.list.size()));

        track.name.set(name);
        track.color.set(color);

        this.preNotify();
        this.add(track);
        this.sync();
        this.postNotify();

        return track;
    }

    public void removeTrack(VariableTrack track)
    {
        if (!this.list.contains(track))
        {
            return;
        }

        this.preNotify();
        this.list.remove(track);
        this.sync();
        this.postNotify();
    }

    /**
     * Renames a track of this list when the new name is valid and free (a track of
     * another list is left alone: {@code INVALID}). Formulas that read the old name
     * are not rewritten: the caller warns about them.
     */
    public VariableTrackNames.Result rename(VariableTrack track, String name)
    {
        if (!this.list.contains(track))
        {
            return VariableTrackNames.Result.INVALID;
        }

        VariableTrackNames.Result result = this.check(name, track);

        if (result == VariableTrackNames.Result.OK && !track.getName().equals(name))
        {
            track.name.set(name);
        }

        return result;
    }

    /**
     * The owner's data has no key for this list when it was empty (or the film is
     * older than the timeline): loading it must leave no tracks behind.
     */
    public void clearIfAbsent(BaseType ownerData)
    {
        if (ownerData != null && ownerData.isMap() && !ownerData.asMap().has(this.getId()))
        {
            this.list.clear();
        }
    }

    @Override
    protected VariableTrack create(String id)
    {
        return new VariableTrack(id);
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        this.fromData(group.toData());
    }
}
