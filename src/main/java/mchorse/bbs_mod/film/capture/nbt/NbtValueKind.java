package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.data.types.ShortType;
import mchorse.bbs_mod.data.types.StringType;

/**
 * The kind of value an NBT key holds, kept next to a track so the value written back is of the same NBT type
 * (a byte stays a byte). Byte, short and int share one plain Java value ({@link Integer}); a compound, a list
 * or an array is {@link #COMPLEX} and is held as one string in the data notation of the project.
 */
public enum NbtValueKind
{
    BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, STRING, COMPLEX;

    /** The payload of a value that has none: zero, or the empty string, as the kind holds it. */
    public Object defaultPayload()
    {
        switch (this)
        {
            case LONG:
                return 0L;
            case FLOAT:
                return 0F;
            case DOUBLE:
                return 0D;
            case STRING:
            case COMPLEX:
                return "";
            default:
                return 0;
        }
    }

    /** The kind of an NBT value; anything that is not a number or a string is complex. */
    public static NbtValueKind of(BaseType type)
    {
        if (type instanceof ByteType)
        {
            return BYTE;
        }
        else if (type instanceof ShortType)
        {
            return SHORT;
        }
        else if (type instanceof IntType)
        {
            return INT;
        }
        else if (type instanceof LongType)
        {
            return LONG;
        }
        else if (type instanceof FloatType)
        {
            return FLOAT;
        }
        else if (type instanceof DoubleType)
        {
            return DOUBLE;
        }
        else if (type instanceof StringType)
        {
            return STRING;
        }

        return COMPLEX;
    }

    /** The plain Java value of an NBT value: what a keyframe of a track holds. */
    public static Object toValue(BaseType type)
    {
        switch (of(type))
        {
            case BYTE:
            case SHORT:
            case INT:
                return ((NumericType) type).intValue();
            case LONG:
                return ((NumericType) type).longValue();
            case FLOAT:
                return ((NumericType) type).floatValue();
            case DOUBLE:
                return ((NumericType) type).doubleValue();
            case STRING:
                return ((StringType) type).value;
            default:
                return DataToString.toString(type);
        }
    }

    /**
     * The NBT value of a plain Java value, of this kind; {@code null} when the value cannot be one (a
     * complex string that does not parse, or a value that is not a number for a numeric kind).
     */
    public BaseType toType(Object value)
    {
        if (value == null)
        {
            return null;
        }

        if (this == STRING)
        {
            return new StringType(value.toString());
        }

        if (this == COMPLEX)
        {
            return DataToString.fromString(value.toString());
        }

        if (!(value instanceof Number number))
        {
            return null;
        }

        switch (this)
        {
            case BYTE:
                return new ByteType((byte) number.intValue());
            case SHORT:
                return new ShortType((short) number.intValue());
            case INT:
                return new IntType(number.intValue());
            case LONG:
                return new LongType(number.longValue());
            case FLOAT:
                return new FloatType(number.floatValue());
            default:
                return new DoubleType(number.doubleValue());
        }
    }
}
