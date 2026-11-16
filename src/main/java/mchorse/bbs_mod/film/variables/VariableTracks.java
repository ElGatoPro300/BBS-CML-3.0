package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
    private long revision;

    /** The groups of this store; the owner adds it next to the tracks so it is saved and undone with them. */
    public final VariableGroupNames groups;

    public VariableTracks(String id)
    {
        super(id);

        this.groups = new VariableGroupNames(id + "_groups");
    }

    /**
     * A number that goes up every time something in the list changes (a key, a track added, renamed or removed). A reader that
     * keeps what it sampled compares it to know when to sample again.
     */
    public long revision()
    {
        return this.revision;
    }

    @Override
    public void postNotify(BaseValue value, int flag)
    {
        this.revision += 1L;

        super.postNotify(value, flag);
    }

    /**
     * Whether an owner writes this child: an empty list of tracks is not written.
     * Owners call it from their {@code canPersist}.
     */
    public static boolean persists(BaseValue value)
    {
        if (value instanceof VariableGroupNames names)
        {
            return !names.get().isEmpty();
        }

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
        List<String> names = new ArrayList<>();

        for (VariableTrack track : this.validTracks())
        {
            names.add(track.getName());
        }

        return names;
    }

    /** The tracks that formulas can read, in order: those with a valid name, the first one of each name. */
    public List<VariableTrack> validTracks()
    {
        Set<String> names = new LinkedHashSet<>();
        List<VariableTrack> tracks = new ArrayList<>();

        for (VariableTrack track : this.list)
        {
            if (VariableTrackNames.check(track.getName(), null) == VariableTrackNames.Result.OK && names.add(track.getName()))
            {
                tracks.add(track);
            }
        }

        return tracks;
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

    /** Adds a float track with a random colour; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name)
    {
        return this.addTrack(name, VariableKind.FLOAT);
    }

    /** Adds a track of a kind with a random colour; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name, VariableKind kind)
    {
        return this.addTrack(name, VariableTrack.randomColor(ThreadLocalRandom.current()), kind);
    }

    /** Adds a float track at the end; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name, int color)
    {
        return this.addTrack(name, color, VariableKind.FLOAT);
    }

    /** Adds a track of a kind at the end, outside every group; {@code null} when the name is not valid or taken. */
    public VariableTrack addTrack(String name, int color, VariableKind kind)
    {
        return this.addTrack(name, color, kind, "");
    }

    /**
     * Adds a track of a kind at the end, in a group ({@code ""} for none: the track sits at the root of the timeline); {@code null}
     * when the name is not valid or taken. The group is set before the track is added, so it is one undo step.
     */
    public VariableTrack addTrack(String name, int color, VariableKind kind, String group)
    {
        if (this.check(name, null) != VariableTrackNames.Result.OK)
        {
            return null;
        }

        VariableTrack track = new VariableTrack(String.valueOf(this.list.size()));

        track.name.set(name);
        track.color.set(color);
        track.kind.set(kind == null ? VariableKind.FLOAT.id : kind.id);
        track.group.set(group == null ? "" : group);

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

        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>(this.groups.get());

        this.leaveRoot(next, track);
        this.preNotify();
        this.list.remove(track);
        this.groups.setDirect(next);
        this.sync();
        this.postNotify();
    }

    /**
     * Moves a track to another place of the list (an index of the list); the ids of the tracks follow their places. One undo step.
     *
     * @return whether the order changed
     */
    public boolean moveTrack(VariableTrack track, int to)
    {
        int from = this.list.indexOf(track);

        if (from < 0 || to < 0 || to >= this.list.size() || from == to)
        {
            return false;
        }

        VariableTrack target = this.list.get(to);
        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>(this.groups.get());

        this.leaveRoot(next, track);
        this.preNotify();

        /* Dropped on a track of another group, the track joins that group */
        track.group.set(target.group.get());
        this.list.remove(from);
        this.list.add(to, track);
        this.joinRoot(next, track);
        this.groups.setDirect(next);
        this.sync();
        this.postNotify();

        return true;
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

        if (ownerData != null && ownerData.isMap() && !ownerData.asMap().has(this.groups.getId()))
        {
            this.groups.set(new LinkedHashMap<>());
        }
    }

    /** Every group of the store, sorted: the ones made by the author and the ones tracks point to. */
    public List<String> allGroups()
    {
        TreeSet<String> names = this.groups.names();

        for (VariableTrack track : this.list)
        {
            if (!track.group.get().isEmpty())
            {
                names.add(track.group.get());
            }
        }

        return new ArrayList<>(names);
    }

    private void putStyle(String name, VariableGroupNames.Style style)
    {
        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>(this.groups.get());

        next.put(name, style);
        this.groups.set(next);
    }

    /** Adds a group; {@code false} when the name is empty or the group exists. One undo step. */
    public boolean addGroup(String name)
    {
        String clean = name == null ? "" : name.trim();

        if (clean.isEmpty() || this.allGroups().contains(clean))
        {
            return false;
        }

        this.putStyle(clean, VariableGroupNames.Style.NONE);

        return true;
    }

    /** The color of a group (RGB), or -1 for the automatic one. */
    public int groupColor(String name)
    {
        return this.groups.style(name).color();
    }

    public void setGroupColor(String name, int rgb)
    {
        this.putStyle(name, this.groups.style(name).withColor(rgb & 0xFFFFFF));
    }

    /** Renames a group and moves its tracks to the new name, as one undo step; {@code false} when the new name is empty or taken. */
    public boolean renameGroup(String from, String to)
    {
        String clean = to == null ? "" : to.trim();

        if (clean.isEmpty() || !this.allGroups().contains(from) || (!clean.equals(from) && this.allGroups().contains(clean)))
        {
            return false;
        }

        if (clean.equals(from))
        {
            return true;
        }

        BaseValue root = this.getParent() == null ? this : this.getParent();

        root.preNotify();

        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>();

        /* The group keeps its place in the order */
        for (Map.Entry<String, VariableGroupNames.Style> entry : this.groups.get().entrySet())
        {
            next.put(entry.getKey().equals(from) ? clean : entry.getKey(), entry.getValue());
        }

        next.putIfAbsent(clean, VariableGroupNames.Style.NONE);
        this.groups.set(next);

        for (VariableTrack track : this.list)
        {
            if (from.equals(track.group.get()))
            {
                track.group.set(clean);
            }
        }

        root.postNotify();

        return true;
    }

    /** Removes a group; its tracks go back to the root of the timeline. One undo step. */
    public void removeGroup(String name)
    {
        BaseValue root = this.getParent() == null ? this : this.getParent();

        root.preNotify();

        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>(this.groups.get());

        next.remove(name);

        for (VariableTrack track : this.list)
        {
            if (name.equals(track.group.get()))
            {
                track.group.set("");
                this.joinRoot(next, track);
            }
        }

        this.groups.set(next);
        root.postNotify();
    }

    /** One row of the root of the timeline: a loose track ({@code group} empty) or a group ({@code track} null). */
    public record RootItem(String group, VariableTrack track)
    {
    }

    /**
     * The rows of the root in the order the timeline shows them: the loose tracks in list order with the groups between them. A group
     * sits after as many loose tracks as its slot says (no slot: after all of them); groups with the same slot keep the order they
     * were made in, and the ones only tracks point to come last.
     */
    public List<RootItem> rootOrder()
    {
        List<VariableTrack> loose = new ArrayList<>();

        for (VariableTrack track : this.list)
        {
            if (track.group.get().isEmpty())
            {
                loose.add(track);
            }
        }

        List<String> names = new ArrayList<>();

        for (String name : this.groups.get().keySet())
        {
            if (!name.isEmpty())
            {
                names.add(name);
            }
        }

        for (String name : this.allGroups())
        {
            if (!names.contains(name))
            {
                names.add(name);
            }
        }

        /* Stable: equal slots keep the order of the names */
        names.sort((a, b) -> Integer.compare(this.slotOf(a), this.slotOf(b)));

        List<RootItem> items = new ArrayList<>();
        int next = 0;

        for (int i = 0; i < loose.size(); i++)
        {
            while (next < names.size() && this.slotOf(names.get(next)) <= i)
            {
                items.add(new RootItem(names.get(next++), null));
            }

            items.add(new RootItem("", loose.get(i)));
        }

        while (next < names.size())
        {
            items.add(new RootItem(names.get(next++), null));
        }

        return items;
    }

    private int slotOf(String group)
    {
        int slot = this.groups.style(group).slot();

        return slot < 0 ? Integer.MAX_VALUE : slot;
    }

    /**
     * Moves a group to another row of the root (an index of {@link #rootOrder}), taking the place of the row there; the order and the
     * slots of the groups are rewritten. One undo step.
     *
     * @return whether the order changed
     */
    public boolean moveGroup(String group, int to)
    {
        List<RootItem> items = this.rootOrder();
        int from = -1;

        for (int i = 0; i < items.size(); i++)
        {
            if (items.get(i).track() == null && group.equals(items.get(i).group()))
            {
                from = i;
            }
        }

        if (from < 0 || to < 0 || to >= items.size() || from == to)
        {
            return false;
        }

        RootItem item = items.remove(from);

        items.add(to, item);

        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>();
        VariableGroupNames.Style old = this.groups.get().get("");
        int loose = 0;

        if (old != null)
        {
            next.put("", old);
        }

        for (RootItem row : items)
        {
            if (row.track() != null)
            {
                loose += 1;
            }
            else
            {
                next.put(row.group(), this.groups.style(row.group()).withSlot(loose));
            }
        }

        this.groups.set(next);

        return true;
    }

    /** The place of a loose track among the loose tracks, or -1 when it is in a group. */
    private int looseIndex(VariableTrack track)
    {
        int index = 0;

        for (VariableTrack other : this.list)
        {
            if (other == track)
            {
                return track.group.get().isEmpty() ? index : -1;
            }

            if (other.group.get().isEmpty())
            {
                index += 1;
            }
        }

        return -1;
    }

    /** Call before a loose track leaves the root: the groups after it come one slot closer. */
    private void leaveRoot(Map<String, VariableGroupNames.Style> map, VariableTrack track)
    {
        this.shiftSlots(map, this.looseIndex(track), -1);
    }

    /** Call after a track is loose (and in the list): the groups after it go one slot farther. */
    private void joinRoot(Map<String, VariableGroupNames.Style> map, VariableTrack track)
    {
        this.shiftSlots(map, this.looseIndex(track), 1);
    }

    private void shiftSlots(Map<String, VariableGroupNames.Style> map, int index, int delta)
    {
        if (index < 0)
        {
            return;
        }

        for (Map.Entry<String, VariableGroupNames.Style> entry : map.entrySet())
        {
            int slot = entry.getValue().slot();

            if (slot > index)
            {
                entry.setValue(entry.getValue().withSlot(slot + delta));
            }
        }
    }

    /** Puts a track in a group ({@code ""}: the root), keeping the groups where they are on screen. One undo step. */
    public void setTrackGroup(VariableTrack track, String group)
    {
        String clean = group == null ? "" : group;

        if (!this.list.contains(track) || clean.equals(track.group.get()))
        {
            return;
        }

        BaseValue root = this.getParent() == null ? this : this.getParent();
        Map<String, VariableGroupNames.Style> next = new LinkedHashMap<>(this.groups.get());

        root.preNotify();
        this.leaveRoot(next, track);
        track.group.set(clean);
        this.joinRoot(next, track);
        this.groups.setDirect(next);
        root.postNotify();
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
