package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** Persistent window geometry, independent of the client UI framework. */
public class ValueOverlayLayouts extends ValueList<ValueOverlayLayouts.Entry>
{
    public ValueOverlayLayouts(String id)
    {
        super(id);
    }

    @Override
    protected Entry create(String id)
    {
        return new Entry(id);
    }

    public Entry find(String key)
    {
        for (Entry entry : this.list)
        {
            if (entry.key.get().equals(key))
            {
                return entry;
            }
        }

        return null;
    }

    public void remember(String key, int x, int y, int width, int height)
    {
        BaseValue.edit(this, layouts ->
        {
            Entry entry = layouts.find(key);

            if (entry == null)
            {
                entry = layouts.create(String.valueOf(layouts.list.size()));
                entry.key.set(key);
                layouts.add(entry);
            }

            /* Load all fields together before notifying the settings writer. */
            Entry geometry = new Entry(entry.getId());
            geometry.key.set(key);
            geometry.x.set(x);
            geometry.y.set(y);
            geometry.width.set(width);
            geometry.height.set(height);
            entry.fromData(geometry.toData());
        });
    }

    public static class Entry extends ValueGroup
    {
        public final ValueString key = new ValueString("key", "");
        public final ValueInt x = new ValueInt("x", 0);
        public final ValueInt y = new ValueInt("y", 0);
        public final ValueInt width = new ValueInt("width", 0, 0, 16384);
        public final ValueInt height = new ValueInt("height", 0, 0, 16384);

        public Entry(String id)
        {
            super(id);

            this.add(this.key);
            this.add(this.x);
            this.add(this.y);
            this.add(this.width);
            this.add(this.height);
        }
    }
}
