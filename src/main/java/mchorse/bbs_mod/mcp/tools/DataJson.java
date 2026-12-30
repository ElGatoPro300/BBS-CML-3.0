package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteArrayType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntArrayType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.ShortArrayType;
import mchorse.bbs_mod.data.types.ShortType;
import mchorse.bbs_mod.data.types.StringType;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Turns the data of BBS into JSON and back.
 *
 * <p>JSON has one kind of number and no typed arrays, and BBS tells its types apart when it reads some values. That is
 * why the way back takes the data that is there now: what is written gets its types where it fits in them.</p>
 */
public final class DataJson
{
    /** Deeper than any data of BBS, and far from where the stack ends */
    private static final int MAX_DEPTH = 200;

    /* To JSON */

    public static JsonElement toJson(BaseType data)
    {
        if (data instanceof MapType map)
        {
            JsonObject object = new JsonObject();

            map.elements.forEach((key, value) -> object.add(key, toJson(value)));

            return object;
        }
        else if (data instanceof ListType list)
        {
            JsonArray array = new JsonArray();

            list.elements.forEach((value) -> array.add(toJson(value)));

            return array;
        }
        else if (data instanceof StringType string)
        {
            return new JsonPrimitive(string.value);
        }
        else if (data instanceof FloatType number)
        {
            return Float.isFinite(number.value) ? new JsonPrimitive(number.value) : new JsonPrimitive(String.valueOf(number.value));
        }
        else if (data instanceof DoubleType number)
        {
            return Double.isFinite(number.value) ? new JsonPrimitive(number.value) : new JsonPrimitive(String.valueOf(number.value));
        }
        else if (data != null && data.isNumeric())
        {
            return new JsonPrimitive(data.asNumeric().longValue());
        }

        return arrayToJson(data);
    }

    private static JsonArray arrayToJson(BaseType data)
    {
        JsonArray array = new JsonArray();

        if (data instanceof ByteArrayType bytes)
        {
            for (byte value : bytes.value)
            {
                array.add(value);
            }
        }
        else if (data instanceof ShortArrayType shorts)
        {
            for (short value : shorts.value)
            {
                array.add(value);
            }
        }
        else if (data instanceof IntArrayType ints)
        {
            for (int value : ints.value)
            {
                array.add(value);
            }
        }
        else
        {
            throw new IllegalArgumentException("There is no JSON for " + data);
        }

        return array;
    }

    /* From JSON */

    /**
     * @param current the data that this one replaces, or null when there is none
     * @throws IllegalArgumentException when the JSON holds something that BBS has no data for
     */
    public static BaseType toData(JsonElement json, BaseType current)
    {
        return toData(json, current, 0);
    }

    private static BaseType toData(JsonElement json, BaseType current, int depth)
    {
        if (depth > MAX_DEPTH)
        {
            throw new IllegalArgumentException("The data is nested too deep");
        }

        if (json instanceof JsonObject object)
        {
            return mapToData(object, current instanceof MapType map ? map : new MapType(), depth);
        }
        else if (json instanceof JsonArray array)
        {
            return arrayToData(array, current, depth);
        }
        else if (json instanceof JsonPrimitive primitive)
        {
            return primitiveToData(primitive, current);
        }

        throw new IllegalArgumentException("null is not a value: leave it out instead");
    }

    private static MapType mapToData(JsonObject object, MapType current, int depth)
    {
        MapType map = new MapType(false);

        for (Map.Entry<String, JsonElement> entry : object.entrySet())
        {
            map.put(entry.getKey(), toData(entry.getValue(), current.get(entry.getKey()), depth + 1));
        }

        return map;
    }

