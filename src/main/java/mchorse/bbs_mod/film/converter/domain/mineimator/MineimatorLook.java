package mchorse.bbs_mod.film.converter.domain.mineimator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * What the state of a character or of a special block (its variant, its saddle, the color of its wool...) does to its model.
 *
 * @param file the model, or {@code ""}
 * @param textures of each part, and the one of the whole model at {@code ""}
 * @param shapeTextures of each shape, by its description, as the next two
 * @param parts the ones that are not shown
 * @param pattern the kind of thing with patterns that it is, or {@code ""}
 */
public record MineimatorLook(
    String file, Map<String, String> textures, Map<String, String> shapeTextures, Set<String> parts, Set<String> shapes,
    Map<String, String> colors, String pattern)
{
    private static final String TEXTURE = "texture";
    private static final String SIZE = "texture_size";
    private static final String COLOR = "color_blend";

    /** @param entry what the installation says of the model */
    public static MineimatorLook of(JsonObject entry, Map<String, String> state)
    {
        MineimatorLook look = new MineimatorLook("", new HashMap<>(), new HashMap<>(), new HashSet<>(), new HashSet<>(), new HashMap<>(), "").add(entry);
        JsonObject states = MineimatorProjectReader.object(entry, "states");

        /* When two of them say the same, the last one by its name wins */
        for (Map.Entry<String, String> value : new TreeMap<>(state).entrySet())
        {
            for (JsonElement option : MineimatorProjectReader.array(states, value.getKey()))
            {
                if (option.isJsonObject() && MineimatorProjectReader.string(option.getAsJsonObject(), "value", "").equals(value.getValue()))
                {
                    look = look.add(option.getAsJsonObject());

                    break;
                }
            }
        }

        return look;
    }

    private static void addNames(JsonElement names, Map<String, String> target)
    {
        if (names != null && names.isJsonPrimitive())
        {
            target.put("", names.getAsString());
        }
        else if (names != null && names.isJsonObject())
        {
            names.getAsJsonObject().entrySet().forEach((entry) -> target.put(entry.getKey(), entry.getValue().getAsString()));
        }
    }

    private MineimatorLook add(JsonObject entry)
    {
        addNames(entry.get(TEXTURE), this.textures);
        addNames(entry.get("shape_texture"), this.shapeTextures);
        addNames(entry.get("shape_color"), this.colors);
        MineimatorProjectReader.array(entry, "hide").forEach((name) -> this.parts.add(name.getAsString()));
        MineimatorProjectReader.array(entry, "shape_hide").forEach((name) -> this.shapes.add(name.getAsString()));

        return new MineimatorLook(
            MineimatorProjectReader.string(entry, "file", this.file), this.textures, this.shapeTextures, this.parts, this.shapes,
            this.colors, MineimatorProjectReader.string(entry, "pattern_type", this.pattern)
        );
    }

    /**
     * Writes the look in a model, which then says it by itself.
     *
     * @param images gives the file of a texture by its name
     * @param colors gives a color as {@code #rrggbb} by its name
     * @param tint of the shapes that take the color of the model, as {@code #rrggbb}
     * @param single the only texture that the model has, or {@code null} for the ones of its own
     */
    public JsonObject apply(JsonObject model, UnaryOperator<String> images, UnaryOperator<String> colors, String tint, String single)
    {
        JsonObject result = model.deepCopy();
        Painter painter = new Painter(this, images, colors, tint, single);
        String texture = this.textures.getOrDefault("", MineimatorProjectReader.string(model, TEXTURE, ""));

        square(result);
        result.addProperty(TEXTURE, single == null ? images.apply(texture) : single);

        for (JsonElement part : MineimatorProjectReader.array(result, "parts"))
        {
            painter.paint(part.getAsJsonObject(), result.get(SIZE));
        }

        return result;
    }

    /** The textures of Minecraft are used as squares, with nothing in the part that they do not have. */
    private static void square(JsonObject object)
    {
        JsonArray size = MineimatorProjectReader.array(object, SIZE);

        if (size.size() >= 2)
        {
            object.add(SIZE, createSize(Math.max(size.get(0).getAsInt(), size.get(1).getAsInt())));
        }
    }

    private static JsonArray createSize(int side)
    {
        JsonArray size = new JsonArray();

        size.add(side);
        size.add(side);

        return size;
    }

    private record Painter(MineimatorLook look, UnaryOperator<String> images, UnaryOperator<String> colors, String tint, String single)
    {
        void paint(JsonObject part, JsonElement size)
        {
            String name = MineimatorProjectReader.string(part, "name", "");
            JsonElement inside = this.dress(part, this.look.textures.get(name), size);
            boolean hidden = this.look.parts.contains(name);

            for (JsonElement element : MineimatorProjectReader.array(part, "shapes"))
            {
                JsonObject shape = element.getAsJsonObject();
                String description = MineimatorProjectReader.string(shape, "description", "");

                this.dress(shape, this.look.shapeTextures.get(description), inside);
                this.color(shape, this.look.colors.get(description));

                if (hidden || this.look.shapes.contains(description))
                {
                    shape.addProperty("visible", false);
                }
            }

            for (JsonElement child : MineimatorProjectReader.array(part, "parts"))
            {
                this.paint(child.getAsJsonObject(), inside);
            }
        }

        /** @return the size that what is inside takes */
        private JsonElement dress(JsonObject object, String texture, JsonElement size)
        {
            square(object);

            if (this.single != null)
            {
                object.remove(TEXTURE);
            }
            else if (texture != null || object.has(TEXTURE))
            {
                object.addProperty(TEXTURE, this.images.apply(texture == null ? object.get(TEXTURE).getAsString() : texture));

                /* Another texture does not change what its coordinates are measured in */
                if (!object.has(SIZE) && size != null)
                {
                    object.add(SIZE, size.deepCopy());
                }
            }

            return object.has(SIZE) ? object.get(SIZE) : size;
        }

        private void color(JsonObject shape, String name)
        {
            String color = name == null ? MineimatorProjectReader.string(shape, COLOR, "") : this.colors.apply(name);

            if (!this.tint.isEmpty() && MineimatorProjectReader.flag(shape, "use_model_color", false))
            {
                color = color.isEmpty() ? this.tint : multiply(color, this.tint);
            }

            if (!color.isEmpty())
            {
                shape.addProperty(COLOR, color);
            }
        }

        private static String multiply(String first, String second)
        {
            int a = Integer.parseUnsignedInt(first.substring(1), 16);
            int b = Integer.parseUnsignedInt(second.substring(1), 16);
            int result = 0;

            for (int shift = 0; shift < 24; shift += 8)
            {
                result |= (a >> shift & 0xFF) * (b >> shift & 0xFF) / 0xFF << shift;
            }

            return String.format("#%06X", result);
        }
    }
}
