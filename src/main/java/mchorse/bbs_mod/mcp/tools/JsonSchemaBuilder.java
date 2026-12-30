package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Describes the arguments of a tool. It writes only the part of JSON Schema that {@link JsonSchemaValidator} checks.
 * What it adds is required, unless {@link #optional()} comes before.
 */
public final class JsonSchemaBuilder
{
    private final JsonObject properties = new JsonObject();
    private final JsonArray required = new JsonArray();
    private boolean optional;

    /** Everything that is added from here on can be left out */
    public JsonSchemaBuilder optional()
    {
        this.optional = true;

        return this;
    }

    public JsonSchemaBuilder string(String name, String description)
    {
        return this.add(name, type("string", description));
    }

    public JsonSchemaBuilder choice(String name, String description, List<String> values)
    {
        JsonObject schema = type("string", description);
        JsonArray options = new JsonArray();

        values.forEach(options::add);
        schema.add("enum", options);

        return this.add(name, schema);
    }

    public JsonSchemaBuilder bool(String name, String description)
    {
        return this.add(name, type("boolean", description));
    }

    public JsonSchemaBuilder integer(String name, String description, long min, long max)
    {
        JsonObject schema = type("integer", description);

        schema.addProperty("minimum", min);
        schema.addProperty("maximum", max);

        return this.add(name, schema);
    }

    public JsonSchemaBuilder number(String name, String description)
    {
        return this.add(name, type("number", description));
    }

    /** Any JSON value: the data of BBS, whose shape depends on what it is for */
    public JsonSchemaBuilder data(String name, String description)
    {
        JsonObject schema = new JsonObject();

        schema.addProperty("description", description);

        return this.add(name, schema);
    }

    public JsonSchemaBuilder strings(String name, String description)
    {
        return this.list(name, description, type("string", null));
    }

    public JsonSchemaBuilder objects(String name, String description, JsonSchemaBuilder item)
    {
        return this.list(name, description, item.build());
    }

    public JsonObject build()
    {
        JsonObject schema = type("object", null);

        schema.add("properties", this.properties.deepCopy());
        schema.add("required", this.required.deepCopy());
        schema.addProperty("additionalProperties", false);

        return schema;
    }

    private JsonSchemaBuilder list(String name, String description, JsonObject items)
    {
        JsonObject schema = type("array", description);

        schema.add("items", items);

        return this.add(name, schema);
    }

    private JsonSchemaBuilder add(String name, JsonObject schema)
    {
        this.properties.add(name, schema);

        if (!this.optional)
        {
            this.required.add(name);
        }

        return this;
    }

    private static JsonObject type(String type, String description)
    {
        JsonObject schema = new JsonObject();

        schema.addProperty("type", type);

        if (description != null)
        {
            schema.addProperty("description", description);
        }

        return schema;
    }
}
