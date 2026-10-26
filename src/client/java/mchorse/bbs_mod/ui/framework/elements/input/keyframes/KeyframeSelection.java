package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class KeyframeSelection
{
    /** Keys of one column can differ by float noise: a key this close to the tick counts as on it. */
    private static final float TICK_EPSILON = 0.001F;

    private static final List<Integer> tmpIndices = new ArrayList<>();

    private KeyframeChannel channel;
    private Set<Integer> selected = new LinkedHashSet<>();

    public KeyframeSelection(KeyframeChannel channel)
    {
        this.channel = channel;
    }

    public boolean hasAny()
    {
        return !this.selected.isEmpty();
    }

    public boolean has(int index)
    {
        return this.selected.contains(index);
    }

    public boolean has(Keyframe keyframe)
    {
        return this.selected.contains(this.channel.getKeyframes().indexOf(keyframe));
    }

    public void all()
    {
        this.selected.clear();

        for (int i = 0, c = this.channel.getKeyframes().size(); i < c; i++)
        {
            this.selected.add(i);
        }
    }

    public void after(float tick, int direction)
    {
        this.selected.clear();

        List keyframes = this.channel.getKeyframes();

        if (direction < 0)
        {
            for (int i = 0; i < keyframes.size(); i++)
            {
                Keyframe keyframe = (Keyframe) keyframes.get(i);

                if (keyframe.getTick() > tick + TICK_EPSILON) return;

                this.selected.add(i);
            }
        }
        else
        {
            for (int i = keyframes.size() - 1; i >= 0; i--)
            {
                Keyframe keyframe = (Keyframe) keyframes.get(i);

                if (keyframe.getTick() < tick - TICK_EPSILON) return;

                this.selected.add(i);
            }
        }
    }

    public void clear()
    {
        this.selected.clear();
    }

    public void add(int i)
    {
        this.selected.add(i);
    }

    public void add(Keyframe keyframe)
    {
        /* Identity match — equals() can collide when two keys share a tick. */
        List keyframes = this.channel.getKeyframes();

        for (int i = 0; i < keyframes.size(); i++)
        {
            if (keyframes.get(i) == keyframe)
            {
                this.add(i);

                return;
            }
        }
    }

    public void addAll(Collection<Integer> selected)
    {
        this.selected.addAll(selected);
    }

    public void remove(int index)
    {
        this.selected.remove(index);
    }

    public void removeSelected()
    {
        this.removeSelected(true);
    }

    /**
     * @param notify when false, channel mutate without Value notify (batch
     *               inside {@code cacheKeyframes}/{@code submitKeyframes}).
     */
    public void removeSelected(boolean notify)
    {
        tmpIndices.clear();
        tmpIndices.addAll(this.selected);
        tmpIndices.sort(Comparator.reverseOrder());

        for (Integer index : tmpIndices)
        {
            this.channel.remove(index, notify);
        }

        this.selected.clear();
    }

    public Keyframe getFirst()
    {
        for (Integer integer : this.selected)
        {
            return this.channel.get(integer);
        }

        return null;
    }

    /**
     * Snapshot of selected keyframes. Must return a fresh list: callers (and
     * nested listeners during move notify) may call {@code getSelected()} again
     * while iterating — a shared mutable buffer caused ConcurrentModificationException.
     */
    public List<Keyframe> getSelected()
    {
        List<Keyframe> out = new ArrayList<>(this.selected.size());

        for (Integer index : this.selected)
        {
            Keyframe keyframe = this.channel.get(index);

            if (keyframe != null)
            {
                out.add(keyframe);
            }
        }

        return out;
    }

    public Collection<Integer> getIndices()
    {
        return Collections.unmodifiableSet(this.selected);
    }
}
