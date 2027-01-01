package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlayerStateMigrator;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.DoubleFunction;

/** Verified replay-state equivalents. Animation asset names and unrelated string data are untouched. */
public final class ActionTrackMigrator
{
    private static final String INVULNERABLE = "invulnerable";
    private static final String BLOCKING = "blocking";
    private static final String DEATH = "death_time";
    private static final String USING = "using_item";
    private static final String USE_TIME = "item_use_time";

    /** The states of the player animation, which are on or off. */
    private static final Map<String, String> STATES = new TreeMap<>(Map.of(
        "riding", "action_riding", "swimming", "action_swimming", "flying", "action_creative_flying", "fall_flying", "action_elytra",
        "crawling", "action_crawling", BLOCKING, "action_block", "sleeping", "action_sleeping", "riptide", "action_riptide",
        "active_hand", "action_using_offhand"
    ));
    private static final List<String> UNSUPPORTED = List.of("climbing", "fire", "particles", "ridden");

    private ActionTrackMigrator()
    {}

    /**
     * @param actions the action clips of the replay
     * @param actor   whether the replay is played by an actor, whose death came from its health and not from its track
     */
    public static void apply(MapType tracks, ListType actions, boolean actor, MigrationContext context)
    {
        String path = context.getPath();

        for (String unchanged : List.of("sneaking", "sprinting"))
        {
            if (tracks.get(unchanged) instanceof ListType bare)
            {
                tracks.put(unchanged, KeyframeChannelMigrator.channel(bare, "double", 1D));
            }
        }

        if (hasFrames(tracks.get(INVULNERABLE)) && isFree(tracks, INVULNERABLE, "bbs:invulnerable", path, context))
        {
            tracks.put("bbs:invulnerable", KeyframeChannelMigrator.channel(tracks.get(INVULNERABLE), "double", 1D));
            tracks.remove(INVULNERABLE);
            context.issue("action_track_mapped", INVULNERABLE + " → bbs:invulnerable");
        }

        if (states(tracks, actor, path, context))
        {
            FsPlayerStateMigrator.swings(tracks, actions);
        }

        for (String name : UNSUPPORTED)
        {
            report(tracks, name, path, context);
        }

        if (actor)
        {
            report(tracks, DEATH, path, context);
        }

        context.path(path);
    }

    /** @return whether the replay has tracks of the player animation now */
    private static boolean states(MapType tracks, boolean actor, String path, MigrationContext context)
    {
        boolean item = isUsed(tracks.get(USING)) || !hasFrames(tracks.get(USING)) && isUsed(tracks.get(USE_TIME));
        boolean death = !actor && isUsed(tracks.get(DEATH));
        boolean used = item || death || STATES.keySet().stream().anyMatch((name) -> isUsed(tracks.get(name)));

        /* A recording has every track, and the ones that are never on would only take the animation from the movement */
        if (used)
        {
            spin(tracks);

            if (item)
            {
                itemUse(tracks, context, path);
            }

            if (death)
            {
                death(tracks, context, path);
            }
        }

        for (Map.Entry<String, String> state : STATES.entrySet())
        {
            String name = state.getKey();

            if (!hasFrames(tracks.get(name)) || !isFree(tracks, name, state.getValue(), path, context))
            {
                continue;
            }

            if (isUsed(tracks.get(name)))
            {
                tracks.put(state.getValue(), held(tracks.get(name), "double", (value) -> new DoubleType(value == 0D ? 0D : 1D)));
                context.issue("action_track_mapped", name + " → " + state.getValue());
            }

            tracks.remove(name);
        }

        tracks.remove(USING);
        tracks.remove(USE_TIME);

        return used;
    }

    /** The pose under the ones that have a track of their own. */
    private static void spin(MapType tracks)
    {
        if (isUsed(tracks.get("riptide")))
        {
            tracks.put("player_pose", held(tracks.get("riptide"), "string", (value) -> new StringType(value == 0D ? "STANDING" : "SPIN_ATTACK")));
        }
        else
        {
            MapType pose = FsChannels.create("string");

            FsChannels.hold(pose, 0F, new StringType("STANDING"));
            tracks.put("player_pose", pose);
        }
    }

