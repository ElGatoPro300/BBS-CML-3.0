package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;

/** Owns the complete native file so geometry edits preserve animations and extension data. */
public final class ModelGeometryDocument extends ValueGroup
{
    public final ValueOpaque file;
    public final ValueOpaque names;
    private long revision;

    public ModelGeometryDocument(String id, MapType source)
    {
        super(id);
        this.file = new ValueOpaque("file", source);
        this.add(this.file);
        MapType names = new MapType();
        for (String bone : source.getMap("model").getMap("groups").keys())
        {
            names.putString(bone, bone);
        }
        this.names = new ValueOpaque("names", names);
        this.add(this.names);
        ModelGeometryCommands.validate(source);
    }

    public MapType source()
    {
        return this.file.toData().asMap();
    }

    public MapType groups()
    {
        return this.source().getMap("model").getMap("groups");
    }

    public void replace(MapType source)
    {
        ModelGeometryCommands.validate(source);
        this.file.fromData(source);
        this.revision++;
    }

    public void renamed(String from, String to)
    {
        MapType names = this.names.toData().asMap();
        for (String key : names.keys())
        {
            if (from.equals(names.getString(key)))
            {
                names.putString(key, to);
            }
        }
        this.names.fromData(names);
    }

    public void restore(MapType snapshot)
    {
        this.replace(snapshot.getMap("file"));
        this.names.fromData(snapshot.getMap("names"));
    }

    public long revision()
    {
        return this.revision;
    }
}
