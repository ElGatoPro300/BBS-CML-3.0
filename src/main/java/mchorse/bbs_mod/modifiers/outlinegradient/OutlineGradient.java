package mchorse.bbs_mod.modifiers.outlinegradient;

import java.util.ArrayList;
import java.util.List;

/**
 * The colors of an outline in the Gradient mode: the colors with their positions, and the transform that takes a point of the form to the
 * coordinate the colors are laid along. The coordinate is measured along the local Y of the gradient, in the height of the form (0 at the
 * bottom, 1 at the top with no transform), so the direction is chosen by the rotation; it repeats beyond 0 and 1, and the last color blends
 * into the first. Zero-UI.
 *
 * @param stops the colors, sorted by position (at least two); a position is taken modulo 1, since the colors repeat
 * @param tx    the translation of the gradient, in the height of the form (the three axes)
 * @param rx    the rotation, in degrees (the three axes)
 * @param px    the pivot of the rotation, in blocks (the three axes)
 * @param cycles how many times the colors repeat over the height of the form (1: once)
 * @param inherited whether the gradient comes from the modifier of an ancestor form (the layer of a body part that the modifier of its owner reaches): it is laid along the height of the owner
 *                  form, not of the form it is drawn on, so it runs on from the base to the body parts
 */
public record OutlineGradient(List<Stop> stops, float tx, float ty, float tz, float rx, float ry, float rz, float px, float py, float pz, float cycles, boolean inherited)
{
    /** The most colors a gradient has. */
    public static final int MAX_STOPS = 16;
    /** The range of how many times the colors repeat over the height of the form: 0 is no repeat at all (one color), and the top is a limit of the stripes. */
    public static final float MIN_CYCLES = 0F;
    public static final float MAX_CYCLES = 100F;
    /** The fewest: a gradient between two colors. */
    public static final int MIN_STOPS = 2;
    /** The colors a new gradient gives to its first, second, ... color. */
    public static final int[] DEFAULT_COLORS = {
        0xFF00E5FF, 0xFFFF00E5, 0xFFFFE500, 0xFF00FF66, 0xFFFF7A00, 0xFF3D5AFF, 0xFFFF6EC7, 0xFFFFFFFF,
        0xFF7CFC00, 0xFFFF3B3B, 0xFF00BFFF, 0xFFFFB347, 0xFFB388FF, 0xFF00FF9D, 0xFFFFD1DC, 0xFF8A8A8A
    };
    /** Where they lie by default: each one halves the gap left by the ones before, so any count of 2, 4, 8 or 16 is even. */
    public static final float[] DEFAULT_POSITIONS = {
        0F, 0.5F, 0.25F, 0.75F, 0.125F, 0.625F, 0.375F, 0.875F,
        0.0625F, 0.5625F, 0.3125F, 0.8125F, 0.1875F, 0.6875F, 0.4375F, 0.9375F
    };

    /** A gradient of the first two default colors, not moved. */
    public static final OutlineGradient DEFAULT = of(
        List.of(new Stop(DEFAULT_COLORS[0], DEFAULT_POSITIONS[0]), new Stop(DEFAULT_COLORS[1], DEFAULT_POSITIONS[1])),
        0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F
    );

    /** One color of the gradient: packed ARGB at a position (0 to 1 along the coordinate of the gradient). */
    public record Stop(int argb, float position)
    {}

    public OutlineGradient
    {
        stops = List.copyOf(stops);
    }

    /**
     * A gradient with every number brought into its range: the positions are finite and between 0 and 1, the colors are sorted by position
     * and there are between {@link #MIN_STOPS} and {@link #MAX_STOPS} of them (fewer is the default colors, more are dropped), and a
     * non-finite number of the transform is 0.
     */
    public static OutlineGradient of(List<Stop> stops, float tx, float ty, float tz, float rx, float ry, float rz, float px, float py, float pz)
    {
        return of(stops, tx, ty, tz, rx, ry, rz, px, py, pz, 1F);
    }

