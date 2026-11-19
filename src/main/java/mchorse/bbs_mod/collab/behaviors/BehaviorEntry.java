package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One logged action in the collaboration audit log, keeping only structured fields so clients
 * render descriptions in their own active locale.
 */
public class BehaviorEntry
{
    public long id;
    public long time;
    public UUID playerId;
    public String playerName;
    public int type;
    public int subType;
    public String target = "";
    public List<String> items = new ArrayList<>();
    public Map<String, String> extra = new LinkedHashMap<>();
    public final List<Occurrence> occurrences = new ArrayList<>();

    public static BehaviorEntry fromData(MapType map)
    {
        BehaviorEntry entry = new BehaviorEntry();

        if (map == null)
        {
            return entry;
        }

        entry.id = map.getLong("id");
        entry.time = map.getLong("time");
        entry.type = map.getInt("type");
        entry.subType = map.getInt("subType");
        entry.target = map.getString("target");

        ListType items = map.getList("items");

        if (items != null)
        {
            for (int i = 0; i < items.size(); i++)
            {
                entry.items.add(items.getString(i));
            }
        }

        ListType times = map.getList("times");

        if (times != null)
        {
            for (int i = 0; i < times.size(); i++)
            {
                MapType data = times.getMap(i);
                ListType occurrenceItems = data.getList("items");
                Occurrence occurrence = new Occurrence(data.getLong("t"), null);

                if (occurrenceItems != null)
                {
                    for (int j = 0; j < occurrenceItems.size(); j++)
                    {
                        occurrence.items.add(occurrenceItems.getString(j));
                    }
                }

                entry.occurrences.add(occurrence);
            }
        }

        MapType extra = map.getMap("extra");

        if (extra != null)
        {
            for (String key : extra.keys())
            {
                entry.extra.put(key, extra.getString(key));
            }
        }

        String pid = map.getString("pid");

        if (pid != null && !pid.isEmpty())
        {
            try
            {
                entry.playerId = UUID.fromString(pid);
            }
            catch (IllegalArgumentException ignored)
            {}
        }

        entry.playerName = map.getString("name");

        return entry;
    }

    public BehaviorEntry()
    {}

    public BehaviorEntry(long id, long time, UUID playerId, String playerName, int type, int subType, String target)
    {
        this.id = id;
        this.time = time;
        this.playerId = playerId;
        this.playerName = playerName;
        this.type = type;
        this.subType = subType;
        this.target = target == null ? "" : target;
    }

    public BehaviorType getType()
    {
        return BehaviorType.byId(this.type);
    }

    public MapType toData(boolean withIdentity)
    {
        MapType map = new MapType();

        map.putLong("id", this.id);
        map.putLong("time", this.time);
        map.putInt("type", this.type);
        map.putInt("subType", this.subType);
        map.putString("target", this.target);

        ListType items = new ListType();

        for (String item : this.items)
        {
            items.addString(item);
        }

        map.put("items", items);

        if (!this.occurrences.isEmpty())
        {
            ListType times = new ListType();

            for (Occurrence occurrence : this.occurrences)
            {
                MapType data = new MapType();
                ListType occurrenceItems = new ListType();

                data.putLong("t", occurrence.time);

                for (String item : occurrence.items)
                {
                    occurrenceItems.addString(item);
                }

                data.put("items", occurrenceItems);
                times.add(data);
            }

            map.put("times", times);
        }

        if (!this.extra.isEmpty())
        {
            MapType extra = new MapType();

            for (Map.Entry<String, String> entry : this.extra.entrySet())
            {
                extra.putString(entry.getKey(), entry.getValue());
            }

            map.put("extra", extra);
        }

        if (withIdentity)
        {
            map.putString("pid", this.playerId == null ? "" : this.playerId.toString());
            map.putString("name", this.playerName == null ? "" : this.playerName);
        }

        return map;
    }

    /**
     * One timestamped repeat inside a merged behavior entry.
     */
    public static class Occurrence
    {
        public long time;
        public List<String> items = new ArrayList<>();

        public Occurrence()
        {}

        public Occurrence(long time, List<String> items)
        {
            this.time = time;

            if (items != null)
            {
                this.items.addAll(items);
            }
        }
    }
}
