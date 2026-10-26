package mchorse.bbs_mod.film;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** Per-document render size; zero preserves the defaults of older films. */
public final class FilmResolution extends ValueGroup
{
    public final ValueInt width = new ValueInt("width", 0, 0, 8096);
    public final ValueInt height = new ValueInt("height", 0, 0, 8096);

    public static int normalize(int value)
    {
        int bounded = Math.max(2, Math.min(8096, value));
        return bounded + bounded % 2;
    }

    public FilmResolution()
    {
        super("resolution");
        this.add(this.width);
        this.add(this.height);
    }

    public boolean isConfigured()
    {
        return this.width.get() >= 2 && this.height.get() >= 2;
    }

    public int resolveWidth(int fallback)
    {
        return normalize(this.isConfigured() ? this.width.get() : fallback);
    }

    public int resolveHeight(int fallback)
    {
        return normalize(this.isConfigured() ? this.height.get() : fallback);
    }

    public void set(int width, int height)
    {
        this.width.set(normalize(width));
        this.height.set(normalize(height));
    }
}
