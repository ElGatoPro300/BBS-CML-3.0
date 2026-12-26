package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The fields of a clip as they are at any tick. */
public final class Bbs2Timeline
{
    /** The fields at the start, all of them plain values. */
    private final MapType still;
    private final List<Track> tracks = new ArrayList<>();

    public Bbs2Timeline(MapType source, MigrationContext context)
    {
        this.collect(source, new ArrayList<>(), context);
        this.still = source.copy().asMap();
        /* An animation that ends up in the tracks is not lost, so nothing of this is worth a report */
        Bbs2Values.flatten(this.still, new MigrationContext());
    }

    public boolean isAnimated()
    {
        return !this.tracks.isEmpty();
    }

    /** The ticks at which the fields have to be looked at. */
    public Set<Float> ticks(int duration)
    {
        return FsChannels.ticks(0, duration, this.tracks.stream().map(Track::channel).toList());
    }

    public MapType still()
    {
        return this.still.copy().asMap();
    }

    public MapType at(float tick)
    {
        MapType result = this.still();

        for (Track track : this.tracks)
        {
            MapType map = result;

            for (String key : track.path)
            {
                map = map.getMap(key);
            }

            map.put(track.field, track.sample(tick));
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private void collect(MapType map, List<String> path, MigrationContext context)
    {
        for (Map.Entry<String, BaseType> entry : map)
        {
            if (Bbs2Values.hasTrack(entry.getValue()))
            {
                MapType data = Bbs2Values.track(entry.getValue()).copy().asMap();
                IKeyframeFactory<Object> factory = KeyframeFactories.FACTORIES.get(data.getString("type"));

                if (factory == null)
                {
                    context.issue("archived_field", entry.getKey() + ".animation");

                    continue;
                }

                KeyframeChannel<Object> channel = new KeyframeChannel<>("", factory);

                Bbs2Values.normalizeChannel(data, context);
                channel.fromData(data);
                this.tracks.add(new Track(new ArrayList<>(path), entry.getKey(), channel));
            }
            else if (entry.getValue() instanceof MapType inner && !Bbs2Values.isAnimated(inner))
            {
                List<String> child = new ArrayList<>(path);

                child.add(entry.getKey());
                this.collect(inner, child, context);
            }
        }
    }

    private record Track(List<String> path, String field, KeyframeChannel<Object> channel)
    {
        private BaseType sample(float tick)
        {
            return this.channel.getFactory().toData(this.channel.interpolate(tick));
        }
    }
}
