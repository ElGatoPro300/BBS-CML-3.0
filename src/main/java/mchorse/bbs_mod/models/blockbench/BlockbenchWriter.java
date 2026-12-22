package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Writes a cubic model as a Blockbench project, in the version that Blockbench 4 and 5 can open. */
public final class BlockbenchWriter
{
    private static final String VERSION = "4.10";
    private static final String FORMAT = "free";
    private static final double PRECISION = 1000000D;

    private final Model model;
    private final Source source;
    private final JsonArray elements = new JsonArray();
    private final Map<String, String> bones = new HashMap<>();

    /** An image of the model, as a PNG file. */
    /** @param meta the content of its {@code .mcmeta}, or null when it is not animated */
    public record Image(String name, byte[] png, int width, int height, MapType meta)
    {
        /**
         * The area the UV covers. It is the one of the model, unless Blockbench would see in the image other frames than
         * the ones it has, since it counts them from the shape of both.
         */
        Vector2i uvSize(Model model)
        {
            int frame = this.meta == null ? this.height : BlockbenchFrames.frameHeight(this.meta, this.width, this.height);
            boolean isSame = BlockbenchFrames.count(this.width, this.height, model.textureWidth, model.textureHeight) == Math.max(1, this.height / frame);

            return isSame ? new Vector2i(model.textureWidth, model.textureHeight) : new Vector2i(this.width, frame);
        }
    }

    /**
     * @param images the first one is the texture of the model
     * @param textures the image of the parts of bones that have another one, by the name of the part
     * @param owners the bone of each of those parts
     */
    public record Source(String name, Model model, Animations animations, List<Image> images, Map<String, Integer> textures, Map<String, String> owners) {}

    /**
     * @param sampled how many segments of the animations were made of short lines, since Blockbench does not have their interpolation
     * @param approximated how many channels with expressions may not play as in BBS
     */
    public record Result(JsonObject project, int sampled, int approximated) {}

    public static Result write(Source source)
    {
        return new BlockbenchWriter(source).write();
    }

    private BlockbenchWriter(Source source)
    {
        this.source = source;
        this.model = source.model();
    }

    private Result write()
    {
        JsonObject project = new JsonObject();
        JsonObject meta = new JsonObject();
        JsonObject resolution = new JsonObject();
        JsonArray outliner = new JsonArray();
        JsonArray animations = new JsonArray();

        meta.addProperty("format_version", VERSION);
        meta.addProperty("model_format", FORMAT);
        meta.addProperty("box_uv", false);
        resolution.addProperty("width", this.model.textureWidth);
        resolution.addProperty("height", this.model.textureHeight);

        for (ModelGroup group : this.model.topGroups)
        {
            outliner.add(this.createBone(group, new Vector3f()));
        }

        BlockbenchAnimationWriter writer = new BlockbenchAnimationWriter(this.bones);
        List<Animation> sorted = new ArrayList<>(this.source.animations().getAll());

        sorted.sort(Comparator.comparing((animation) -> animation.id));

        for (Animation animation : sorted)
        {
            animations.add(writer.write(animation));
        }

        project.add("meta", meta);
        project.addProperty("name", this.source.name());
        project.add("resolution", resolution);
        project.add("elements", this.elements);
        project.add("outliner", outliner);
        project.add("textures", this.createTextures());
        project.add("animations", animations);

        return new Result(project, writer.sampled, writer.approximated);
    }

