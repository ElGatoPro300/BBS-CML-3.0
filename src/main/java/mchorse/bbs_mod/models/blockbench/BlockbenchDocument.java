package mchorse.bbs_mod.models.blockbench;

import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A project file of Blockbench ({@code .bbmodel}), without the differences between its versions: version 5 keeps the data of the
 * bones in {@code groups}, and the ones before keep it in the tree ({@code outliner}).
 */
public final class BlockbenchDocument
{
    private static final int DEFAULT_SIZE = 16;
    /** The only project type whose zero is the corner of the block, and not the middle of its floor. */
    private static final String CORNER_FORMAT = "java_block";
    /** The project types where each texture has its own UV size. The others save one too, but do not use it. */
    private static final Set<String> SIZED_TEXTURES = Set.of("free", "generic_model", "java_block", "image", "minecraft_title");
    /** The formats whose textures can have frames. In the others the image is stretched over the UV. */
    private static final Set<String> ANIMATED_TEXTURES = Set.of("free", "generic_model", "java_block", "image", "bedrock", "bedrock_block", "bedrock_old", "animated_entity_model", "geckolib_model");
    private static final float HALF_BLOCK = 8F;

    public final List<Bone> bones = new ArrayList<>();
    /** Elements that are in no bone. */
    public final List<JsonObject> elements = new ArrayList<>();
    public final List<Texture> textures = new ArrayList<>();
    public final List<JsonObject> animations = new ArrayList<>();
    /** The size the UV are written for, when a texture does not tell its own. */
    public final int width;
    public final int height;
    /** Whether the signs of some animated axes are the opposite of the ones of BBS. */
    public final boolean flippedAnimations;

    private final boolean fromCorner;
    private final Map<String, JsonObject> elementsById = new HashMap<>();
    private final Map<String, JsonObject> groupsById = new HashMap<>();

    public record Bone(String uuid, String name, Vector3f origin, Vector3f rotation, List<Bone> children, List<JsonObject> elements) {}

    /** @param frames how its image is animated, or null in the formats that do not have it */
    public record Texture(String uuid, String name, int width, int height, String source, BlockbenchFrames frames)
    {
        /** The embedded image, or {@code null} when the project has only its path. */
        public byte[] image()
        {
            int comma = this.source.indexOf(',');

            return this.source.startsWith("data:image/") && comma > 0 ? Base64.getDecoder().decode(this.source.substring(comma + 1)) : null;
        }
    }

    public static BlockbenchDocument read(byte[] source)
    {
        JsonElement root = JsonParser.parseString(new String(source, StandardCharsets.UTF_8));

        if (!root.isJsonObject() || !root.getAsJsonObject().has("elements") || !root.getAsJsonObject().has("outliner"))
        {
            throw new IllegalArgumentException("Not a Blockbench project");
        }

        return new BlockbenchDocument(root.getAsJsonObject());
    }

    private BlockbenchDocument(JsonObject root)
    {
        JsonObject resolution = object(root, "resolution");
        String format = text(object(root, "meta"), "model_format");
        boolean sized = SIZED_TEXTURES.contains(format);
        boolean animated = ANIMATED_TEXTURES.contains(format);

        this.width = Math.max(1, (int) number(resolution, "width", DEFAULT_SIZE));
        this.height = Math.max(1, (int) number(resolution, "height", DEFAULT_SIZE));
        this.fromCorner = format.equals(CORNER_FORMAT);
        this.flippedAnimations = major(text(object(root, "meta"), "format_version")) >= 5;

        for (JsonObject element : objects(root, "elements"))
        {
            this.elementsById.put(text(element, "uuid"), element);
        }

        for (JsonObject group : objects(root, "groups"))
        {
            this.groupsById.put(text(group, "uuid"), group);
        }

        for (JsonObject texture : objects(root, "textures"))
        {
            int textureWidth = sized ? Math.max(1, (int) number(texture, "uv_width", this.width)) : this.width;
            int textureHeight = sized ? Math.max(1, (int) number(texture, "uv_height", this.height)) : this.height;

            this.textures.add(new Texture(
                text(texture, "uuid"),
                text(texture, "name"),
                textureWidth,
                textureHeight,
                text(texture, "source"),
                animated ? BlockbenchFrames.read(texture, textureWidth, textureHeight) : null
            ));
        }

        this.animations.addAll(objects(root, "animations"));
        this.readNodes(array(root, "outliner"), this.bones, this.elements);
    }

    private void readNodes(JsonArray nodes, List<Bone> bones, List<JsonObject> elements)
    {
        for (JsonElement node : nodes)
        {
            if (!node.isJsonObject())
            {
                JsonObject element = node.isJsonPrimitive() ? this.elementsById.get(node.getAsString()) : null;

                if (element != null)
                {
                    elements.add(element);
                }

                continue;
            }

            JsonObject object = node.getAsJsonObject();
            String uuid = text(object, "uuid");
            JsonObject group = this.groupsById.getOrDefault(uuid, object);

            /* A container that is not a bone (an armature): only what it holds is read */
            if (this.elementsById.containsKey(uuid) || !group.has("name"))
            {
                this.readNodes(array(object, "children"), bones, elements);

                continue;
            }

            Bone bone = new Bone(uuid, text(group, "name"), this.position(group, "origin"), vector(group, "rotation"), new ArrayList<>(), new ArrayList<>());

            bones.add(bone);
            this.readNodes(array(object, "children"), bone.children, bone.elements);
        }
    }

    /** A point of the project, from the middle of the floor of the block. */
    Vector3f position(JsonObject object, String key)
    {
        Vector3f position = vector(object, key);

        return this.fromCorner ? position.sub(HALF_BLOCK, 0F, HALF_BLOCK) : position;
    }

    private static int major(String version)
    {
        try
        {
            return Integer.parseInt(version.split("\\.")[0]);
        }
        catch (NumberFormatException exception)
        {
            return 4;
        }
    }

    static JsonObject object(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonObject() ? object.getAsJsonObject(key) : new JsonObject();
    }

    static JsonArray array(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    static List<JsonObject> objects(JsonObject object, String key)
    {
        List<JsonObject> objects = new ArrayList<>();

        for (JsonElement element : array(object, key))
        {
            if (element.isJsonObject())
            {
                objects.add(element.getAsJsonObject());
            }
        }

        return objects;
    }

    static String text(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }

    static float number(JsonObject object, String key, float fallback)
    {
        return object.has(key) ? number(object.get(key), fallback) : fallback;
    }

    static float number(JsonElement element, float fallback)
    {
        if (!element.isJsonPrimitive())
        {
            return fallback;
        }

        try
        {
            float value = element.getAsFloat();

            return Float.isFinite(value) ? value : fallback;
        }
        catch (NumberFormatException exception)
        {
            return fallback;
        }
    }

    static Vector3f vector(JsonObject object, String key)
    {
        return vector(array(object, key));
    }

    static Vector3f vector(JsonArray array)
    {
        Vector3f vector = new Vector3f();

        for (int i = 0; i < Math.min(3, array.size()); i++)
        {
            vector.setComponent(i, number(array.get(i), 0F));
        }

        return vector;
    }
}
