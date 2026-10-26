package mchorse.bbs_mod.film;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;

/** Persistent work attribution, independent of the game profile adapter. */
public final class FilmContributor extends ValueGroup
{
    public final ValueString uuid = new ValueString("uuid", "");
    public final ValueString name = new ValueString("name", "");
    public final ValueLong ticks = new ValueLong("ticks", 0L);

    public FilmContributor(String id)
    {
        super(id);
        this.add(this.uuid);
        this.add(this.name);
        this.add(this.ticks);
    }
}
