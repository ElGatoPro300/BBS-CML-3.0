package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Swimming, gliding, riding and flying: BBS FS keeps each one in a channel of the replay, with the lean of the body and the ticks
 * of the elytra; 3.0 keeps them in the tracks of the player animation.
 */
public final class FsPlayerStateMigrator
{
    /** How long a swing of the arm takes, as in the game. */
    private static final int SWING = 6;

    /** The channels that are on or off, and the track each one becomes. */
    private static final Map<String, String> STATES = new LinkedHashMap<>();

    static
    {
        STATES.put("swimming", "action_swimming");
        STATES.put("gliding", "action_elytra");
        STATES.put("riding", "action_riding");
        STATES.put("flying", "action_creative_flying");
    }

    private FsPlayerStateMigrator()
    {}

    public static void migrate(MapType keyframes, ListType actions, MigrationContext context)
    {
        Map<String, KeyframeChannel<Double>> states = new LinkedHashMap<>();
        MapType leaning = keyframes.getMap("leaning");
        MapType roll = keyframes.getMap("roll");
        boolean used = isUsed(leaning) || isUsed(roll);
        float last = Math.max(FsChannels.lastTick(leaning), FsChannels.lastTick(roll));

        for (String id : STATES.keySet())
        {
            MapType channel = keyframes.getMap(id);

            used |= isUsed(channel);
            last = Math.max(last, FsChannels.lastTick(channel));
            states.put(id, FsChannels.numbers(channel));
            keyframes.remove(id);
        }

        keyframes.remove("leaning");
        keyframes.remove("roll");

        /* The replay has one of these states nowhere: with no track of them, 3.0 animates it as it always did */
        if (!used)
        {
            return;
        }

        int length = (int) Math.ceil(last);

        for (Map.Entry<String, String> state : STATES.entrySet())
        {
            MapType track = FsChannels.create("double");

            for (int tick = 0; tick <= length; tick++)
            {
                FsChannels.hold(track, tick, new DoubleType(isOn(states.get(state.getKey()), tick) ? 1D : 0D));
            }

            keyframes.put(state.getValue(), track);
        }

        MapType pose = FsChannels.create("string");
        MapType lean = FsChannels.create("float");
        MapType flight = FsChannels.create("integer");
        KeyframeChannel<Double> leaningChannel = FsChannels.numbers(leaning);
        KeyframeChannel<Double> rollChannel = FsChannels.numbers(roll);

        for (int tick = 0; tick <= length; tick++)
        {
            boolean gliding = isOn(states.get("gliding"), tick);

            FsChannels.hold(pose, tick, new StringType(gliding ? "FALL_FLYING" : isOn(states.get("swimming"), tick) ? "SWIMMING" : "STANDING"));
            FsChannels.hold(lean, tick, new DoubleType(leaningChannel.interpolate(tick, 0D)));
            FsChannels.hold(flight, tick, new IntType(rollChannel.interpolate(tick, 0D).intValue()));
        }

        keyframes.put("player_pose", pose);
        keyframes.put("player_lean", lean);
        keyframes.put("player_flight_ticks", flight);
        swings(keyframes, actions);
    }

    /** With tracks of the player animation the swings come from them too, not from the swipe clips. */
    private static void swings(MapType keyframes, ListType actions)
    {
        Set<Integer> ticks = new HashSet<>();
        int last = 0;

        for (BaseType action : actions)
        {
            if (action instanceof MapType clip && clip.getString("type").equals("bbs:swipe") && clip.getBool("enabled", true))
            {
                int start = clip.getInt("tick");

                for (int tick = start; tick < start + SWING; tick++)
                {
                    ticks.add(tick);
                }

                last = Math.max(last, start + SWING);
            }
        }

        if (ticks.isEmpty())
        {
            return;
        }

        MapType attack = FsChannels.create("double");

        for (int tick = 0; tick <= last; tick++)
        {
            FsChannels.hold(attack, tick, new DoubleType(ticks.contains(tick) ? 1D : 0D));
        }

        keyframes.put("action_attack", attack);
    }

    private static boolean isOn(KeyframeChannel<Double> channel, int tick)
    {
        return channel.interpolate(tick, 0D) > 0D;
    }

    private static boolean isUsed(MapType channel)
    {
        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map && map.getDouble("value") != 0D)
            {
                return true;
            }
        }

        return false;
    }
}