    /** The same with how many times the colors repeat over the height of the form (between 0.1 and 10; anything else is 1). */
    public static OutlineGradient of(List<Stop> stops, float tx, float ty, float tz, float rx, float ry, float rz, float px, float py, float pz, float cycles)
    {
        List<Stop> sorted = new ArrayList<>();

        if (stops != null)
        {
            for (Stop stop : stops.subList(0, Math.min(stops.size(), MAX_STOPS)))
            {
                /* The colors repeat, so a position past the ends is the same one inside them; 1 itself stays at the end of the cycle */
                float position = !Float.isFinite(stop.position()) ? 0F : stop.position() >= 0F && stop.position() <= 1F ? stop.position() : stop.position() - (float) Math.floor(stop.position());

                sorted.add(new Stop(stop.argb(), position));
            }
        }

        if (sorted.size() < MIN_STOPS)
        {
            sorted.clear();
            sorted.add(new Stop(DEFAULT_COLORS[0], DEFAULT_POSITIONS[0]));
            sorted.add(new Stop(DEFAULT_COLORS[1], DEFAULT_POSITIONS[1]));
        }

        sorted.sort((a, b) -> Float.compare(a.position(), b.position()));

        return new OutlineGradient(sorted, finite(tx), finite(ty), finite(tz), finite(rx), finite(ry), finite(rz), finite(px), finite(py), finite(pz), Float.isFinite(cycles) ? Math.max(MIN_CYCLES, Math.min(MAX_CYCLES, cycles)) : 1F, false);
    }

    /** The color with its alpha multiplied by an opacity; a non-finite opacity leaves it unchanged. */
    public static int fade(int argb, float opacity)
    {
        float factor = Float.isFinite(opacity) ? Math.max(0F, Math.min(1F, opacity)) : 1F;
        int alpha = Math.round((argb >>> 24) * factor);

        return alpha << 24 | argb & 0xFFFFFF;
    }

    private static float finite(float value)
    {
        return Float.isFinite(value) ? value : 0F;
    }

    /** The color a layer that cannot show the gradient (the program of a shader pack) takes: the first one by position. */
    public int firstColor()
    {
        return this.stops.get(0).argb();
    }

    /** The same gradient with every alpha multiplied by an opacity: the outline of a copy that is fading. */
    public OutlineGradient withOpacity(float opacity)
    {
        List<Stop> faded = new ArrayList<>();

        for (Stop stop : this.stops)
        {
            faded.add(new Stop(fade(stop.argb(), opacity), stop.position()));
        }

        return new OutlineGradient(faded, this.tx, this.ty, this.tz, this.rx, this.ry, this.rz, this.px, this.py, this.pz, this.cycles, this.inherited);
    }

    /** The same gradient laid along the height of the owner form (see {@code inherited}). */
    public OutlineGradient asInherited()
    {
        return this.inherited ? this : new OutlineGradient(this.stops, this.tx, this.ty, this.tz, this.rx, this.ry, this.rz, this.px, this.py, this.pz, this.cycles, true);
    }

    /** Whether some color of the gradient can be seen. */
    public boolean isVisible()
    {
        for (Stop stop : this.stops)
        {
            if ((stop.argb() >>> 24) > 0)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * The color at a coordinate: the coordinate repeats, and between the last color and the first (the gap that the loop closes) the two blend.
     * The reference of what the shader does, which also colors the vertices when no shader can.
     */
    public int colorAt(float t)
    {
        float wrapped = t - (float) Math.floor(t);
        Stop first = this.stops.get(0);
        Stop last = this.stops.get(this.stops.size() - 1);

        if (wrapped <= first.position())
        {
            return blend(last.argb(), first.argb(), span(last.position() - 1F, first.position(), wrapped));
        }

        if (wrapped >= last.position())
        {
            return blend(last.argb(), first.argb(), span(last.position(), first.position() + 1F, wrapped));
        }

        for (int i = 1; i < this.stops.size(); i++)
        {
            Stop next = this.stops.get(i);

            if (wrapped <= next.position())
            {
                Stop previous = this.stops.get(i - 1);

                return blend(previous.argb(), next.argb(), span(previous.position(), next.position(), wrapped));
            }
        }

        return last.argb();
    }

    /** Where a value lies between two others, 0 to 1; 0 when they coincide. */
    private static float span(float from, float to, float value)
    {
        return to - from <= 1.0E-6F ? 0F : Math.max(0F, Math.min(1F, (value - from) / (to - from)));
    }

    private static int blend(int a, int b, float amount)
    {
        int result = 0;

        for (int shift = 0; shift < 32; shift += 8)
        {
            float from = (a >>> shift) & 255;
            float to = (b >>> shift) & 255;

            result |= Math.round(from + (to - from) * amount) << shift;
        }

        return result;
    }
}
