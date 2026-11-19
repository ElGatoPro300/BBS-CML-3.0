package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.data.types.MapType;

import java.util.UUID;

/**
 * Known server participant record displayed in the manager player column.
 */
public class PlayerRecord
{
    public UUID id;
    public String name = "";
    public long firstSeen;
    public long lastSeen;
    public long lastAction;
    public boolean everEdited;
    public boolean op;
    public boolean online;
    public boolean offline;
    public int bbsLevel;
    public String bbsGrants;
    public boolean groupHeader;

    public static PlayerRecord fromData(MapType map)
    {
        PlayerRecord record = new PlayerRecord();

        if (map == null)
        {
            return record;
        }

        String id = map.getString("id");

        if (id != null && !id.isEmpty())
        {
            try
            {
                record.id = UUID.fromString(id);
            }
            catch (IllegalArgumentException ignored)
            {}
        }

        record.name = map.getString("name");
        record.firstSeen = map.getLong("first");
        record.lastSeen = map.getLong("last");
        record.lastAction = map.getLong("lastAction");
        record.everEdited = map.getBool("edited");
        record.op = map.getBool("isOp");
        record.online = map.getBool("online");
        record.offline = map.getBool("offline");
        record.bbsLevel = map.getInt("bbsop");
        record.bbsGrants = map.has("bbsopGrants") ? map.getString("bbsopGrants") : null;

        return record;
    }

    public PlayerRecord()
    {}

    public PlayerRecord(UUID id, String name, long time)
    {
        this.id = id;
        this.name = name == null ? "" : name;
        this.firstSeen = time;
        this.lastSeen = time;
    }

    public MapType toData()
    {
        MapType map = new MapType();

        map.putString("id", this.id == null ? "" : this.id.toString());
        map.putString("name", this.name);
        map.putLong("first", this.firstSeen);
        map.putLong("last", this.lastSeen);
        map.putLong("lastAction", this.lastAction);
        map.putBool("edited", this.everEdited);

        return map;
    }
}
