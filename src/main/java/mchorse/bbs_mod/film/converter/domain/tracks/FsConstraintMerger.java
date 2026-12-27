package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The tracks of the limits of each bone as the only one a form has in 3.0, with the limits of all of its bones. */
public final class FsConstraintMerger
{
    private static final String TYPE = "bone_constraints";
    private static final String VALUE = "value";

    private FsConstraintMerger()
    {}

    /** @param bones the track of each bone, none of them empty */
    public static MapType merge(Map<String, MapType> bones, MigrationContext context)
    {
        List<BaseType> timing = timing(bones.values().iterator().next());

        return bones.values().stream().allMatch((channel) -> timing(channel).equals(timing)) ? together(bones) : sampled(bones, context);
    }

    /** Everything of the keyframes but what they hold. */
    private static List<BaseType> timing(MapType channel)
    {
        return channel.getList("keyframes").elements.stream().map((key) ->
        {
            MapType copy = key.copy().asMap();

            copy.remove(VALUE);

            return (BaseType) copy;
        }).collect(Collectors.toList());
    }

    private static MapType together(Map<String, MapType> bones)
    {
        MapType result = bones.values().iterator().next().copy().asMap();
        ListType keys = result.getList("keyframes");

        result.putString("type", TYPE);

        for (int i = 0; i < keys.size(); i++)
        {
            MapType limits = new MapType();

            for (Map.Entry<String, MapType> bone : bones.entrySet())
            {
                limits.put(bone.getKey(), bone.getValue().getList("keyframes").getMap(i).getMap(VALUE).copy());
            }

            keys.getMap(i).put(VALUE, value(limits));
        }

        return result;
    }

    /** Keyframes at different ticks have no common ones, so the track gets the limits of every tick. */
    private static MapType sampled(Map<String, MapType> bones, MigrationContext context)
    {
        Map<String, KeyframeChannel<BoneConstraint>> channels = new LinkedHashMap<>();
        MapType result = FsChannels.create(TYPE);
        float first = Float.MAX_VALUE;
        float last = 0F;

        for (Map.Entry<String, MapType> bone : bones.entrySet())
        {
            KeyframeChannel<BoneConstraint> channel = FsChannels.read(bone.getValue(), KeyframeFactories.BONE_CONSTRAINT);

            channels.put(bone.getKey(), channel);
            first = Math.min(first, channel.get(0).getTick());
            last = Math.max(last, FsChannels.lastTick(bone.getValue()));
        }

        int start = (int) Math.floor(first);
        int end = (int) Math.ceil(last);

        context.baked(end - start + 1);

        for (int tick = start; tick <= end; tick++)
        {
            MapType limits = new MapType();

            for (Map.Entry<String, KeyframeChannel<BoneConstraint>> bone : channels.entrySet())
            {
                limits.put(bone.getKey(), bone.getValue().interpolate(tick).toData());
            }

            FsChannels.sample(result, tick, value(limits));
        }

        return result;
    }

    private static MapType value(MapType limits)
    {
        MapType value = new MapType();

        value.put("constraints", limits);

        return value;
    }
}