    /**
     * @param shift how far the bone that holds this one is from its place, since a bone of Blockbench turns around the
     * same point it is at, and one of BBS can have two.
     */
    private JsonObject createBone(ModelGroup group, Vector3f shift)
    {
        JsonObject bone = new JsonObject();
        JsonArray children = new JsonArray();
        String uuid = uuid("bone/" + group.id);
        Vector3f place = group.initial.translate;
        Vector3f pivot = group.initial.pivot;
        /* X of the translation of a bone goes the other way */
        Vector3f moved = new Vector3f(shift).add(pivot.x - place.x, place.y - pivot.y, place.z - pivot.z);

        this.bones.put(group.id, uuid);
        bone.addProperty("name", group.id);
        bone.add("origin", vector(new Vector3f(pivot).add(moved)));
        bone.add("rotation", vector(group.initial.rotate));
        bone.addProperty("uuid", uuid);
        bone.addProperty("export", true);
        bone.addProperty("isOpen", false);
        bone.addProperty("visibility", true);
        this.addElements(group, group, moved, children);

        for (ModelGroup child : group.children)
        {
            if (this.isTexturePart(group, child))
            {
                this.addElements(group, child, moved, children);
            }
            else
            {
                children.add(this.createBone(child, moved));
            }
        }

        bone.add("children", children);

        return bone;
    }

    /** A part that only exists to have another texture goes back to its bone. */
    private boolean isTexturePart(ModelGroup group, ModelGroup child)
    {
        return child.limbPart && child.children.isEmpty() && group.id.equals(this.source.owners().get(child.id))
            && child.initial.rotate.lengthSquared() == 0F && child.initial.translate.equals(child.initial.pivot, 0.0001F);
    }

    private void addElements(ModelGroup bone, ModelGroup part, Vector3f shift, JsonArray children)
    {
        int texture = this.source.images().isEmpty() ? -1 : this.source.textures().getOrDefault(part.id, 0);

        for (int i = 0; i < part.cubes.size(); i++)
        {
            this.addElement(this.createCube(part.cubes.get(i), shift, texture), "cube", bone.id, part.id + "/cube/" + i, children);
        }

        for (int i = 0; i < part.meshes.size(); i++)
        {
            this.addElement(this.createMesh(part.meshes.get(i), shift, texture), "mesh", bone.id, part.id + "/mesh/" + i, children);
        }
    }

    private void addElement(JsonObject element, String type, String name, String id, JsonArray children)
    {
        String uuid = uuid(id);

        element.addProperty("name", name);
        element.addProperty("type", type);
        element.addProperty("uuid", uuid);
        element.addProperty("export", true);
        element.addProperty("visibility", true);
        this.elements.add(element);
        children.add(uuid);
    }

    private JsonObject createCube(ModelCube cube, Vector3f shift, int texture)
    {
        JsonObject element = new JsonObject();
        JsonObject faces = new JsonObject();
        Vector3f from = new Vector3f(cube.origin).add(shift);

        element.addProperty("box_uv", false);
        element.add("from", vector(from));
        element.add("to", vector(new Vector3f(from).add(cube.size)));
        element.add("origin", vector(new Vector3f(cube.pivot).add(shift)));
        element.add("rotation", vector(cube.rotate));

        if (cube.inflate != 0F)
        {
            element.add("inflate", number(cube.inflate));
        }

        faces.add("north", createFace(cube.front, texture));
        faces.add("east", createFace(cube.right, texture));
        faces.add("south", createFace(cube.back, texture));
        faces.add("west", createFace(cube.left, texture));
        faces.add("up", createFace(cube.top, texture));
        faces.add("down", createFace(cube.bottom, texture));
        element.add("faces", faces);

        return element;
    }

    private JsonObject createFace(ModelUV uv, int texture)
    {
        JsonObject face = new JsonObject();
        JsonArray corners = new JsonArray();

        Vector2f scale = this.uvScale(texture);

        corners.add(number(uv == null ? 0F : uv.sx() * scale.x));
        corners.add(number(uv == null ? 0F : uv.sy() * scale.y));
        corners.add(number(uv == null ? 0F : uv.ex() * scale.x));
        corners.add(number(uv == null ? 0F : uv.ey() * scale.y));
        face.add("uv", corners);

        if (uv == null)
        {
            /* What Blockbench writes for a face that was deleted */
            face.add("texture", JsonNull.INSTANCE);

            return face;
        }

        int rotation = Math.floorMod(Math.round(uv.rotation / 90F), 4) * 90;

        if (rotation != 0)
        {
            face.addProperty("rotation", rotation);
        }

        addTexture(face, texture);

        return face;
    }

