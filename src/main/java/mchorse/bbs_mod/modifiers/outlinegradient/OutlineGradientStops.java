package mchorse.bbs_mod.modifiers.outlinegradient;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The colors of a custom gradient as the values of an outline modifier: how many it has (stored) and, for each one, its four channels and
 * its position (keyed). The Outline (Geometry) and the Outline (Visual) hold one each, so they share the ids ({@code gradient_<i>_r/g/b/a/pos},
 * counting the colors from 1), the defaults, the editing helpers and the way a style is read at a tick. Zero-UI; the owner adds the values to
 * itself through the consumer given to the constructor.
 */
public final class OutlineGradientStops
{
    /** The parts of one color of the gradient: its four channels and its position. */
    public static final String[] PARTS = {"r", "g", "b", "a", "pos"};
    private static final Pattern PARAM = Pattern.compile("gradient_([1-9]|1[0-6])_(r|g|b|a|pos)");

    /** How many colors the gradient has, from {@link OutlineGradient#MIN_STOPS} to {@link OutlineGradient#MAX_STOPS}. Stored, not keyed. */
    public final ValueInt count = new ValueInt("gradient_count", OutlineGradient.MIN_STOPS, OutlineGradient.MIN_STOPS, OutlineGradient.MAX_STOPS);
    /** The parts of each color, {@link #PARTS} per color. Animatable. */
    private final ValueFloat[] parts = new ValueFloat[OutlineGradient.MAX_STOPS * PARTS.length];

    /** @param add how the owner registers a value (its {@code add}) */
    public OutlineGradientStops(Consumer<BaseValue> add)
    {
        add.accept(this.count);

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            for (int part = 0; part < PARTS.length; part++)
            {
                /* The position is not limited (it wraps); the channels are 0 to 1 */
                float value = defaultOf(stop, part);
                ValueFloat created = part == 4 ? new ValueFloat(paramId(stop, part), value) : new ValueFloat(paramId(stop, part), value, 0F, 1F);

                this.parts[stop * PARTS.length + part] = created;
                add.accept(created);
            }
        }
    }

    /** The id of one part (an index of {@link #PARTS}) of one color of the gradient, counting the colors from 0. */
    public static String paramId(int stop, int part)
    {
        return "gradient_" + (stop + 1) + "_" + PARTS[part];
    }

    /** What a part of a color of the gradient is for a new color (the ones of a new modifier). */
    public static float defaultOf(int stop, int part)
    {
        int argb = OutlineGradient.DEFAULT_COLORS[stop];

        return part == 4 ? OutlineGradient.DEFAULT_POSITIONS[stop] : part == 3 ? 1F : (argb >> (16 - part * 8) & 255) / 255F;
    }

    /** The color (counting from 0) that a track of the gradient belongs to, or -1 for any other id. */
    public static int stopOf(String paramId)
    {
        return paramId != null && PARAM.matcher(paramId).matches() ? Integer.parseInt(paramId.substring("gradient_".length(), paramId.indexOf('_', "gradient_".length()))) - 1 : -1;
    }

    /** One stored part of one color of the gradient. */
    public ValueFloat part(int stop, int part)
    {
        return this.parts[stop * PARTS.length + part];
    }

    /** How many colors the gradient has, brought into its range. */
    public int shown()
    {
        return Math.max(OutlineGradient.MIN_STOPS, Math.min(OutlineGradient.MAX_STOPS, this.count.get()));
    }

    /** The stored color of a stop, packed ARGB. */
    public int getColor(int stop)
    {
        return pack(this.part(stop, 0).get(), this.part(stop, 1).get(), this.part(stop, 2).get(), this.part(stop, 3).get());
    }

    public void setColor(int stop, int argb)
    {
        this.part(stop, 3).set((argb >>> 24 & 255) / 255F);
        this.part(stop, 0).set((argb >> 16 & 255) / 255F);
        this.part(stop, 1).set((argb >> 8 & 255) / 255F);
        this.part(stop, 2).set((argb & 255) / 255F);
    }

    /**
     * Rearranges the stored colors: slot {@code i} takes what slot {@code sourceOf[i]} held, or its default when that is negative, and the
     * gradient has {@code newCount} colors afterwards. The keys of the tracks are the caller's, since they are not stored here.
     *
     * @param sourceOf one entry for each of the slots
     */
    public void remap(int[] sourceOf, int newCount)
    {
        float[][] before = new float[OutlineGradient.MAX_STOPS][PARTS.length];

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            for (int part = 0; part < PARTS.length; part++)
            {
                before[stop][part] = this.part(stop, part).get();
            }
        }

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int source = stop < sourceOf.length ? sourceOf[stop] : stop;

            if (source == stop)
            {
                continue;
            }

            for (int part = 0; part < PARTS.length; part++)
            {
                this.part(stop, part).set(source >= 0 && source < OutlineGradient.MAX_STOPS ? before[source][part] : defaultOf(stop, part));
            }
        }

        this.count.set(newCount);
    }

    /** The shown colors at a tick, keyed or driven by a rule of the host. */
    public List<OutlineGradient.Stop> resolve(String instanceId, ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        List<OutlineGradient.Stop> stops = new ArrayList<>();
        int shown = this.shown();

        for (int stop = 0; stop < shown; stop++)
        {
            float[] values = new float[PARTS.length];

            for (int part = 0; part < values.length; part++)
            {
                values[part] = ModifierParamResolver.resolveFloatHost(keyContext, maps, instanceId, paramId(stop, part), tick, this.part(stop, part).get());
            }

            stops.add(new OutlineGradient.Stop(pack(values[0], values[1], values[2], values[3]), values[4]));
        }

        return stops;
    }

    private static int pack(float r, float g, float b, float a)
    {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }
}
