package mchorse.bbs_mod.models.gltf;

import static mchorse.bbs_mod.models.gltf.GltfBuffers.array;
import static mchorse.bbs_mod.models.gltf.GltfBuffers.integer;
import static mchorse.bbs_mod.models.gltf.GltfBuffers.string;

import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneResources;
import mchorse.bbs_mod.models.scene.SceneShading;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** glTF 2.0 / GLB / SNB scene reader. No game or graphics objects are created here. */
public final class GltfSceneReader
{
    private final JsonObject document;
    private final GltfBuffers buffers;

    public static ModelScene read(byte[] source, SceneResources resources) throws IOException
    {
        byte[] binary = null;
        String json;

        if (source.length >= 12 && ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN).getInt() == 0x46546C67)
        {
            ByteBuffer glb = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN);
            glb.getInt();
            if (glb.getInt() != 2 || glb.getInt() != source.length) throw new IOException("Invalid GLB header");
            json = null;

            while (glb.remaining() >= 8)
            {
                int length = glb.getInt();
                int type = glb.getInt();
                if (length < 0 || length > glb.remaining() || length % 4 != 0) throw new IOException("Invalid GLB chunk");
                byte[] chunk = new byte[length];
                glb.get(chunk);
                if (type == 0x4E4F534A) json = new String(chunk, StandardCharsets.UTF_8);
                if (type == 0x004E4942) binary = chunk;
            }