    private static void addTexture(JsonObject face, int texture)
    {
        if (texture < 0)
        {
            face.addProperty("texture", false);
        }
        else
        {
            face.addProperty("texture", texture);
        }
    }

    /** The corners that are at the same place are one vertex, so the mesh can be edited as a surface. */
    private JsonObject createMesh(ModelMesh mesh, Vector3f shift, int texture)
    {
        JsonObject element = new JsonObject();
        JsonObject vertices = new JsonObject();
        JsonObject faces = new JsonObject();
        Map<Vector3f, String> names = new HashMap<>();
        List<Vector3f> points = mesh.baseData.vertices;
        Vector2f scale = this.uvScale(texture);

        for (int i = 0; i + 2 < points.size(); i += 3)
        {
            JsonObject face = new JsonObject();
            JsonObject uvs = new JsonObject();
            JsonArray corners = new JsonArray();

            for (int j = 0; j < 3; j++)
            {
                Vector3f point = new Vector3f(points.get(i + j)).sub(mesh.origin);
                Vector2f uv = mesh.baseData.uvs.get(i + j);
                String name = names.get(point);

                if (name == null)
                {
                    name = "v" + names.size();
                    names.put(point, name);
                    vertices.add(name, vector(point));
                }

                JsonArray place = new JsonArray();

                place.add(number(uv.x * scale.x));
                place.add(number(uv.y * scale.y));
                uvs.add(name, place);
                corners.add(name);
            }

            /* A triangle with two corners at the same place has no surface */
            if (uvs.size() == 3)
            {
                face.add("uv", uvs);
                face.add("vertices", corners);
                addTexture(face, texture);
                faces.add("f" + i / 3, face);
            }
        }

        element.add("origin", vector(new Vector3f(mesh.origin).add(shift)));
        element.add("rotation", vector(mesh.rotate));
        element.add("vertices", vertices);
        element.add("faces", faces);

        return element;
    }

    /** From the UV of the model to the one of a texture. */
    private Vector2f uvScale(int texture)
    {
        if (texture < 0)
        {
            return new Vector2f(1F, 1F);
        }

        Vector2i size = this.source.images().get(texture).uvSize(this.model);

        return new Vector2f(size.x / (float) this.model.textureWidth, size.y / (float) this.model.textureHeight);
    }

    private JsonArray createTextures()
    {
        JsonArray textures = new JsonArray();

        for (int i = 0; i < this.source.images().size(); i++)
        {
            Image image = this.source.images().get(i);
            JsonObject texture = new JsonObject();
            Vector2i size = image.uvSize(this.model);

            texture.addProperty("name", image.name());
            texture.addProperty("id", String.valueOf(i));
            texture.addProperty("width", image.width());
            texture.addProperty("height", image.height());
            texture.addProperty("uv_width", size.x);
            texture.addProperty("uv_height", size.y);
            texture.addProperty("visible", true);
            texture.addProperty("internal", true);
            texture.addProperty("saved", false);
            texture.addProperty("uuid", uuid("texture/" + i + "/" + image.name()));
            texture.addProperty("source", "data:image/png;base64," + Base64.getEncoder().encodeToString(image.png()));

            if (image.meta() != null)
            {
                BlockbenchFrames.write(image.meta(), texture);
            }

            textures.add(texture);
        }

        return textures;
    }

    private static JsonArray vector(Vector3f vector)
    {
        JsonArray array = new JsonArray();

        array.add(number(vector.x));
        array.add(number(vector.y));
        array.add(number(vector.z));

        return array;
    }

    /** Without the digits a float gains when it is written as a double. */
    static JsonPrimitive number(double value)
    {
        double rounded = Math.round(value * PRECISION) / PRECISION;

        return rounded == Math.rint(rounded) ? new JsonPrimitive((long) rounded) : new JsonPrimitive(rounded);
    }

    /** The same part of a model has the same uuid every time it is written. */
    static String uuid(String id)
    {
        return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
