package mchorse.bbs_mod.film.markers;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueList;

import java.util.Comparator;
import java.util.function.Consumer;

/** The markers of a film, kept in the order of their ticks. Every change is one step to undo. */
public final class FilmMarkers extends ValueList<FilmMarker>
{
    public FilmMarkers(String id)
    {
        super(id);
    }

    @Override
    protected FilmMarker create(String id)
    {
        return new FilmMarker(id);
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        this.arrange();
    }

    /** A film saved without markers must leave none behind when it is loaded over another one. */
    public void clearIfAbsent(BaseType ownerData)
    {
        if (ownerData != null && ownerData.isMap() && !ownerData.asMap().has(this.getId()))
        {
            this.list.clear();
        }
    }

    public FilmMarker addMarker(int tick, String name, int color)
    {
        FilmMarker marker = new FilmMarker("");

        marker.tick.set(tick);
        marker.name.set(name);
        marker.color.set(color);

        BaseValue.edit(this, (markers) ->
        {
            markers.add(marker);
            markers.arrange();
        });

        return marker;
    }

    /** @param consumer changes the values without notifying, the whole change is told once */
    public void editMarker(FilmMarker marker, Consumer<FilmMarker> consumer)
    {
        /* By what it says and not by the object: an undo makes the markers again */
        int index = this.list.indexOf(marker);

        if (index < 0)
        {
            return;
        }

        BaseValue.edit(this, (markers) ->
        {
            consumer.accept(markers.list.get(index));
            markers.arrange();
        });
    }

    public void removeMarker(FilmMarker marker)
    {
        int index = this.list.indexOf(marker);

        if (index < 0)
        {
            return;
        }

        BaseValue.edit(this, (markers) ->
        {
            markers.list.remove(index);
            markers.sync();
        });
    }

    /** The first marker at that tick, or null. */
    public FilmMarker getAt(int tick)
    {
        for (FilmMarker marker : this.list)
        {
            if (marker.tick.get() == tick)
            {
                return marker;
            }
        }

        return null;
    }

    /** The tick of the next marker, or the same tick when there is none. */
    public int findNextTick(int tick)
    {
        for (FilmMarker marker : this.list)
        {
            if (marker.tick.get() > tick)
            {
                return marker.tick.get();
            }
        }

        return tick;
    }

    /** The tick of the previous marker, or the same tick when there is none. */
    public int findPreviousTick(int tick)
    {
        int previous = tick;

        for (FilmMarker marker : this.list)
        {
            if (marker.tick.get() >= tick)
            {
                break;
            }

            previous = marker.tick.get();
        }

        return previous;
    }

    private void arrange()
    {
        this.list.sort(Comparator.comparingInt((marker) -> marker.tick.get()));
        this.sync();
    }
}
