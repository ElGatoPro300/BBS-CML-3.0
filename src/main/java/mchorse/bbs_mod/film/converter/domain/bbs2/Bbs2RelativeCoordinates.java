package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Set;

/**
 * Applies BBS 2 film-level {@code relative_coordinates} to every world position in the converted film: replay positions, camera
 * positions, {@code look} block points and block/drop action clips. Offsets on {@code orbit}, {@code tracker} and additive
 * camera clips are intentionally left untouched.
 */
public final class Bbs2RelativeCoordinates
{
    private static final Set<String> POSITION_ACTIONS = Set.of(
        "bbs:place_block", "bbs:break_block", "bbs:interact_block", "bbs:attack_block", "bbs:item_drop", "bbs:drop_item"
    );

    private Bbs2RelativeCoordinates()
    {}

    /** Reads {@code relative_coordinates} from {@code film}, removes it, and shifts all world positions when non-zero. */
    public static void apply(MapType film, MigrationContext context)
    {
        if (!film.has("relative_coordinates"))
        {
            return;
        }

        double[] offset = read(film.get("relative_coordinates"));

        film.remove("relative_coordinates");

        if (offset[0] == 0D && offset[1] == 0D && offset[2] == 0D)
        {
            return;
        }

        context.issue("archived_field", "relative_coordinates");
        shiftReplays(film.getList("replays"), offset);
        shiftCamera(film.getList("camera"), offset);
    }

    private static void shiftReplays(ListType replays, double[] offset)
    {
        for (BaseType entry : replays)
        {
            if (!(entry instanceof MapType replay))
            {
                continue;
            }

            if (replay.get("keyframes") instanceof MapType keyframes)
            {
                shiftChannel(keyframes.get("x"), offset[0]);
                shiftChannel(keyframes.get("y"), offset[1]);
                shiftChannel(keyframes.get("z"), offset[2]);
            }

            for (BaseType actionEntry : replay.getList("actions"))
            {
                if (actionEntry instanceof MapType action && POSITION_ACTIONS.contains(action.getString("type")))
                {
                    shiftAction(action, offset);
                }
            }
        }
    }

    private static void shiftAction(MapType action, double[] offset)
    {
        if (action.has("x") && action.has("y") && action.has("z"))
        {
            action.putDouble("x", action.getDouble("x") + offset[0]);
            action.putDouble("y", action.getDouble("y") + offset[1]);
            action.putDouble("z", action.getDouble("z") + offset[2]);
        }

        if (action.get("pos") instanceof MapType pos)
        {
            shiftPoint(pos, offset);
        }
    }

    private static void shiftCamera(ListType clips, double[] offset)
    {
        for (BaseType entry : clips)
        {
            if (!(entry instanceof MapType clip))
            {
                continue;
            }

            String type = clip.getString("type");

            if (type.equals("bbs:idle") || type.equals("bbs:dolly"))
            {
                if (clip.get("position") instanceof MapType pos && pos.get("point") instanceof MapType point)
                {
                    shiftPoint(point, offset);
                }
            }
            else if (type.equals("bbs:keyframe") && !clip.getBool("additive"))
            {
                shiftChannel(clip.get("x"), offset[0]);
                shiftChannel(clip.get("y"), offset[1]);
                shiftChannel(clip.get("z"), offset[2]);
            }
            else if (type.equals("bbs:path"))
            {
                for (BaseType pointEntry : clip.getList("points"))
                {
                    if (pointEntry instanceof MapType pos && pos.get("point") instanceof MapType point)
                    {
                        shiftPoint(point, offset);
                    }
                }
            }
            else if (type.equals("bbs:look") && clip.getBool("atBlock") && clip.get("block") instanceof MapType block)
            {
                shiftPoint(block, offset);
            }
        }
    }

    private static void shiftPoint(MapType point, double[] offset)
    {
        point.putDouble("x", point.getDouble("x") + offset[0]);
        point.putDouble("y", point.getDouble("y") + offset[1]);
        point.putDouble("z", point.getDouble("z") + offset[2]);
    }

    private static void shiftChannel(BaseType data, double delta)
    {
        if (delta == 0D || !(data instanceof MapType channel))
        {
            return;
        }

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.get("value") != null && key.get("value").isNumeric())
            {
                key.putDouble("value", key.getDouble("value") + delta);
            }
        }
    }

    private static double[] read(BaseType data)
    {
        if (data instanceof MapType map)
        {
            return new double[] {map.getDouble("x"), map.getDouble("y"), map.getDouble("z")};
        }

        if (data instanceof ListType list && list.size() >= 3)
        {
            return new double[] {list.getDouble(0), list.getDouble(1), list.getDouble(2)};
        }

        return new double[] {0D, 0D, 0D};
    }
}
