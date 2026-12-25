package mchorse.bbs_mod.film;

import mchorse.bbs_mod.camera.values.ValuePosition;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;

/** A place to look at the scene from that was saved with the film. It never affects the video. */
public final class FilmView extends ValueGroup
{
    public final ValueString name = new ValueString("name", "");
    public final ValuePosition position = new ValuePosition("position");

    public FilmView(String id)
    {
        super(id);

        this.add(this.name);
        this.add(this.position);
    }
}
