package mchorse.bbs_mod.film.markers;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** A note at a tick of the film. It never affects the video. */
public final class FilmMarker extends ValueGroup
{
    public static final int DEFAULT_COLOR = 0xffcc44;

    /** The colors that new markers take in turns, so the ones next to each other are told apart. */
    private static final int[] COLORS = {DEFAULT_COLOR, 0x4cc3ff, 0xff6f7d, 0x7ddc6f, 0xc58bff, 0xff9a3d, 0x43d9c0, 0xff86c8};

    public final ValueInt tick = new ValueInt("tick", 0, 0, Integer.MAX_VALUE);
    public final ValueString name = new ValueString("name", "");
    /** Without alpha. */
    public final ValueInt color = new ValueInt("color", DEFAULT_COLOR).color();

    public static int getColor(int index)
    {
        return COLORS[Math.floorMod(index, COLORS.length)];
    }

    public FilmMarker(String id)
    {
        super(id);

        this.add(this.tick);
        this.add(this.name);
        this.add(this.color);
    }
}
