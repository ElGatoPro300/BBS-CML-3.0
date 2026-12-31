package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.Map;

/** Checks the arguments of a call against a schema of {@link JsonSchemaBuilder}. */
public final class JsonSchemaValidator
{
    /** @return what is wrong, for the model to read, or null when nothing is */
    public static String validate(JsonObject schema, JsonElement value)
    {
        return validate(schema, value, "arguments");
    }

    private static String validate(JsonObject schema, JsonElement value, String path)
    {
        if (!schema.has("type"))
        {
            return null;
        }

        String type = schema.get("type").getAsString();

        if (!matches(type, value))
        {
            return path + " must be of type " + type;
        }

        return switch (type)
        {
            case "object" -> validateObject(schema, value.getAsJsonObject(), path);
            case "array" -> validateArray(schema, value.getAsJsonArray(), path);
            case "string" -> validateChoice(schema, value, path);
            case "integer", "number" -> validateRange(schema, value.getAsBigDecimal(), path);
            default -> null;
        };
    }

    private static boolean matches(String type, JsonElement value)
    {
        return switch (type)
        {
            case "object" -> value.isJsonObject();
            case "array" -> value.isJsonArray();
            case "string" -> value instanceof JsonPrimitive primitive && primitive.isString();
            case "boolean" -> value instanceof JsonPrimitive primitive && primitive.isBoolean();
            case "number" -> readNumber(value) != null;
            case "integer" -> isInteger(readNumber(value));
            default -> throw new IllegalStateException("Unknown type in a schema: " + type);
        };
    }

    /** @return null when it is not a number, as the ones that the lenient reader lets through and JSON does not have */
    private static BigDecimal readNumber(JsonElement value)
    {
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber())
        {
            return null;
        }

        try
        {
            return primitive.getAsBigDecimal();
        }
        catch (NumberFormatException exception)
        {
            return null;
        }
    }

    private static boolean isInteger(BigDecimal number)
    {
        /* The first comparison keeps a huge exponent from being written out digit by digit */
        return number != null && Math.abs((long) number.precision() - number.scale()) < 32L
            && number.stripTrailingZeros().scale() <= 0;
    }

    private static String validateObject(JsonObject schema, JsonObject value, String path)
    {
        JsonObject properties = schema.getAsJsonObject("properties");

        for (JsonElement name : schema.getAsJsonArray("required"))
        {
            if (!value.has(name.getAsString()))
            {
                return path + "." + name.getAsString() + " is missing";
            }
        }

        for (Map.Entry<String, JsonElement> entry : value.entrySet())
        {
            JsonElement property = properties.get(entry.getKey());

            if (property == null)
            {
                return path + "." + entry.getKey() + " is not known; it can have " + properties.keySet();
            }

            String problem = validate(property.getAsJsonObject(), entry.getValue(), path + "." + entry.getKey());

            if (problem != null)
            {
                return problem;
            }
        }

        return null;
    }

    private static String validateArray(JsonObject schema, JsonArray value, String path)
    {
        JsonObject items = schema.getAsJsonObject("items");

        for (int i = 0; i < value.size(); i++)
        {
            String problem = validate(items, value.get(i), path + "[" + i + "]");

            if (problem != null)
            {
                return problem;
            }
        }

        return null;
    }

    private static String validateChoice(JsonObject schema, JsonElement value, String path)
    {
        JsonArray options = schema.getAsJsonArray("enum");

        return options == null || options.contains(value) ? null : path + " must be one of " + options;
    }

    private static String validateRange(JsonObject schema, BigDecimal value, String path)
    {
        if (!schema.has("minimum"))
        {
            return null;
        }

        BigDecimal min = schema.get("minimum").getAsBigDecimal();
        BigDecimal max = schema.get("maximum").getAsBigDecimal();

        return value.compareTo(min) < 0 || value.compareTo(max) > 0 ? path + " must be from " + min + " to " + max : null;
    }

    private JsonSchemaValidator()
    {}
}
