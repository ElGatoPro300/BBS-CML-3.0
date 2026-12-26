package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Set;

/**
 * The point of the world a film of BBS 2 is relative to. 3.0 keeps places of the world, so the point is added to every place of
 * the film, before anything else is converted.
 */
public final class Bbs2RelativeCoordinates
{
    private static final Set<String> BLOCK_ACTIONS = Set.of("place_block", "break_block", "interact_block");
    private static final Set<String> HIT_ACTIONS = Set.of("interact_block", "use_block_item");
    private static final String[] AXES = {"x", "y", "z"};
    private static final String[] HIT = {"hitX", "hitY", "hitZ"};

    public static void apply(MapType film)
    {
        MapType point = film.getMap("relative_coordinates");
        double[] offset = new double[AXES.length];
        boolean relative = false;

        for (int i = 0; i < AXES.length; i++)
        {
            offset[i] = Bbs2Values.number(point.get(AXES[i]), 0D);
            relative |= offset[i] != 0D;
        }

        film.remove("relative_coordinates");

        if (!relative)
        {
            return;
        }

        for (BaseType entry : film.getList("replays"))
        {
            if (entry instanceof MapType replay)
            {
                MapType props = replay.getMap("props");

                shift(props, offset, 0b111);
                replay.put("props", props);

                for (BaseType action : replay.getList("actions"))
                {
                    if (action instanceof MapType clip)
                    {
                        shiftAction(clip, offset);
                    }
                }
            }
        }

        for (BaseType entry : film.getList("camera"))
        {
            if (entry instanceof MapType clip)
            {
                String type = Bbs2Clips.type(clip);

                /* What a movement adds to the camera below is not a place */
                if (type.equals("movement"))
                {
                    shift(clip, offset, clip.getInt("active", 0b111));
                }
                else if (type.equals("look"))
                {
                    shift(clip, offset, 0b111);
                }
                else if (type.equals("path"))
                {
                    shiftPoints(clip.getList("points"), offset);
                }
            }
        }
    }

    private static void shiftPoints(ListType points, double[] offset)
    {
        for (BaseType point : points)
        {
            if (Bbs2Values.value(point) instanceof MapType position && position.get("point") instanceof MapType place)
            {
                shift(place, offset, 0b111);
            }
        }
    }

    private static void shiftAction(MapType clip, double[] offset)
    {
        String type = Bbs2Clips.type(clip);

        if (BLOCK_ACTIONS.contains(type))
        {
            shiftBlock(clip, offset);
        }
        else if (type.equals("drop_item") && !clip.getBool("relative"))
        {
            shift(clip, offset, 0b111);
        }

        if (HIT_ACTIONS.contains(type))
        {
            MapType hit = clip.getMap("hit");

            shiftBlock(hit, offset);

            for (int i = 0; i < HIT.length; i++)
            {
                hit.putDouble(HIT[i], hit.getDouble(HIT[i]) + offset[i]);
            }

            clip.put("hit", hit);
        }
    }

    private static void shiftBlock(MapType map, double[] offset)
    {
        for (int i = 0; i < AXES.length; i++)
        {
            map.putInt(AXES[i], (int) Math.round(Bbs2Values.number(map.get(AXES[i]), 0D) + offset[i]));
        }
    }

    /** @param axes a bit for each axis to move */
    private static void shift(MapType map, double[] offset, int axes)
    {
        for (int i = 0; i < AXES.length; i++)
        {
            if ((axes & 1 << i) == 0 || offset[i] == 0D)
            {
                continue;
            }

            BaseType data = map.get(AXES[i]);

            if (!Bbs2Values.isAnimated(data))
            {
                map.put(AXES[i], new DoubleType(Bbs2Values.number(data, 0D) + offset[i]));

                continue;
            }

            if (Bbs2Values.hasTrack(data))
            {
                for (BaseType entry : Bbs2Values.track(data).getList("keyframes"))
                {
                    if (entry instanceof MapType key)
                    {
                        key.putDouble("value", key.getDouble("value") + offset[i]);
                    }
                }
            }

            Bbs2Values.setValue(data, new DoubleType(Bbs2Values.number(data, 0D) + offset[i]));
        }
    }

    private Bbs2RelativeCoordinates()
    {}
}
