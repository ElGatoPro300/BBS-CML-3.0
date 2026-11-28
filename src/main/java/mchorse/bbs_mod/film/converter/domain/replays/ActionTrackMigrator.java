package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Map;
import java.util.Set;

/** Verified replay-state equivalents. Animation asset names and unrelated string data are untouched. */
public final class ActionTrackMigrator
{
    private static final Map<String, String> CHANNELS = Map.ofEntries(
        Map.entry("riding", "action_riding"), Map.entry("swimming", "action_swimming"),
        Map.entry("flying", "action_creative_flying"), Map.entry("fall_flying", "action_elytra"),
        Map.entry("crawling", "action_crawling"), Map.entry("blocking", "action_block"),
        Map.entry("sleeping", "action_sleeping"), Map.entry("riptide", "action_riptide"),
        Map.entry("active_hand", "action_using_offhand"), Map.entry("invulnerable", "bbs:invulnerable"));
    private static final Set<String> UNSUPPORTED = Set.of("climbing", "death_time", "using_item", "item_use_time", "fire", "particles", "ridden");

    private ActionTrackMigrator()
    {}

    public static void apply(MapType tracks, MigrationContext context)
    {
        String path = context.getPath();
        for (String unchanged : Set.of("sneaking", "sprinting"))
        {
            if (tracks.get(unchanged) instanceof ListType bare)
                tracks.put(unchanged, KeyframeChannelMigrator.channel(bare, "double", 1D));
        }
        for (Map.Entry<String, String> entry : CHANNELS.entrySet())
        {
            String source = entry.getKey();
            String target = entry.getValue();
            if (!tracks.has(source)) continue;
            context.path(path + ".keyframes." + source);
            if (!hasFrames(tracks.get(source))) continue;
            if (tracks.has(target) && hasFrames(tracks.get(target)))
            {
                context.issue("action_track_conflict", source + " → " + target);
                continue;
            }
            tracks.put(target, KeyframeChannelMigrator.channel(tracks.get(source), "double", 1D));
            tracks.remove(source);
            context.issue("action_track_mapped", source + " → " + target);
        }
        for (String name : UNSUPPORTED)
        {
            if (tracks.has(name) && hasFrames(tracks.get(name)))
            {
                context.path(path + ".keyframes." + name);
                context.issue("action_track_unmapped", name);
            }
        }
        context.path(path);
    }

    private static boolean hasFrames(BaseType data)
    {
        return data instanceof ListType list ? !list.isEmpty()
            : data instanceof MapType map && !map.getList("keyframes").isEmpty();
    }
}
