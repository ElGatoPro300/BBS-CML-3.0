package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.ArrayList;
import java.util.List;

/**
 * The movement clip of BBS 2, the only one that places the camera: a position, how far back from it the camera is and how much it
 * advances. 3.0 has a clip for a still camera, one for a dolly and one for keyframes. The components that are not active add to the
 * camera below, which in 3.0 takes clips of their own under the one with the rest.
 */
public final class Bbs2MovementMigrator
{
    private static final int ALL = 0b1111111;
    private static final int ANGLE = 3;
    private static final String[] COMPONENTS = Bbs2Additions.COMPONENTS;
    private static final double[] DEFAULTS = {0D, 0D, 0D, 0D, 0D, 0D, 70D};

    /**
     * @param below for how many ticks from its start there is another clip under this one: 0 when there only is one later, and
     *              less than that when there is none
     * @return the clips, from the bottom to the top
     */
    public static List<MapType> migrate(MapType clip, int below, MigrationContext context)
    {
        int active = clip.getInt("active", ALL) & ALL;
        List<MapType> clips = new ArrayList<>();

        if (active == ALL && !isAnimated(clip) && Bbs2Values.number(clip.get("distance"), 0D) == 0D)
        {
            clips.add(still(clip));

            return clips;
        }

        if (active != ALL && below >= 0)
        {
            clips.addAll(add(clip, active, below, context));
        }

        MapType keyframe = Bbs2Clips.create(clip, "bbs:keyframe");
        boolean used = false;

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            if ((active & 1 << i) != 0)
            {
                keyframe.put(COMPONENTS[i], channel(clip, i, context));
                used = true;
            }
        }

        MapType distance = distance(clip, context);

        if (!Bbs2Numbers.isConstant(distance, 0D))
        {
            keyframe.put("distance", distance);
            used = true;

            if (clips.size() > 0 && Bbs2Clips.hasEnvelope(clip))
            {
                context.issue("approximation", "movement.distance");
            }
        }

        if (used || clips.isEmpty())
        {
            clips.add(keyframe);
        }

        return clips;
    }

    private static boolean isAnimated(MapType clip)
    {
        boolean animated = Bbs2Values.hasTrack(clip.get("distance")) || Bbs2Values.hasTrack(clip.get("dolly"));

        for (String component : COMPONENTS)
        {
            animated |= Bbs2Values.hasTrack(clip.get(component));
        }

        return animated;
    }

    private static double value(MapType clip, int component)
    {
        return Bbs2Values.number(clip.get(COMPONENTS[component]), DEFAULTS[component]);
    }

    private static MapType channel(MapType clip, int component, MigrationContext context)
    {
        MapType channel = Bbs2Values.numbers(clip.get(COMPONENTS[component]), DEFAULTS[component], context);

        if (component >= ANGLE && component < COMPONENTS.length - 1)
        {
            Bbs2Values.reportRotationJumps(channel, COMPONENTS[component], false, context);
        }

        return channel;
    }

    private static MapType still(MapType clip)
    {
        double dolly = Bbs2Values.number(clip.get("dolly"), 0D);
        MapType result = Bbs2Clips.create(clip, dolly == 0D ? "bbs:idle" : "bbs:dolly");
        MapType position = new MapType();
        MapType point = new MapType();
        MapType angle = new MapType();

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            if (i < ANGLE)
            {
                point.putDouble(COMPONENTS[i], value(clip, i));
            }
            else
            {
                angle.putFloat(COMPONENTS[i], (float) value(clip, i));
            }
        }

        position.put("point", point);
        position.put("angle", angle);
        result.put("position", position);

        if (dolly != 0D)
        {
            result.putFloat("distance", (float) dolly);
            result.putFloat("yaw", angle.getFloat("yaw"));
            result.putFloat("pitch", angle.getFloat("pitch"));
        }

        return result;
    }

    /** How far back the camera is: the dolly goes the same way, a bit more each tick. */
    private static MapType distance(MapType clip, MigrationContext context)
    {
        int duration = Bbs2Clips.duration(clip);

        if (Bbs2Values.number(clip.get("dolly"), 0D) == 0D && !Bbs2Values.hasTrack(clip.get("dolly")))
        {
            return Bbs2Values.numbers(clip.get("distance"), 0D, context);
        }

        MapType progress = Bbs2Values.singleKeyframe("double", new DoubleType(0D));
        MapType end = progress.getList("keyframes").getMap(0).copy().asMap();

        end.putFloat("tick", duration);
        end.putDouble("value", 1D);
        progress.getList("keyframes").add(end);

        BaseType[] inputs = {clip.get("distance"), clip.get("dolly"), Bbs2Values.wrap(progress)};

        return Bbs2Numbers.combine(inputs, new double[3], duration, (values) -> values[0] + values[1] * values[2], context);
    }

    /** Clips that add the components that are not active to the camera below, for as long as there is one. */
    private static List<MapType> add(MapType clip, int active, int below, MigrationContext context)
    {
        MapType[] channels = new MapType[COMPONENTS.length];

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            channels[i] = (active & 1 << i) != 0 ? null : Bbs2Values.numbers(clip.get(COMPONENTS[i]), DEFAULTS[i], context);
        }

        List<MapType> clips = Bbs2Additions.create(clip, channels);

        if (below < Bbs2Clips.duration(clip) && !clips.isEmpty())
        {
            if (below == 0 || Bbs2Clips.hasEnvelope(clip))
            {
                context.issue("approximation", "movement.below");
            }
            else
            {
                clips.forEach((added) -> added.putInt("duration", below));
            }
        }

        return clips;
    }

    private Bbs2MovementMigrator()
    {}
}