            if (json == null || glb.hasRemaining()) throw new IOException("Missing GLB JSON chunk");
        }
        else
        {
            json = new String(source, StandardCharsets.UTF_8);
        }

        JsonObject document = JsonParser.parseString(json).getAsJsonObject();
        boolean smooth = true;

        boolean snb = string(document, "format", "").equals("bbs_snb");
        if (snb)
        {
            JsonObject settings = document.has("settings") ? document.getAsJsonObject("settings") : new JsonObject();
            smooth = settings.has("smooth_shading") && settings.get("smooth_shading").getAsBoolean();
            document = document.getAsJsonObject("scene");
        }

        if (document == null || !document.has("asset") || !string(document.getAsJsonObject("asset"), "version", "").startsWith("2."))
        {
            throw new IOException("Expected a glTF 2 scene");
        }

        for (JsonElement extension : array(document, "extensionsRequired"))
        {
            if (!List.of("KHR_mesh_quantization", "KHR_texture_transform", "KHR_materials_emissive_strength").contains(extension.getAsString()))
            {
                throw new IOException("Required glTF extension is unsupported: " + extension.getAsString());
            }
        }

        ModelScene scene = new GltfSceneReader(document, binary, resources).read(smooth);
        return snb && smooth ? SceneShading.smooth(scene) : scene;
    }

    private GltfSceneReader(JsonObject document, byte[] binary, SceneResources resources) throws IOException
    {
        this.document = document;
        this.buffers = new GltfBuffers(document, binary, resources);
    }

    private ModelScene read(boolean smooth) throws IOException
    {
        JsonArray definitions = array(this.document, "nodes");
        int[] parents = new int[definitions.size()];
        Arrays.fill(parents, -1);

        for (int node = 0; node < definitions.size(); node++)
        {
            for (JsonElement child : array(definitions.get(node).getAsJsonObject(), "children"))
            {
                int index = child.getAsInt();
                if (index < 0 || index >= parents.length || parents[index] != -1) throw new IOException("Invalid scene hierarchy");
                parents[index] = node;
            }
        }

        List<ModelScene.Node> nodes = new ArrayList<>();
        List<ModelScene.Primitive> primitives = new ArrayList<>();
        boolean[] visible = new boolean[definitions.size()];
        JsonArray scenes = array(this.document, "scenes");

        if (scenes.isEmpty()) Arrays.fill(visible, true);
        else
        {
            for (JsonElement root : array(scenes.get(integer(this.document, "scene", 0)).getAsJsonObject(), "nodes"))
            {
                this.markVisible(root.getAsInt(), definitions, visible);
            }
        }

        for (int index = 0; index < definitions.size(); index++)
        {
            JsonObject node = definitions.get(index).getAsJsonObject();
            Matrix4f local = node.has("matrix") ? new Matrix4f().set(numbers(node.getAsJsonArray("matrix"))) : new Matrix4f();

            if (!node.has("matrix"))
            {
                float[] t = node.has("translation") ? numbers(node.getAsJsonArray("translation")) : new float[3];
                float[] r = node.has("rotation") ? numbers(node.getAsJsonArray("rotation")) : new float[] {0F, 0F, 0F, 1F};
                float[] s = node.has("scale") ? numbers(node.getAsJsonArray("scale")) : new float[] {1F, 1F, 1F};
                local.translationRotateScale(new Vector3f(t[0], t[1], t[2]), new Quaternionf(r[0], r[1], r[2], r[3]), new Vector3f(s[0], s[1], s[2]));
            }

            int meshIndex = integer(node, "mesh", -1);
            JsonObject mesh = meshIndex < 0 ? new JsonObject() : array(this.document, "meshes").get(meshIndex).getAsJsonObject();
            float[] defaults = numbers(array(node.has("weights") ? node : mesh, "weights"));
            if (defaults.length == 0 && !array(mesh, "primitives").isEmpty()) defaults = new float[array(array(mesh, "primitives").get(0).getAsJsonObject(), "targets").size()];
            nodes.add(new ModelScene.Node(string(node, "name", "node_" + index), parents[index], local, defaults));

            if (visible[index])
            {
                for (JsonElement primitive : array(mesh, "primitives"))
                {
                    primitives.add(this.primitive(primitive.getAsJsonObject(), mesh, index, integer(node, "skin", -1), smooth));
                }
            }
        }

        return new ModelScene(nodes, primitives, this.skins(), this.materials(), this.clips());
    }

    private void markVisible(int node, JsonArray definitions, boolean[] visible) throws IOException
    {
        if (node < 0 || node >= visible.length || visible[node]) throw new IOException("Invalid scene tree");
        visible[node] = true;
        for (JsonElement child : array(definitions.get(node).getAsJsonObject(), "children")) this.markVisible(child.getAsInt(), definitions, visible);
    }

    private ModelScene.Primitive primitive(JsonObject primitive, JsonObject mesh, int node, int skin, boolean smooth) throws IOException
    {
        JsonObject attributes = primitive.getAsJsonObject("attributes");
        float[] positions = this.buffers.floats(integer(attributes, "POSITION", -1));
        int vertices = positions.length / 3;
        float[] normals = attributes.has("NORMAL") && smooth ? this.buffers.floats(integer(attributes, "NORMAL", -1)) : new float[0];
        float[] uv = this.textureCoordinates(primitive, attributes, vertices);
        int[] indices;

        if (primitive.has("indices")) indices = this.buffers.integers(integer(primitive, "indices", -1));
        else
        {
            indices = new int[vertices];
            for (int i = 0; i < vertices; i++) indices[i] = i;
        }

        indices = triangles(indices, integer(primitive, "mode", 4));
        for (int index : indices) if (index < 0 || index >= vertices) throw new IOException("Triangle index outside mesh");
        int[] joints = attributes.has("JOINTS_0") ? this.buffers.integers(integer(attributes, "JOINTS_0", -1)) : new int[vertices * 4];
        float[] weights = attributes.has("WEIGHTS_0") ? this.buffers.floats(integer(attributes, "WEIGHTS_0", -1)) : new float[vertices * 4];
        if (attributes.has("JOINTS_1") && attributes.has("WEIGHTS_1"))
        {
            int[] additionalJoints = this.buffers.integers(integer(attributes, "JOINTS_1", -1));
            float[] additionalWeights = this.buffers.floats(integer(attributes, "WEIGHTS_1", -1));
            if (additionalJoints.length != joints.length || additionalWeights.length != weights.length) throw new IOException("Inconsistent additional skin weights");

            /* The native runtime keeps four strongest influences, as with FBX/BOBJ. */
            for (int vertex = 0; vertex < vertices; vertex++)
            {
                for (int slot = 0; slot < 4; slot++)
                {
                    int weakest = vertex * 4;
                    for (int candidate = 1; candidate < 4; candidate++) if (weights[vertex * 4 + candidate] < weights[weakest]) weakest = vertex * 4 + candidate;
                    int source = vertex * 4 + slot;
                    if (additionalWeights[source] > weights[weakest])
                    {
                        weights[weakest] = additionalWeights[source];
                        joints[weakest] = additionalJoints[source];
                    }
                }
            }
        }
        Map<String, ModelScene.Morph> morphs = new LinkedHashMap<>();
        JsonArray names = mesh.has("extras") ? array(mesh.getAsJsonObject("extras"), "targetNames") : new JsonArray();
        int target = 0;

        for (JsonElement element : array(primitive, "targets"))
        {
            JsonObject shape = element.getAsJsonObject();
            float[] p = shape.has("POSITION") ? this.buffers.floats(integer(shape, "POSITION", -1)) : new float[positions.length];
            float[] n = shape.has("NORMAL") ? this.buffers.floats(integer(shape, "NORMAL", -1)) : new float[positions.length];
            String name = target < names.size() ? names.get(target).getAsString() : "morph_" + target;
            if (morphs.put(name, new ModelScene.Morph(p, n)) != null) throw new IOException("Duplicate morph name");
            target++;
        }

        if (uv.length != vertices * 2 || (normals.length != 0 && normals.length != positions.length)
            || weights.length != vertices * 4 || joints.length != vertices * 4) throw new IOException("Inconsistent primitive attributes");

        return new ModelScene.Primitive(node, skin, integer(primitive, "material", -1), positions, normals, uv, indices, joints, weights, morphs);
    }

    private float[] textureCoordinates(JsonObject primitive, JsonObject attributes, int vertices) throws IOException
    {
        JsonObject texture = new JsonObject();
        int materialIndex = integer(primitive, "material", -1);
        if (materialIndex >= 0)
        {
            JsonObject material = array(this.document, "materials").get(materialIndex).getAsJsonObject();
            JsonObject pbr = material.has("pbrMetallicRoughness") ? material.getAsJsonObject("pbrMetallicRoughness") : new JsonObject();
            if (pbr.has("baseColorTexture")) texture = pbr.getAsJsonObject("baseColorTexture");
        }
        JsonObject extensions = texture.has("extensions") ? texture.getAsJsonObject("extensions") : new JsonObject();
        JsonObject transform = extensions.has("KHR_texture_transform") ? extensions.getAsJsonObject("KHR_texture_transform") : new JsonObject();
        String attribute = "TEXCOORD_" + integer(transform, "texCoord", integer(texture, "texCoord", 0));
        float[] uv = attributes.has(attribute) ? this.buffers.floats(integer(attributes, attribute, -1)) : new float[vertices * 2];
        float[] offset = transform.has("offset") ? numbers(transform.getAsJsonArray("offset")) : new float[] {0F, 0F};
        float[] scale = transform.has("scale") ? numbers(transform.getAsJsonArray("scale")) : new float[] {1F, 1F};
        float rotation = transform.has("rotation") ? transform.get("rotation").getAsFloat() : 0F;
        float cosine = (float) Math.cos(rotation);
        float sine = (float) Math.sin(rotation);
        for (int vertex = 0; vertex < uv.length / 2; vertex++)
        {
            float u = uv[vertex * 2] * scale[0];
            float v = uv[vertex * 2 + 1] * scale[1];
            uv[vertex * 2] = offset[0] + cosine * u - sine * v;
            uv[vertex * 2 + 1] = offset[1] + sine * u + cosine * v;
        }
        return uv;
    }

    private List<ModelScene.Skin> skins() throws IOException
    {
        List<ModelScene.Skin> skins = new ArrayList<>();

        for (JsonElement element : array(this.document, "skins"))
        {
            JsonObject skin = element.getAsJsonObject();
            JsonArray definitions = array(skin, "joints");
            int[] joints = new int[definitions.size()];
            Matrix4f[] inverse = new Matrix4f[joints.length];
            float[] matrices = skin.has("inverseBindMatrices") ? this.buffers.floats(integer(skin, "inverseBindMatrices", -1)) : null;
            if (matrices != null && matrices.length != joints.length * 16) throw new IOException("Invalid inverse bind matrices");

            for (int joint = 0; joint < joints.length; joint++)
            {
                joints[joint] = definitions.get(joint).getAsInt();
                inverse[joint] = matrices == null ? new Matrix4f() : new Matrix4f().set(matrices, joint * 16);
            }

            skins.add(new ModelScene.Skin(joints, inverse));
        }

        return skins;
    }

    private List<ModelScene.Material> materials() throws IOException
    {
        List<ModelScene.Material> materials = new ArrayList<>();

        for (JsonElement element : array(this.document, "materials"))
        {
            JsonObject material = element.getAsJsonObject();
            JsonObject pbr = material.has("pbrMetallicRoughness") ? material.getAsJsonObject("pbrMetallicRoughness") : new JsonObject();
            float[] color = pbr.has("baseColorFactor") ? numbers(pbr.getAsJsonArray("baseColorFactor")) : new float[] {1F, 1F, 1F, 1F};
            materials.add(new ModelScene.Material(string(material, "name", "material_" + materials.size()), this.image(pbr, "baseColorTexture"), material.has("normalTexture") ? this.image(material, "normalTexture") : this.companion(pbr, "_n.png"),
                this.image(pbr, "metallicRoughnessTexture"), color, material.has("doubleSided") && material.get("doubleSided").getAsBoolean(), string(material, "alphaMode", "OPAQUE"),
                material.has("alphaCutoff") ? material.get("alphaCutoff").getAsFloat() : 0.5F,
                pbr.has("metallicFactor") ? pbr.get("metallicFactor").getAsFloat() : 1F, pbr.has("roughnessFactor") ? pbr.get("roughnessFactor").getAsFloat() : 1F,
                new ModelScene.Surface(this.companion(pbr, "_s.png"), true, null, null, this.image(material, "emissiveTexture"),
                    this.emission(material),
                    material.has("normalTexture") && material.getAsJsonObject("normalTexture").has("scale") ? material.getAsJsonObject("normalTexture").get("scale").getAsFloat() : 1F)));
        }

        return materials;
    }

    private float[] emission(JsonObject material)
    {
        float[] factor = material.has("emissiveFactor") ? numbers(material.getAsJsonArray("emissiveFactor")) : new float[] {0F, 0F, 0F};
        JsonObject extensions = material.has("extensions") ? material.getAsJsonObject("extensions") : new JsonObject();
        if (extensions.has("KHR_materials_emissive_strength"))
        {
            JsonObject emission = extensions.getAsJsonObject("KHR_materials_emissive_strength");
            float strength = emission.has("emissiveStrength") ? emission.get("emissiveStrength").getAsFloat() : 1F;
            for (int index = 0; index < factor.length; index++) factor[index] *= strength;
        }
        return factor;
    }

    private byte[] companion(JsonObject pbr, String suffix) throws IOException
    {
        if (!pbr.has("baseColorTexture")) return null;
        JsonObject texture = array(this.document, "textures").get(integer(pbr.getAsJsonObject("baseColorTexture"), "index", -1)).getAsJsonObject();
        JsonObject image = array(this.document, "images").get(integer(texture, "source", -1)).getAsJsonObject();
        String uri = string(image, "uri", "");
        if (uri.startsWith("data:") || !uri.toLowerCase(Locale.ROOT).endsWith(".png")) return null;
        try
        {
            return this.buffers.resource(uri.substring(0, uri.length() - 4) + suffix);
        }
        catch (IOException missing)
        {
            return null;
        }
    }

    private byte[] image(JsonObject material, String slot) throws IOException
    {
        if (!material.has(slot)) return null;
        JsonObject texture = array(this.document, "textures").get(integer(material.getAsJsonObject(slot), "index", -1)).getAsJsonObject();
        JsonObject image = array(this.document, "images").get(integer(texture, "source", -1)).getAsJsonObject();

        return image.has("uri") ? this.buffers.resource(string(image, "uri", "")) : this.buffers.viewBytes(integer(image, "bufferView", -1));
    }

    private List<ModelScene.Clip> clips() throws IOException
    {
        List<ModelScene.Clip> clips = new ArrayList<>();

        for (JsonElement element : array(this.document, "animations"))
        {
            JsonObject animation = element.getAsJsonObject();
            List<ModelScene.Track> tracks = new ArrayList<>();
            float duration = 0F;

            for (JsonElement channelElement : array(animation, "channels"))
            {
                JsonObject channel = channelElement.getAsJsonObject();
                JsonObject target = channel.getAsJsonObject("target");
                if (!target.has("node")) continue;
                JsonObject sampler = array(animation, "samplers").get(integer(channel, "sampler", -1)).getAsJsonObject();
                float[] times = this.buffers.floats(integer(sampler, "input", -1));
                float[] values = this.buffers.floats(integer(sampler, "output", -1));
                String interpolation = string(sampler, "interpolation", "LINEAR");
                if (times.length == 0 || (!interpolation.equals("LINEAR") && !interpolation.equals("STEP") && !interpolation.equals("CUBICSPLINE"))) throw new IOException("Invalid animation sampler");
                int components = values.length / times.length / (interpolation.equals("CUBICSPLINE") ? 3 : 1);
                for (int frame = 1; frame < times.length; frame++) if (times[frame] <= times[frame - 1]) throw new IOException("Unordered animation times");
                tracks.add(new ModelScene.Track(integer(target, "node", -1), string(target, "path", ""), interpolation, times, values, components));
                duration = Math.max(duration, times[times.length - 1]);
            }

            clips.add(new ModelScene.Clip(string(animation, "name", "animation_" + clips.size()), tracks, duration));
        }

        return clips;
    }

    private static float[] numbers(JsonArray values)
    {
        float[] output = new float[values.size()];
        for (int i = 0; i < output.length; i++) output[i] = values.get(i).getAsFloat();

        return output;
    }

    private static int[] triangles(int[] indices, int mode) throws IOException
    {
        if (mode == 4)
        {
            if (indices.length % 3 != 0) throw new IOException("Incomplete triangle");
            return indices;
        }

        if (mode != 5 && mode != 6) throw new IOException("Only triangle primitives are model surfaces");
        int[] output = new int[Math.max(0, indices.length - 2) * 3];

        for (int triangle = 0; triangle < output.length / 3; triangle++)
        {
            output[triangle * 3] = indices[mode == 6 ? 0 : triangle + (triangle % 2)];
            output[triangle * 3 + 1] = indices[mode == 6 ? triangle + 1 : triangle + 1 - (triangle % 2)];
            output[triangle * 3 + 2] = indices[triangle + 2];
        }

        return output;
    }
}
