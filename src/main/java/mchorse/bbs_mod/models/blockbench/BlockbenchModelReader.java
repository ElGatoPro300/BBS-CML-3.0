package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.scene.PolygonTriangles;

import org.joml.Vector2f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Makes the native cubic groups of a Blockbench project, with the same numbers the BBS exporter of Blockbench writes. */
public final class BlockbenchModelReader
{
    /** The bone of the elements that are in none, as in the exporter. */
    private static final String ANCHOR = "anchor";
    private static final String[] SIDES = {"north", "east", "south", "west", "up", "down"};

    private final BlockbenchDocument document;
    private final Model model;
    private final int main;
    private final Set<String> names = new HashSet<>();
    private final Map<String, String> bones = new HashMap<>();
    private final Map<String, Integer> textures = new HashMap<>();
    private final Map<String, String> owners = new HashMap<>();
    private final Map<String, Integer> skipped = new TreeMap<>();

    /**
     * @param main the index of the texture of the model, or -1 when nothing has a texture
     * @param textures the texture of the parts of bones that have another one, by the name of the part
     * @param textureOwners the bone of each of those parts
     * @param bones the name of each bone in the model, by its UUID
     * @param skipped how many elements of each type were left out
     */
    public record Result(Model model, int main, Map<String, Integer> textures, Map<String, String> textureOwners, Map<String, String> bones, Map<String, Integer> skipped) {}

    public static Result read(BlockbenchDocument document, MolangParser parser)
    {
        return new BlockbenchModelReader(document, parser).read();
    }

    private BlockbenchModelReader(BlockbenchDocument document, MolangParser parser)
    {
        this.document = document;
        this.model = new Model(parser);
        this.main = this.findMainTexture();
        this.model.textureWidth = this.main < 0 ? document.width : document.textures.get(this.main).width();
        this.model.textureHeight = this.main < 0 ? document.height : document.textures.get(this.main).height();
    }

    private Result read()
    {
        this.collectNames(this.document.bones);

        for (BlockbenchDocument.Bone bone : this.document.bones)
        {
            this.model.topGroups.add(this.createGroup(bone));
        }

        if (!this.document.elements.isEmpty())
        {
            ModelGroup anchor = new ModelGroup(this.unique(ANCHOR));

            this.addElements(anchor, this.document.elements);
            this.model.topGroups.add(anchor);
        }

        this.model.initialize();

        return new Result(this.model, this.main, Map.copyOf(this.textures), Map.copyOf(this.owners), Map.copyOf(this.bones), this.skipped);
    }

    /** The texture most of the faces have. */
    private int findMainTexture()
    {
        int[] uses = new int[this.document.textures.size()];
        List<BlockbenchDocument.Bone> bones = new ArrayList<>(this.document.bones);
        List<JsonObject> elements = new ArrayList<>(this.document.elements);

        for (int i = 0; i < bones.size(); i++)
        {
            bones.addAll(bones.get(i).children());
            elements.addAll(bones.get(i).elements());
        }

        for (JsonObject element : elements)
        {
            JsonObject faces = BlockbenchDocument.object(element, "faces");

            for (String key : faces.keySet())
            {
                int texture = this.findTexture(BlockbenchDocument.object(faces, key), -1);

                if (texture >= 0)
                {
                    uses[texture] += 1;
                }
            }
        }

        int main = uses.length > 0 ? 0 : -1;

        for (int i = 1; i < uses.length; i++)
        {
            if (uses[i] > uses[main])
            {
                main = i;
            }
        }

        return main;
    }

    /** A face names its texture by its place in the project or by its UUID. */
    private int findTexture(JsonObject face, int fallback)
    {
        JsonElement texture = face.get("texture");

        if (texture == null || !texture.isJsonPrimitive())
        {
            return fallback;
        }

        if (texture.getAsJsonPrimitive().isNumber())
        {
            int index = texture.getAsInt();

            return index >= 0 && index < this.document.textures.size() ? index : fallback;
        }

        for (int i = 0; i < this.document.textures.size(); i++)
        {
            if (this.document.textures.get(i).uuid().equals(texture.getAsString()))
            {
                return i;
            }
        }

        return fallback;
    }

    /** The first bone with a name keeps it, so the names have to be given before the parts take any. */
    private void collectNames(List<BlockbenchDocument.Bone> bones)
    {
        for (BlockbenchDocument.Bone bone : bones)
        {
            this.bones.put(bone.uuid(), this.unique(bone.name()));
            this.collectNames(bone.children());
        }
    }

    /** A bone of BBS is found by its name, and two bones of Blockbench can have the same. */
    private String unique(String name)
    {
        String unique = name;

        for (int i = 2; !this.names.add(unique); i++)
        {
            unique = name + "_" + i;
        }

        return unique;
    }