    private static BaseType arrayToData(JsonArray array, BaseType current, int depth)
    {
        if (current instanceof ByteArrayType)
        {
            byte[] bytes = new byte[array.size()];

            for (int i = 0; i < bytes.length; i++)
            {
                bytes[i] = (byte) readInteger(array.get(i), Byte.MIN_VALUE, Byte.MAX_VALUE);
            }

            return new ByteArrayType(bytes);
        }
        else if (current instanceof ShortArrayType)
        {
            short[] shorts = new short[array.size()];

            for (int i = 0; i < shorts.length; i++)
            {
                shorts[i] = (short) readInteger(array.get(i), Short.MIN_VALUE, Short.MAX_VALUE);
            }

            return new ShortArrayType(shorts);
        }
        else if (current instanceof IntArrayType)
        {
            int[] ints = new int[array.size()];

            for (int i = 0; i < ints.length; i++)
            {
                ints[i] = (int) readInteger(array.get(i), Integer.MIN_VALUE, Integer.MAX_VALUE);
            }

            return new IntArrayType(ints);
        }

        ListType list = new ListType();
        ListType previous = current instanceof ListType currentList ? currentList : new ListType();

        for (int i = 0; i < array.size(); i++)
        {
            /* What is added to a list looks like the last thing it had */
            int index = Math.min(i, previous.size() - 1);

            list.add(toData(array.get(i), index < 0 ? null : previous.get(index), depth + 1));
        }

        return list;
    }

    private static BaseType primitiveToData(JsonPrimitive primitive, BaseType current)
    {
        if (primitive.isBoolean())
        {
            return new ByteType(primitive.getAsBoolean());
        }

        if (primitive.isString())
        {
            BaseType number = nonFiniteToData(primitive.getAsString(), current);

            return number == null ? new StringType(primitive.getAsString()) : number;
        }

        BigDecimal number = readNumber(primitive);

        if (current instanceof FloatType)
        {
            float value = number.floatValue();

            return Float.isFinite(value) ? new FloatType(value) : new DoubleType(readDouble(number));
        }
        else if (current instanceof DoubleType)
        {
            return new DoubleType(readDouble(number));
        }

        return integerToData(number, current);
    }

    private static BaseType integerToData(BigDecimal number, BaseType current)
    {
        double approximate = readDouble(number);

        if (Math.abs(approximate) > Long.MAX_VALUE || approximate != Math.rint(approximate))
        {
            return new DoubleType(approximate);
        }

        long value;

        try
        {
            value = number.longValueExact();
        }
        catch (ArithmeticException exception)
        {
            return new DoubleType(approximate);
        }

        if (current instanceof ByteType && value == (byte) value)
        {
            return new ByteType((byte) value);
        }
        else if (current instanceof ShortType && value == (short) value)
        {
            return new ShortType((short) value);
        }
        else if (current instanceof LongType || value != (int) value)
        {
            return new LongType(value);
        }

        return new IntType((int) value);
    }

    /** The numbers that JSON cannot write come as text, and only where there is a number now */
    private static BaseType nonFiniteToData(String text, BaseType current)
    {
        if (!text.equals("NaN") && !text.equals("Infinity") && !text.equals("-Infinity"))
        {
            return null;
        }

        if (current instanceof FloatType)
        {
            return new FloatType(Float.parseFloat(text));
        }

        return current instanceof DoubleType ? new DoubleType(Double.parseDouble(text)) : null;
    }

    private static long readInteger(JsonElement json, long min, long max)
    {
        if (json instanceof JsonPrimitive primitive && primitive.isNumber())
        {
            double value = readDouble(readNumber(primitive));

            if (value == Math.rint(value) && value >= min && value <= max)
            {
                return (long) value;
            }
        }

        throw new IllegalArgumentException(json + " is not a whole number from " + min + " to " + max);
    }

    private static double readDouble(BigDecimal number)
    {
        double value = number.doubleValue();

        if (!Double.isFinite(value))
        {
            throw new IllegalArgumentException("The number is too large: " + number);
        }

        return value;
    }

    private static BigDecimal readNumber(JsonPrimitive primitive)
    {
        try
        {
            return primitive.getAsBigDecimal();
        }
        catch (NumberFormatException exception)
        {
            throw new IllegalArgumentException("Not a number of JSON: " + primitive.getAsString());
        }
    }

    private DataJson()
    {}
}
