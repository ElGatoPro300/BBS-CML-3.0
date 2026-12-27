package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToDoubleFunction;

/** Numbers of 3.0 that come from one or more fields of BBS 2, any of which can be animated. */
public final class Bbs2Numbers
{
    private static final double[] PROBES = {-3D, 0.37D, 2D, 40D};
    /** A tick so small that no frame falls before it but the first one. */
    private static final float INSTANT = 0.01F;
    private static final double TOLERANCE = 1.0E-6D;
    private static final String[] VALUE_HANDLES = {"ly", "ry"};

    /** The formula, with everything but the animated fields in place. */
    private final ToDoubleFunction<double[]> formula;
    private final double[] values;
    private final List<KeyframeChannel<Double>> tracks = new ArrayList<>();

    /**
     * Calculates a number of 3.0. When only one field is animated and it just gets scaled and moved, its keyframes are kept;
     * otherwise the number is written tick by tick.
     *
     * @param inputs    the fields, {@code null} for the ones that are missing
     * @param fallbacks what the missing ones are worth
     * @param duration  how long the clip lasts
     */
    public static MapType combine(BaseType[] inputs, double[] fallbacks, int duration, ToDoubleFunction<double[]> formula, MigrationContext context)
    {
        Bbs2Numbers numbers = new Bbs2Numbers(inputs.length, formula);
        MapType single = null;
        int animated = -1;
        int count = 0;

        for (int i = 0; i < inputs.length; i++)
        {
            numbers.values[i] = Bbs2Values.number(inputs[i], fallbacks[i]);
            numbers.tracks.add(null);

            if (Bbs2Values.hasTrack(inputs[i]))
            {
                single = Bbs2Values.toChannel(inputs[i], "double", context);
                numbers.tracks.set(i, FsChannels.numbers(single));
                animated = i;
                count += 1;
            }
        }

        if (count == 0)
        {
            return Bbs2Values.singleKeyframe("double", new DoubleType(formula.applyAsDouble(numbers.values)));
        }

        if (count == 1 && numbers.isLinear(animated))
        {
            double offset = numbers.probe(animated, 0D);

            return scale(single, numbers.probe(animated, 1D) - offset, offset);
        }

        return numbers.sample(duration, context);
    }

    /** Multiplies the values of a channel and moves them; the curves keep their shape. */
    public static MapType scale(MapType channel, double factor, double offset)
    {
        MapType copy = channel.copy().asMap();

        if (factor == 1D && offset == 0D)
        {
            return copy;
        }

        for (BaseType entry : copy.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                key.putDouble("value", key.getDouble("value") * factor + offset);

                for (String handle : VALUE_HANDLES)
                {
                    if (key.has(handle))
                    {
                        key.putFloat(handle, (float) (key.getFloat(handle) * factor));
                    }
                }
            }
        }

        return copy;
    }

    /**
     * The same channel for a clip that only adds what changes since its start: worth nothing at the very first instant, so all of it
     * counts as a change.
     */
    public static MapType fromNothing(MapType channel, int duration)
    {
        MapType result = FsChannels.create("double");
        ListType source = channel.getList("keyframes");
        ListType keys = result.getList("keyframes");
        double start = Bbs2Values.sample(channel, 0F);
        float first = source.isEmpty() ? 0F : source.getMap(0).getFloat("tick");

        if (start == 0D)
        {
            return channel;
        }

        FsChannels.hold(result, 0F, new DoubleType(0D));

        if (first < 0F)
        {
            KeyframeChannel<Double> numbers = FsChannels.numbers(channel);

            for (int tick = 0; tick <= duration; tick++)
            {
                MapType key = new MapType();

                key.putFloat("tick", tick == 0 ? INSTANT : tick);
                key.putDouble("value", numbers.interpolate(tick, 0D));
                keys.add(key);
            }

            return result;
        }

        if (first > INSTANT)
        {
            FsChannels.hold(result, INSTANT, new DoubleType(start));
        }

        for (BaseType entry : source)
        {
            if (entry instanceof MapType key)
            {
                key.putFloat("tick", Math.max(INSTANT, key.getFloat("tick")));
                keys.add(key);
            }
        }

        return result;
    }

    /** Whether a channel says the same number all the time. */
    public static boolean isConstant(MapType channel, double value)
    {
        ListType keys = channel.getList("keyframes");

        for (BaseType entry : keys)
        {
            if (entry instanceof MapType key && (Math.abs(key.getDouble("value") - value) > TOLERANCE || key.getFloat("ly") != 0F || key.getFloat("ry") != 0F))
            {
                return false;
            }
        }

        return true;
    }

    private Bbs2Numbers(int size, ToDoubleFunction<double[]> formula)
    {
        this.formula = formula;
        this.values = new double[size];
    }

    private double probe(int index, double value)
    {
        double[] values = this.values.clone();

        values[index] = value;

        return this.formula.applyAsDouble(values);
    }

    private boolean isLinear(int index)
    {
        double offset = this.probe(index, 0D);
        double factor = this.probe(index, 1D) - offset;

        for (double probe : PROBES)
        {
            double expected = offset + factor * probe;

            /* Not a number is never close to anything */
            if (!(Math.abs(this.probe(index, probe) - expected) <= TOLERANCE * Math.max(1D, Math.abs(expected))))
            {
                return false;
            }
        }

        return true;
    }

    private MapType sample(int duration, MigrationContext context)
    {
        MapType channel = FsChannels.create("double");

        for (float tick : FsChannels.ticks(0, duration, this.tracks.stream().filter(Objects::nonNull).toList()))
        {
            double[] values = this.values.clone();

            for (int i = 0; i < values.length; i++)
            {
                values[i] = this.tracks.get(i) == null ? values[i] : this.tracks.get(i).interpolate(tick, values[i]);
            }

            FsChannels.sample(channel, tick, new DoubleType(this.formula.applyAsDouble(values)));
        }

        context.baked(channel.getList("keyframes").size());

        return channel;
    }
}