    private ModelGroup createGroup(BlockbenchDocument.Bone bone)
    {
        ModelGroup group = new ModelGroup(this.bones.get(bone.uuid()));

        group.initial.translate.set(bone.origin());
        group.initial.pivot.set(bone.origin());
        group.initial.rotate.set(bone.rotation());
        this.addElements(group, bone.elements());

        for (BlockbenchDocument.Bone child : bone.children())
        {
            group.children.add(this.createGroup(child));
        }

        return group;
    }

    private void addElements(ModelGroup group, List<JsonObject> elements)
    {
        Map<Integer, ModelGroup> parts = new HashMap<>();

        parts.put(this.main, group);

        for (JsonObject element : elements)
        {
            String type = BlockbenchDocument.text(element, "type");

            if (type.isEmpty() || type.equals("cube"))
            {
                this.addCube(group, parts, element);
            }
            else if (type.equals("mesh"))
            {
                this.addMesh(group, parts, element);
            }
            else
            {
                this.skipped.merge(type, 1, Integer::sum);
            }
        }
    }

    /** The bone itself for the texture of the model, and a part of it for another one. */
    private ModelGroup getPart(ModelGroup group, Map<Integer, ModelGroup> parts, int texture)
    {
        return parts.computeIfAbsent(texture, (key) ->
        {
            ModelGroup part = new ModelGroup(this.unique(group.id + "/texture_" + key));

            part.initial.translate.set(group.initial.translate);
            part.initial.pivot.set(group.initial.pivot);
            part.limbPart = true;
            group.children.add(part);
            this.textures.put(part.id, key);
            this.owners.put(part.id, group.id);

            return part;
        });
    }

    private void addCube(ModelGroup group, Map<Integer, ModelGroup> parts, JsonObject element)
    {
        JsonObject faces = BlockbenchDocument.object(element, "faces");
        Map<Integer, ModelCube> cubes = new TreeMap<>();

        for (String side : SIDES)
        {
            JsonObject face = BlockbenchDocument.object(faces, side);

            /* A face without texture is one that was deleted. It is not the same as one that has none assigned (false) */
            if (!faces.has(side) || face.has("texture") && face.get("texture").isJsonNull())
            {
                continue;
            }

            int texture = this.findTexture(face, this.main);

            setSide(cubes.computeIfAbsent(texture, (key) -> this.createCube(element)), side, this.createUV(face, texture));
        }

        /* A cube without faces is not visible, but it is still one of the model */
        if (cubes.isEmpty())
        {
            cubes.put(this.main, this.createCube(element));
        }

        for (Map.Entry<Integer, ModelCube> entry : cubes.entrySet())
        {
            entry.getValue().generateQuads(this.model.textureWidth, this.model.textureHeight);
            this.getPart(group, parts, entry.getKey()).cubes.add(entry.getValue());
        }
    }

    private ModelCube createCube(JsonObject element)
    {
        ModelCube cube = new ModelCube();

        cube.origin.set(this.document.position(element, "from"));
        cube.size.set(this.document.position(element, "to")).sub(cube.origin);
        cube.pivot.set(this.document.position(element, "origin"));
        cube.rotate.set(BlockbenchDocument.vector(element, "rotation"));
        cube.inflate = BlockbenchDocument.number(element, "inflate", 0F);

        return cube;
    }

    private static void setSide(ModelCube cube, String side, ModelUV uv)
    {
        switch (side)
        {
            case "north" -> cube.front = uv;
            case "east" -> cube.right = uv;
            case "south" -> cube.back = uv;
            case "west" -> cube.left = uv;
            case "up" -> cube.top = uv;
            default -> cube.bottom = uv;
        }
    }

    private ModelUV createUV(JsonObject face, int texture)
    {
        JsonArray values = BlockbenchDocument.array(face, "uv");
        float[] corners = new float[4];
        Vector2f scale = this.getScale(texture);

        for (int i = 0; i < Math.min(4, values.size()); i++)
        {
            corners[i] = BlockbenchDocument.number(values.get(i), 0F) * scale.get(i % 2);
        }

        ModelUV uv = ModelUV.fromXY(corners[0], corners[1], corners[2], corners[3]);

        uv.rotation = BlockbenchDocument.number(face, "rotation", 0F);

        return uv;
    }

    /** From the size the UV of a texture are written for to the one of the model. */
    private Vector2f getScale(int texture)
    {
        if (texture < 0)
        {
            return new Vector2f(1F, 1F);
        }

        BlockbenchDocument.Texture own = this.document.textures.get(texture);

        return new Vector2f(this.model.textureWidth / (float) own.width(), this.model.textureHeight / (float) own.height());
    }

