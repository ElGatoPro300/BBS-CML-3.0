package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * A colour parameter of a modifier kept as four floats ({@code <prefix>r}, {@code g}, {@code b}, {@code a}, each keyed on its own)
 * and read as one packed ARGB: the colour of a Glint, of an outline, of a face or a stop of a gradient. Pure Java.
 */
public final class ModifierColor
{
    private ModifierColor()
    {}

    /** Packs four channels from 0 to 1 (clamped, rounded) into ARGB. */
    public static int pack(float r, float g, float b, float a)
    {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    /** The stored colour of four values, packed. */
    public static int pack(ValueFloat r, ValueFloat g, ValueFloat b, ValueFloat a)
    {
        return pack(r.get(), g.get(), b.get(), a.get());
    }

    /** Stores a packed ARGB colour into four values. */
    public static void set(int argb, ValueFloat r, ValueFloat g, ValueFloat b, ValueFloat a)
    {
        a.set(alpha(argb));
        r.set(red(argb));
        g.set(green(argb));
        b.set(blue(argb));
    }

    public static float red(int argb)
    {
        return (argb >> 16 & 255) / 255F;
    }

    public static float green(int argb)
    {
        return (argb >> 8 & 255) / 255F;
    }

    public static float blue(int argb)
    {
        return (argb & 255) / 255F;
    }

    public static float alpha(int argb)
    {
        return (argb >>> 24 & 255) / 255F;
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }
}
