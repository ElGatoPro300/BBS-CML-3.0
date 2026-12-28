package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The interpolations that the users of CML 2 drew and saved next to their presets. 3.0 only has its own ones, so the keyframes that
 * use one of them get the ones between it and the next, tick by tick.
 */
public final class CustomCurveSampler
{
    private static final float END = 0.01F;

    private final KeyframeChannel<Double> curve;
    private final boolean continuous;

    /** Replaces the custom interpolations of every track of some data, in place. */
    public static void apply(BaseType data, MigrationContext context)
    {
        if (!context.curves().isEmpty())
        {
            walk(data, false, context);
        }
    }

    /**
     * @param color whether the keyframes of a list hold colors
     */
    private static void walk(BaseType data, boolean color, MigrationContext context)
    {
        if (data instanceof MapType map)
        {
            for (Map.Entry<String, BaseType> entry : map)
            {
                walk(entry.getValue(), map.getString("type").equals("color"), context);
            }
        }
        else if (data instanceof ListType list)
        {
            for (BaseType element : list)
            {
                walk(element, false, context);
            }

            if (!list.isEmpty() && list.get(0) instanceof MapType key && key.has("tick") && key.has("value"))
            {
                keys(list, color, context);
            }
        }
    }

    private static void keys(ListType keys, boolean color, MigrationContext context)
    {
        ListType source = keys.copy().asList();
        ListType result = new ListType();
        boolean sampled = false;

        for (int i = 0; i < source.size(); i++)
        {
            MapType key = source.getMap(i);
            String id = InterpolationMigration.id(key.get("interp"));
            MapType curve = Interpolations.MAP.containsKey(id) ? null : context.curves().get(id);

            if (curve == null)
            {
                result.add(key);

                continue;
            }

            sampled = true;
            key.putString("interp", Interpolations.LINEAR.getKey());

            if (i + 1 < source.size())
            {
                new CustomCurveSampler(curve).segment(source, i, color, result);
            }
            else
            {
                result.add(key);
            }
        }

        if (sampled)
        {
            context.baked(result.size());
            keys.elements.clear();
            keys.elements.addAll(result.elements);
        }
    }

    private CustomCurveSampler(MapType data)
    {
        this.curve = FsChannels.numbers(data.getMap("channel"));
        this.continuous = data.getBool("continuous");
    }

    /** Writes a keyframe and the ones that go to the next one. */
    private void segment(ListType keys, int index, boolean color, ListType result)
    {
        MapType a = keys.getMap(index);
        MapType b = keys.getMap(index + 1);
        BaseType before = keys.getMap(Math.max(0, index - 1)).get("value");
        BaseType after = keys.getMap(Math.min(keys.size() - 1, index + 2)).get("value");
        float start = a.getFloat("tick");
        float end = b.getFloat("tick");
        float length = a.getFloat("duration") > 0F ? a.getFloat("duration") : end - start;
        Set<Float> ticks = new TreeSet<>();

        ticks.add(start);

        for (int tick = (int) Math.floor(start) + 1; tick < end; tick++)
        {
            ticks.add((float) tick);
        }

        /* A curve does not have to arrive to the next value */
        if (Math.abs(this.at(1F) - 1D) > 1.0E-4D && end - END > start)
        {
            ticks.add(end - END);
        }

        a.remove("duration");

        for (float tick : ticks)
        {
            MapType key = tick == start ? a.copy().asMap() : new MapType();
            float x = length <= 0F ? 1F : Math.min(1F, (tick - start) / length);

            key.putFloat("tick", tick);
            key.putString("interp", Interpolations.LINEAR.getKey());
            key.put("value", this.mix(before, a.get("value"), b.get("value"), after, this.at(x), color, ""));
            result.add(key);
        }
    }

    private double at(float x)
    {
        return this.curve.interpolate(x, (double) x);
    }

    private BaseType mix(BaseType before, BaseType a, BaseType b, BaseType after, double x, boolean color, String field)
    {
        if (a instanceof MapType || a == null && b instanceof MapType)
        {
            return this.maps(before, a, b, after, x);
        }

        if (a instanceof ListType || a == null && b instanceof ListType)
        {
            ListType result = new ListType();
            int size = a instanceof ListType list ? list.size() : ((ListType) b).size();

            for (int i = 0; i < size; i++)
            {
                result.add(this.mix(at(before, i), at(a, i), at(b, i), at(after, i), x, color, field));
            }

            return result;
        }

        BaseType sample = a == null ? b : a;

        /* A text and a flag stay until the next keyframe */
        if (sample == null || !sample.isNumeric() || sample instanceof ByteType)
        {
            return sample == null ? new MapType() : sample.copy();
        }

        if (color || field.toLowerCase().contains("color"))
        {
            return this.color(before, sample, b == null ? sample : b, after, x);
        }

        double neutral = field.equals("s") || field.startsWith("scale") ? 1D : 0D;
        double value = this.number(number(before, neutral), number(a, neutral), number(b, neutral), number(after, neutral), x);

        return sample instanceof IntType ? new IntType((int) Math.round(value))
            : sample instanceof FloatType ? new FloatType((float) value) : new DoubleType(value);
    }

    private MapType maps(BaseType before, BaseType a, BaseType b, BaseType after, double x)
    {
        MapType result = new MapType();
        Set<String> fields = new TreeSet<>();

        for (BaseType value : new BaseType[] {a, b})
        {
            if (value instanceof MapType map)
            {
                fields.addAll(map.keys());
            }
        }

        for (String field : fields)
        {
            result.put(field, this.mix(at(before, field), at(a, field), at(b, field), at(after, field), x, false, field));
        }

        return result;
    }

    private IntType color(BaseType before, BaseType a, BaseType b, BaseType after, double x)
    {
        int color = 0;

        for (int shift = 0; shift < 32; shift += 8)
        {
            double value = this.number(component(before == null ? a : before, shift), component(a, shift), component(b, shift), component(after == null ? b : after, shift), x);

            color |= (int) Math.round(Math.min(255D, Math.max(0D, value))) << shift;
        }

        return new IntType(color);
    }

    private double number(double before, double a, double b, double after, double x)
    {
        return this.continuous ? Lerps.cubicHermite(before, a, b, after, x) : a + (b - a) * x;
    }

    private static double component(BaseType color, int shift)
    {
        return color.isNumeric() ? color.asNumeric().intValue() >>> shift & 255 : 0D;
    }

    private static double number(BaseType value, double fallback)
    {
        return value != null && value.isNumeric() ? value.asNumeric().doubleValue() : fallback;
    }

    private static BaseType at(BaseType list, int index)
    {
        return list instanceof ListType values && index < values.size() ? values.get(index) : null;
    }

    private static BaseType at(BaseType map, String key)
    {
        return map instanceof MapType values ? values.get(key) : null;
    }
}