    private void addMesh(ModelGroup group, Map<Integer, ModelGroup> parts, JsonObject element)
    {
        JsonObject vertices = BlockbenchDocument.object(element, "vertices");
        JsonObject faces = BlockbenchDocument.object(element, "faces");
        Map<Integer, ModelMesh> meshes = new TreeMap<>();
        Vector3f origin = this.document.position(element, "origin");

        for (String key : faces.keySet())
        {
            JsonObject face = BlockbenchDocument.object(faces, key);
            List<String> corners = getCorners(face, vertices);

            if (corners.size() < 3)
            {
                continue;
            }

            int texture = this.findTexture(face, this.main);
            ModelMesh mesh = meshes.computeIfAbsent(texture, (index) -> new ModelMesh());

            mesh.origin.set(origin);
            mesh.rotate.set(BlockbenchDocument.vector(element, "rotation"));
            this.addFace(mesh, vertices, face, corners, this.getScale(texture));
        }

        for (Map.Entry<Integer, ModelMesh> entry : meshes.entrySet())
        {
            this.getPart(group, parts, entry.getKey()).meshes.add(entry.getValue());
        }
    }

    private void addFace(ModelMesh mesh, JsonObject vertices, JsonObject face, List<String> corners, Vector2f scale)
    {
        JsonObject uvs = BlockbenchDocument.object(face, "uv");
        List<Integer> triangles = triangulate(vertices, corners);

        for (int i = 0; i + 2 < triangles.size(); i += 3)
        {
            Vector3f[] points = new Vector3f[3];

            for (int j = 0; j < 3; j++)
            {
                String corner = corners.get(triangles.get(i + j));
                Vector3f uv = BlockbenchDocument.vector(uvs, corner);

                points[j] = BlockbenchDocument.vector(vertices, corner).add(mesh.origin);
                mesh.baseData.vertices.add(points[j]);
                mesh.baseData.uvs.add(new Vector2f(uv.x * scale.x, uv.y * scale.y));
            }

            Vector3f normal = new Vector3f(points[1]).sub(points[0]).cross(new Vector3f(points[2]).sub(points[0]));

            if (normal.lengthSquared() > 0F)
            {
                normal.normalize();
            }

            for (int j = 0; j < 3; j++)
            {
                mesh.baseData.normals.add(new Vector3f(normal));
            }
        }
    }

    private static List<String> getCorners(JsonObject face, JsonObject vertices)
    {
        List<String> corners = new ArrayList<>();

        for (JsonElement element : BlockbenchDocument.array(face, "vertices"))
        {
            if (element.isJsonPrimitive() && vertices.has(element.getAsString()))
            {
                corners.add(element.getAsString());
            }
        }

        /* The corners of a quad are saved in any order */
        if (corners.size() == 4)
        {
            Vector3f[] points = new Vector3f[4];

            for (int i = 0; i < 4; i++)
            {
                points[i] = BlockbenchDocument.vector(vertices, corners.get(i));
            }

            if (isAcross(points[1], points[2], points[0], points[3]))
            {
                return List.of(corners.get(2), corners.get(0), corners.get(1), corners.get(3));
            }

            if (isAcross(points[0], points[1], points[2], points[3]))
            {
                return List.of(corners.get(0), corners.get(2), corners.get(1), corners.get(3));
            }
        }

        return corners;
    }

    /** Whether a point is on the other side of a line than the top. */
    private static boolean isAcross(Vector3f start, Vector3f end, Vector3f top, Vector3f point)
    {
        Vector3f line = new Vector3f(end).sub(start);
        float length = line.lengthSquared();
        float factor = length == 0F ? 0F : new Vector3f(top).sub(start).dot(line) / length;
        Vector3f away = new Vector3f(line).mul(factor).add(start).sub(top);

        return new Vector3f(point).sub(end).dot(away) > 0F;
    }

    private static List<Integer> triangulate(JsonObject vertices, List<String> corners)
    {
        if (corners.size() == 3)
        {
            return List.of(0, 1, 2);
        }

        if (corners.size() == 4)
        {
            return List.of(0, 1, 2, 0, 2, 3);
        }

        double[] positions = new double[corners.size() * 3];
        int[] points = new int[corners.size()];

        for (int i = 0; i < points.length; i++)
        {
            Vector3f vertex = BlockbenchDocument.vector(vertices, corners.get(i));

            points[i] = i;

            for (int j = 0; j < 3; j++)
            {
                positions[i * 3 + j] = vertex.get(j);
            }
        }

        return PolygonTriangles.triangulate(positions, points, 0, points.length - 1);
    }
}
