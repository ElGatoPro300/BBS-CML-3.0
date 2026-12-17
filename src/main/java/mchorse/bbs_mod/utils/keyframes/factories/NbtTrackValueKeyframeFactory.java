package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * The keyframes of the track of an NBT key: each holds whether the key is present and its value (see
 * {@link NbtTrackValue}). Between two keyframes that are both present and hold a number of the same kind the value
 * is interpolated as the number factories do (the whole numbers through {@link NumericCut}); in any other case the
 * first keyframe holds, as a state does.
 */
public class NbtTrackValueKeyframeFactory implements IKeyframeFactory<NbtTrackValue>
{
    @Override
    public NbtTrackValue fromData(BaseType data)
    {
        if (!data.isMap())
        {
            return createDefault();
        }

        MapType map = data.asMap();
        NbtValueKind kind = kindOf(map.getString("kind", NbtValueKind.INT.name()));
        BaseType value = map.get("value");

        return new NbtTrackValue(map.getBool("on", true), kind, value == null ? kind.defaultPayload() : payloadOf(kind, value));
    }

    @Override
    public BaseType toData(NbtTrackValue value)
    {
        MapType map = new MapType();

        map.putBool("on", value.enabled());
        map.putString("kind", value.kind().name());
        map.put("value", dataOf(value));

        return map;
    }

    @Override
    public NbtTrackValue createEmpty()
    {
        return createDefault();
    }

    @Override
    public NbtTrackValue copy(NbtTrackValue value)
    {
        return value;
    }

    @Override
    public NbtTrackValue interpolate(NbtTrackValue preA, NbtTrackValue a, NbtTrackValue b, NbtTrackValue postB, IInterp interpolation, float x)
    {
        if (!a.sameNumberAs(b))
        {
            return a;
        }

        double result = interpolation.interpolate(number(preA, a), number(a, a), number(b, a), number(postB, a), x);

        switch (a.kind())
        {
            case FLOAT:
                return new NbtTrackValue(true, a.kind(), (float) result);
            case DOUBLE:
                return new NbtTrackValue(true, a.kind(), result);
            case LONG:
                return new NbtTrackValue(true, a.kind(), NumericCut.toLong(result));
            default:
                return new NbtTrackValue(true, a.kind(), NumericCut.toInt(result));
        }
    }

    @Override
    public double getY(NbtTrackValue value)
    {
        return value.payload() instanceof Number number ? number.doubleValue() : 0D;
    }

    private static NbtTrackValue createDefault()
    {
        return new NbtTrackValue(true, NbtValueKind.INT, 0);
    }

    private static NbtValueKind kindOf(String name)
    {
        try
        {
            return NbtValueKind.valueOf(name);
        }
        catch (IllegalArgumentException exception)
        {
            return NbtValueKind.INT;
        }
    }

    /** The number of a value for the interpolation: its own when it has the kind of the reference, else the reference's. */
    private static double number(NbtTrackValue value, NbtTrackValue reference)
    {
        NbtTrackValue use = value != null && value.kind() == reference.kind() && value.payload() instanceof Number ? value : reference;

        return ((Number) use.payload()).doubleValue();
    }

    private static Object payloadOf(NbtValueKind kind, BaseType value)
    {
        if (kind == NbtValueKind.STRING || kind == NbtValueKind.COMPLEX)
        {
            return value instanceof StringType string ? string.value : value.toString();
        }

        if (!(value instanceof NumericType number))
        {
            return kind.defaultPayload();
        }

        switch (kind)
        {
            case LONG:
                return number.longValue();
            case FLOAT:
                return number.floatValue();
            case DOUBLE:
                return number.doubleValue();
            default:
                return number.intValue();
        }
    }

    private static BaseType dataOf(NbtTrackValue value)
    {
        Object payload = value.payload();

        switch (value.kind())
        {
            case LONG:
                return new LongType(((Number) payload).longValue());
            case FLOAT:
                return new FloatType(((Number) payload).floatValue());
            case DOUBLE:
                return new DoubleType(((Number) payload).doubleValue());
            case STRING:
            case COMPLEX:
                return new StringType(payload.toString());
            default:
                return new IntType(((Number) payload).intValue());
        }
    }
}