    /** Using an item: what the arm does comes from the item that is held, a shield too. */
    private static void itemUse(MapType tracks, MigrationContext context, String path)
    {
        KeyframeChannel<Double> using = numbers(tracks.get(hasFrames(tracks.get(USING)) ? USING : USE_TIME));
        KeyframeChannel<Double> time = numbers(tracks.get(USE_TIME));
        KeyframeChannel<Double> blocking = numbers(tracks.get(BLOCKING));
        List<KeyframeChannel<Double>> channels = List.of(using, time, blocking);
        MapType flags = FsChannels.create("integer");
        MapType ticks = FsChannels.create("integer");

        for (float tick : FsChannels.ticks(0, last(channels), channels))
        {
            boolean on = using.interpolate(tick, 0D) > 0D;

            FsChannels.hold(flags, tick, new IntType(on || blocking.interpolate(tick, 0D) != 0D ? 1 : 0));
            FsChannels.hold(ticks, tick, new IntType(on ? Math.max(0, time.interpolate(tick, 0D).intValue()) : 0));
        }

        tracks.put("player_flags", flags);
        tracks.put("player_use_ticks", ticks);

        /* The tracks of the items would decide over the item that is held */
        tracks.remove(BLOCKING);
        context.path(path + ".keyframes." + USING);
        context.issue("action_track_mapped", USING + " → player_flags");
    }

    private static void death(MapType tracks, MigrationContext context, String path)
    {
        BaseType time = tracks.get(DEATH);

        tracks.put("action_dying", held(time, "double", (value) -> new DoubleType((int) value > 0 ? 1D : 0D)));
        tracks.put("player_death_ticks", held(time, "integer", (value) -> new IntType(Math.max(0, (int) value))));
        tracks.remove(DEATH);
        context.path(path + ".keyframes." + DEATH);
        context.issue("action_track_mapped", DEATH + " → action_dying");
    }

    private static boolean isFree(MapType tracks, String source, String target, String path, MigrationContext context)
    {
        context.path(path + ".keyframes." + source);

        if (hasFrames(tracks.get(target)))
        {
            context.issue("action_track_conflict", source + " → " + target);

            return false;
        }

        return true;
    }

    private static void report(MapType tracks, String name, String path, MigrationContext context)
    {
        /* Only the particles are on by default */
        if (name.equals("particles") ? numbers(tracks.get(name)).getKeyframes().stream().anyMatch((key) -> key.getValue() == 0D) : isUsed(tracks.get(name)))
        {
            context.path(path + ".keyframes." + name);
            context.issue("action_track_unmapped", name);
        }
    }

    /** A track that says at each tick something about the value of another one, and holds it. */
    private static MapType held(BaseType source, String type, DoubleFunction<BaseType> value)
    {
        KeyframeChannel<Double> channel = numbers(source);
        MapType result = FsChannels.create(type);

        for (float tick : FsChannels.ticks(0, last(List.of(channel)), List.of(channel)))
        {
            FsChannels.hold(result, tick, value.apply(channel.interpolate(tick, 0D)));
        }

        return result;
    }

    private static int last(List<KeyframeChannel<Double>> channels)
    {
        float last = 0F;

        for (KeyframeChannel<Double> channel : channels)
        {
            last = channel.isEmpty() ? last : Math.max(last, channel.getKeyframes().get(channel.getKeyframes().size() - 1).getTick());
        }

        return (int) Math.ceil(last);
    }

    private static KeyframeChannel<Double> numbers(BaseType source)
    {
        return FsChannels.numbers(hasFrames(source) ? KeyframeChannelMigrator.channel(source, "double", 1D) : new MapType());
    }

    private static boolean isUsed(BaseType source)
    {
        return numbers(source).getKeyframes().stream().anyMatch((key) -> key.getValue() != 0D);
    }

    private static boolean hasFrames(BaseType data)
    {
        return data instanceof ListType list ? !list.isEmpty()
            : data instanceof MapType map && !map.getList("keyframes").isEmpty();
    }
}
