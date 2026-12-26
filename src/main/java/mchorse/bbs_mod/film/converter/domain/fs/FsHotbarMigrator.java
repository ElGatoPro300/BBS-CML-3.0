package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** The nine slots of a replay and the selected one, as the item of the main hand, which is what 3.0 keeps. */
public final class FsHotbarMigrator
{
    private static final int SIZE = 9;
    private static final String SLOT = "item_slot_";
    private static final String MAIN_HAND = "item_main_hand";
    private static final BaseType EMPTY = new MapType();

    private FsHotbarMigrator()
    {}

    public static void migrate(MapType keyframes, MigrationContext context)
    {
        MapType[] slots = new MapType[SIZE];
        TreeSet<Float> ticks = new TreeSet<>();
        boolean filled = false;

        for (int i = 0; i < SIZE; i++)
        {
            slots[i] = keyframes.getMap(SLOT + i);
            keyframes.remove(SLOT + i);

            for (BaseType key : slots[i].getList("keyframes"))
            {
                filled = true;

                if (key instanceof MapType map)
                {
                    ticks.add(map.getFloat("tick"));
                }
            }
        }

        /* A film from before the slots has the main hand already */
        if (!filled)
        {
            return;
        }

        KeyframeChannel<Integer> selected = FsChannels.read(keyframes.getMap("selected_slot"), KeyframeFactories.INTEGER);
        int last = (int) Math.ceil(FsChannels.lastTick(keyframes.getMap("selected_slot")));

        for (int tick = 0; tick <= last; tick++)
        {
            ticks.add((float) tick);
        }

        MapType hand = FsChannels.create("item_stack");
        List<BaseType> held = new ArrayList<>();

        for (float tick : ticks)
        {
            int slot = Math.max(0, Math.min(SIZE - 1, selected.interpolate(tick, 0)));
            BaseType item = at(slots[slot], tick);

            if (!held.contains(item))
            {
                held.add(item);
            }

            FsChannels.hold(hand, tick, item);
        }

        keyframes.put(MAIN_HAND, hand);

        for (int i = 0; i < SIZE; i++)
        {
            for (BaseType key : slots[i].getList("keyframes"))
            {
                if (key instanceof MapType map && !isEmpty(map.get("value")) && !held.contains(map.get("value")))
                {
                    context.issue("archived_field", SLOT + i);
                }
            }
        }
    }

    /** Items do not blend: the keyframe at or before the tick, or the first one before all of them. */
    private static BaseType at(MapType slot, float tick)
    {
        ListType keys = slot.getList("keyframes");
        BaseType item = null;

        for (BaseType key : keys)
        {
            if (key instanceof MapType map && (item == null || map.getFloat("tick") <= tick))
            {
                item = map.get("value");
            }
        }

        return isEmpty(item) ? EMPTY : item;
    }

    private static boolean isEmpty(BaseType item)
    {
        return !(item instanceof MapType map) || map.isEmpty() || map.getString("id").equals("minecraft:air");
    }
}
